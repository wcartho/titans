package com.titans.engine.anim;

import com.titans.engine.gltf.GltfModel;
import org.joml.Matrix4f;
import org.joml.Quaternionf;
import org.joml.Vector3f;

/**
 * Local transforms (translation, rotation, scale) for every node of a model. Poses are the currency of the
 * animation system: clips sample into a pose, poses blend with each other (full body or masked, e.g. legs
 * from the gait and torso from aim), additive layers add recoil on top, procedural code edits the result,
 * and finally {@link #globals} and {@link #skinMatrices} turn it into matrices for the GPU.
 */
public final class Pose {
    public final Vector3f[] translation;
    public final Quaternionf[] rotation;
    public final Vector3f[] scale;

    private final Quaternionf tmpQ = new Quaternionf();
    private final Vector3f tmpV = new Vector3f();

    public Pose(int nodeCount) {
        this.translation = new Vector3f[nodeCount];
        this.rotation = new Quaternionf[nodeCount];
        this.scale = new Vector3f[nodeCount];
        for (int i = 0; i < nodeCount; i++) {
            this.translation[i] = new Vector3f();
            this.rotation[i] = new Quaternionf();
            this.scale[i] = new Vector3f(1, 1, 1);
        }
    }

    public static Pose bind(GltfModel m) {
        Pose p = new Pose(m.nodes.size());
        p.setBind(m);
        return p;
    }

    public int size() {
        return this.translation.length;
    }

    public void setBind(GltfModel m) {
        for (int i = 0; i < this.size(); i++) {
            GltfModel.Node n = m.nodes.get(i);
            this.translation[i].set(n.translation);
            this.rotation[i].set(n.rotation);
            this.scale[i].set(n.scale);
        }
    }

    public Pose copyFrom(Pose o) {
        for (int i = 0; i < this.size(); i++) {
            this.translation[i].set(o.translation[i]);
            this.rotation[i].set(o.rotation[i]);
            this.scale[i].set(o.scale[i]);
        }
        return this;
    }

    // ------------------------------------------------------------------ sampling

    /** Writes only the channels the clip animates; every other node keeps its current value. */
    public void sample(GltfModel.Animation clip, float time, boolean loop) {
        float t = time;
        if (clip.duration > 0.0F) {
            t = loop ? ((time % clip.duration) + clip.duration) % clip.duration : Math.clamp(time, 0.0F, clip.duration);
        } else {
            t = 0.0F;
        }
        for (GltfModel.Channel ch : clip.channels) {
            if (ch.node < 0 || ch.node >= this.size() || ch.times.length == 0) {
                continue;
            }
            sampleChannel(ch, t, ch.node, this);
        }
    }

    private static void sampleChannel(GltfModel.Channel ch, float t, int node, Pose out) {
        float[] times = ch.times;
        int n = times.length;
        int comps = ch.path == GltfModel.Path.ROTATION ? 4 : 3;
        boolean cubic = ch.interpolation == GltfModel.Interpolation.CUBICSPLINE;
        int stride = cubic ? comps * 3 : comps;
        int valueOffset = cubic ? comps : 0; // skip in-tangent

        if (t <= times[0] || n == 1) {
            set(ch, out, node, ch.values, valueOffset);
            return;
        }
        if (t >= times[n - 1]) {
            set(ch, out, node, ch.values, (n - 1) * stride + valueOffset);
            return;
        }
        int hi = 1;
        int lo = 0, up = n - 1;
        while (up - lo > 1) { // binary search: times[lo] <= t < times[up]
            int mid = (lo + up) >>> 1;
            if (times[mid] <= t) {
                lo = mid;
            } else {
                up = mid;
            }
        }
        hi = up;
        lo = hi - 1;
        float span = times[hi] - times[lo];
        float s = span > 1.0E-9F ? (t - times[lo]) / span : 0.0F;

        float[] v = ch.values;
        int a = lo * stride;
        int b = hi * stride;
        if (ch.interpolation == GltfModel.Interpolation.STEP) {
            set(ch, out, node, v, a);
            return;
        }
        float[] r = new float[comps];
        if (cubic) {
            float s2 = s * s, s3 = s2 * s;
            float h00 = 2 * s3 - 3 * s2 + 1, h10 = s3 - 2 * s2 + s, h01 = -2 * s3 + 3 * s2, h11 = s3 - s2;
            for (int c = 0; c < comps; c++) {
                float p0 = v[a + comps + c];
                float m0 = v[a + 2 * comps + c] * span;   // out-tangent of key lo
                float p1 = v[b + comps + c];
                float m1 = v[b + c] * span;               // in-tangent of key hi
                r[c] = h00 * p0 + h10 * m0 + h01 * p1 + h11 * m1;
            }
            setArr(ch, out, node, r);
            return;
        }
        if (ch.path == GltfModel.Path.ROTATION) {
            Quaternionf q0 = new Quaternionf(v[a], v[a + 1], v[a + 2], v[a + 3]);
            Quaternionf q1 = new Quaternionf(v[b], v[b + 1], v[b + 2], v[b + 3]);
            q0.slerp(q1, s).normalize();
            out.rotation[node].set(q0);
        } else {
            for (int c = 0; c < 3; c++) {
                r[c] = v[a + c] + (v[b + c] - v[a + c]) * s;
            }
            setArr(ch, out, node, r);
        }
    }

    private static void set(GltfModel.Channel ch, Pose out, int node, float[] v, int at) {
        switch (ch.path) {
            case TRANSLATION -> out.translation[node].set(v[at], v[at + 1], v[at + 2]);
            case SCALE -> out.scale[node].set(v[at], v[at + 1], v[at + 2]);
            case ROTATION -> out.rotation[node].set(v[at], v[at + 1], v[at + 2], v[at + 3]).normalize();
        }
    }

    private static void setArr(GltfModel.Channel ch, Pose out, int node, float[] r) {
        switch (ch.path) {
            case TRANSLATION -> out.translation[node].set(r[0], r[1], r[2]);
            case SCALE -> out.scale[node].set(r[0], r[1], r[2]);
            case ROTATION -> out.rotation[node].set(r[0], r[1], r[2], r[3]).normalize();
        }
    }

    // ------------------------------------------------------------------ blending

    /** this = lerp(this, other, weight), slerp for rotations. mask (nullable) limits which nodes blend. */
    public void blendToward(Pose other, float weight, boolean[] mask) {
        float w = Math.clamp(weight, 0.0F, 1.0F);
        if (w <= 0.0F) {
            return;
        }
        for (int i = 0; i < this.size(); i++) {
            if (mask != null && !mask[i]) {
                continue;
            }
            this.translation[i].lerp(other.translation[i], w);
            this.scale[i].lerp(other.scale[i], w);
            this.rotation[i].slerp(other.rotation[i], w).normalize();
        }
    }

    /**
     * Adds (layer - reference) on top of this pose, scaled by weight. Used for recoil, hit reactions and breathing,
     * where an animator authors a small delta against a reference frame rather than a full pose.
     */
    public void addAdditive(Pose layer, Pose reference, float weight, boolean[] mask) {
        for (int i = 0; i < this.size(); i++) {
            if (mask != null && !mask[i]) {
                continue;
            }
            this.tmpV.set(layer.translation[i]).sub(reference.translation[i]).mul(weight);
            this.translation[i].add(this.tmpV);

            // delta = inverse(reference) * layer, scaled by weight, applied after the current rotation
            this.tmpQ.set(reference.rotation[i]).invert().mul(layer.rotation[i]);
            Quaternionf id = new Quaternionf();
            id.slerp(this.tmpQ, weight);
            this.rotation[i].mul(id).normalize();

            this.tmpV.set(layer.scale[i]).div(nonZero(reference.scale[i]));
            this.tmpV.sub(1, 1, 1).mul(weight).add(1, 1, 1);
            this.scale[i].mul(this.tmpV);
        }
    }

    private static Vector3f nonZero(Vector3f v) {
        return new Vector3f(Math.abs(v.x) < 1.0E-6F ? 1.0F : v.x, Math.abs(v.y) < 1.0E-6F ? 1.0F : v.y, Math.abs(v.z) < 1.0E-6F ? 1.0F : v.z);
    }

    /** Mask containing the given node and everything below it (e.g. "spine" for an upper-body layer). */
    public static boolean[] subtreeMask(GltfModel m, int rootNode) {
        boolean[] mask = new boolean[m.nodes.size()];
        java.util.ArrayDeque<Integer> stack = new java.util.ArrayDeque<>();
        stack.push(rootNode);
        while (!stack.isEmpty()) {
            int n = stack.pop();
            mask[n] = true;
            for (int c : m.nodes.get(n).children) {
                stack.push(c);
            }
        }
        return mask;
    }

    // ------------------------------------------------------------------ matrices

    /** Model-space matrix of every node, using the model's parent-before-child order. */
    public Matrix4f[] globals(GltfModel m, Matrix4f[] out) {
        Matrix4f[] g = out != null && out.length == this.size() ? out : allocate(this.size());
        Matrix4f local = new Matrix4f();
        for (int node : m.topoOrder) {
            local.translationRotateScale(this.translation[node], this.rotation[node], this.scale[node]);
            int p = m.nodes.get(node).parent;
            if (p < 0) {
                g[node].set(local);
            } else {
                g[p].mul(local, g[node]);
            }
        }
        return g;
    }

    /**
     * Joint matrices for a skin: global(joint) * inverseBind. Per the glTF spec the skinned mesh node's own
     * transform is ignored, so these map bind-pose vertices straight to the posed model space.
     */
    public static Matrix4f[] skinMatrices(GltfModel m, int skinIndex, Matrix4f[] globals, Matrix4f[] out) {
        GltfModel.Skin skin = m.skins.get(skinIndex);
        Matrix4f[] r = out != null && out.length == skin.joints.length ? out : allocate(skin.joints.length);
        for (int j = 0; j < skin.joints.length; j++) {
            globals[skin.joints[j]].mul(skin.inverseBind[j], r[j]);
        }
        return r;
    }

    public static Matrix4f[] allocate(int n) {
        Matrix4f[] a = new Matrix4f[n];
        for (int i = 0; i < n; i++) {
            a[i] = new Matrix4f();
        }
        return a;
    }

    /** CPU skinning of one vertex. The GPU path does the same maths in the vertex shader; this one backs tests and tools. */
    public static Vector3f skinPosition(GltfModel.Primitive p, int vertex, Matrix4f[] joints, Vector3f out) {
        Vector3f src = new Vector3f(p.positions[vertex * 3], p.positions[vertex * 3 + 1], p.positions[vertex * 3 + 2]);
        out.zero();
        Vector3f tmp = new Vector3f();
        for (int k = 0; k < 4; k++) {
            float w = p.weights[vertex * 4 + k];
            if (w == 0.0F) {
                continue;
            }
            joints[p.joints[vertex * 4 + k]].transformPosition(src, tmp);
            out.fma(w, tmp);
        }
        return out;
    }
}
