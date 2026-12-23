package com.titans.engine;

import static org.junit.jupiter.api.Assertions.*;

import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import com.titans.engine.anim.Pose;
import com.titans.engine.gltf.GltfLoader;
import com.titans.engine.gltf.GltfModel;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.nio.charset.StandardCharsets;
import org.joml.Matrix4f;
import org.joml.Quaternionf;
import org.joml.Vector3f;
import org.junit.jupiter.api.Test;

class EngineCoreTest {

    // ---------------------------------------------------------------- test asset builder

    /** A 2-joint column: hip (node0) -> knee (node1 at y=1); mesh node2 skinned to both. Animation "bend" over 1s. */
    private static byte[] buildGlb(String interpolation, boolean sparse, int badIndex) throws IOException {
        float[] pos = {-.5f, 0, 0, .5f, 0, 0, -.5f, 1, 0, .5f, 1, 0, -.5f, 2, 0, .5f, 2, 0};
        short[] joints = {0, 0, 0, 0, 0, 0, 0, 0, 1, 0, 0, 0, 1, 0, 0, 0, 1, 0, 0, 0, 1, 0, 0, 0};
        float[] weights = {1, 0, 0, 0, 1, 0, 0, 0, 1, 0, 0, 0, 1, 0, 0, 0, 1, 0, 0, 0, 1, 0, 0, 0};
        short[] idx = {0, 1, 2, 1, 3, 2, 2, 3, 4, 3, 5, 4};
        if (badIndex >= 0) idx[0] = (short) badIndex;
        float[] ibm = new float[32];
        new Matrix4f().get(ibm, 0);
        new Matrix4f().translation(0, -1, 0).get(ibm, 16);
        float[] times = {0, 1};
        float[] kneeRot;
        if (interpolation.equals("CUBICSPLINE")) {
            // [in, value, out] per key, zero tangents -> smooth Hermite between identity and 90deg about Z
            float s = (float) Math.sin(Math.PI / 4), c = (float) Math.cos(Math.PI / 4);
            kneeRot = new float[]{0, 0, 0, 0, 0, 0, 0, 1, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, s, c, 0, 0, 0, 0};
        } else {
            float s = (float) Math.sin(Math.PI / 4), c = (float) Math.cos(Math.PI / 4);
            kneeRot = new float[]{0, 0, 0, 1, 0, 0, s, c};
        }
        float[] hipT = {0, 0, 0, 0, 2, 0};

        ByteBuffer bin = ByteBuffer.allocate(4096).order(ByteOrder.LITTLE_ENDIAN);
        JsonArray views = new JsonArray(), accs = new JsonArray();
        int[] off = {0};
        java.util.function.BiFunction<byte[], Integer, Integer> addView = (data, target) -> {
            int start = bin.position();
            bin.put(data);
            while (bin.position() % 4 != 0) bin.put((byte) 0);
            JsonObject v = new JsonObject();
            v.addProperty("buffer", 0);
            v.addProperty("byteOffset", start);
            v.addProperty("byteLength", data.length);
            views.add(v);
            return views.size() - 1;
        };
        java.util.function.Function<float[], byte[]> fb = a -> {
            ByteBuffer b = ByteBuffer.allocate(a.length * 4).order(ByteOrder.LITTLE_ENDIAN);
            for (float f : a) b.putFloat(f);
            return b.array();
        };
        java.util.function.Function<short[], byte[]> sb = a -> {
            ByteBuffer b = ByteBuffer.allocate(a.length * 2).order(ByteOrder.LITTLE_ENDIAN);
            for (short f : a) b.putShort(f);
            return b.array();
        };
        java.util.function.BiConsumer<Object[], Object> unused = (a, b) -> {};
        record Acc(int view, int ctype, int count, String type, boolean withMinMax) {}
        java.util.function.Function<Acc, Integer> addAcc = a -> {
            JsonObject o = new JsonObject();
            o.addProperty("bufferView", a.view);
            o.addProperty("componentType", a.ctype);
            o.addProperty("count", a.count);
            o.addProperty("type", a.type);
            accs.add(o);
            return accs.size() - 1;
        };
        int aPos = addAcc.apply(new Acc(addView.apply(fb.apply(pos), 34962), 5126, 6, "VEC3", false));
        int aJoints = addAcc.apply(new Acc(addView.apply(sb.apply(joints), 34962), 5123, 6, "VEC4", false));
        int aWeights = addAcc.apply(new Acc(addView.apply(fb.apply(weights), 34962), 5126, 6, "VEC4", false));
        int aIdx = addAcc.apply(new Acc(addView.apply(sb.apply(idx), 34963), 5123, 12, "SCALAR", false));
        int aIbm = addAcc.apply(new Acc(addView.apply(fb.apply(ibm), 0), 5126, 2, "MAT4", false));
        int aTimes = addAcc.apply(new Acc(addView.apply(fb.apply(times), 0), 5126, 2, "SCALAR", false));
        int aKneeRot = addAcc.apply(new Acc(addView.apply(fb.apply(kneeRot), 0), 5126, interpolation.equals("CUBICSPLINE") ? 6 : 2, "VEC4", false));
        int aHipT = addAcc.apply(new Acc(addView.apply(fb.apply(hipT), 0), 5126, 2, "VEC3", false));
        if (sparse) accs.get(aPos).getAsJsonObject().add("sparse", new JsonObject());

        JsonObject root = new JsonObject();
        JsonObject asset = new JsonObject();
        asset.addProperty("version", "2.0");
        root.add("asset", asset);
        JsonArray buffers = new JsonArray();
        JsonObject b0 = new JsonObject();
        b0.addProperty("byteLength", bin.position());
        buffers.add(b0);
        root.add("buffers", buffers);
        root.add("bufferViews", views);
        root.add("accessors", accs);

        JsonArray nodes = new JsonArray();
        JsonObject hip = new JsonObject();
        hip.addProperty("name", "hip");
        JsonArray hc = new JsonArray();
        hc.add(1);
        hip.add("children", hc);
        nodes.add(hip);
        JsonObject knee = new JsonObject();
        knee.addProperty("name", "knee");
        JsonArray kt = new JsonArray();
        kt.add(0); kt.add(1); kt.add(0);
        knee.add("translation", kt);
        nodes.add(knee);
        JsonObject body = new JsonObject();
        body.addProperty("name", "body");
        body.addProperty("mesh", 0);
        body.addProperty("skin", 0);
        nodes.add(body);
        root.add("nodes", nodes);

        JsonObject attrs = new JsonObject();
        attrs.addProperty("POSITION", aPos);
        attrs.addProperty("JOINTS_0", aJoints);
        attrs.addProperty("WEIGHTS_0", aWeights);
        JsonObject prim = new JsonObject();
        prim.add("attributes", attrs);
        prim.addProperty("indices", aIdx);
        JsonArray prims = new JsonArray();
        prims.add(prim);
        JsonObject mesh = new JsonObject();
        mesh.add("primitives", prims);
        JsonArray meshes = new JsonArray();
        meshes.add(mesh);
        root.add("meshes", meshes);

        JsonObject skin = new JsonObject();
        JsonArray sj = new JsonArray();
        sj.add(0); sj.add(1);
        skin.add("joints", sj);
        skin.addProperty("inverseBindMatrices", aIbm);
        JsonArray skins = new JsonArray();
        skins.add(skin);
        root.add("skins", skins);

        JsonObject anim = new JsonObject();
        anim.addProperty("name", "bend");
        JsonArray samplers = new JsonArray();
        JsonObject s0 = new JsonObject();
        s0.addProperty("input", aTimes);
        s0.addProperty("output", aKneeRot);
        s0.addProperty("interpolation", interpolation);
        samplers.add(s0);
        JsonObject s1 = new JsonObject();
        s1.addProperty("input", aTimes);
        s1.addProperty("output", aHipT);
        samplers.add(s1);
        anim.add("samplers", samplers);
        JsonArray channels = new JsonArray();
        channels.add(channel(0, 1, "rotation"));
        channels.add(channel(1, 0, "translation"));
        anim.add("channels", channels);
        JsonArray anims = new JsonArray();
        anims.add(anim);
        root.add("animations", anims);

        byte[] jsonBytes = root.toString().getBytes(StandardCharsets.UTF_8);
        int jsonPad = (4 - jsonBytes.length % 4) % 4;
        byte[] binBytes = new byte[bin.position()];
        bin.flip();
        bin.get(binBytes);
        int binPad = (4 - binBytes.length % 4) % 4;
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        ByteBuffer hdr = ByteBuffer.allocate(12 + 8 + jsonBytes.length + jsonPad + 8 + binBytes.length + binPad).order(ByteOrder.LITTLE_ENDIAN);
        hdr.putInt(0x46546C67).putInt(2).putInt(hdr.capacity());
        hdr.putInt(jsonBytes.length + jsonPad).putInt(0x4E4F534A).put(jsonBytes);
        for (int i = 0; i < jsonPad; i++) hdr.put((byte) 0x20);
        hdr.putInt(binBytes.length + binPad).putInt(0x004E4942).put(binBytes);
        out.write(hdr.array());
        return out.toByteArray();
    }

    private static JsonObject channel(int sampler, int node, String path) {
        JsonObject c = new JsonObject();
        c.addProperty("sampler", sampler);
        JsonObject t = new JsonObject();
        t.addProperty("node", node);
        t.addProperty("path", path);
        c.add("target", t);
        return c;
    }

    private static GltfModel model(String interp) throws IOException {
        return GltfLoader.load(buildGlb(interp, false, -1), null);
    }

    private static Vector3f skinned(GltfModel m, Pose pose, int vertex) {
        Matrix4f[] g = pose.globals(m, null);
        Matrix4f[] sk = Pose.skinMatrices(m, 0, g, null);
        return Pose.skinPosition(m.meshes.get(0).primitives.get(0), vertex, sk, new Vector3f());
    }

    private static void assertVec(float x, float y, float z, Vector3f v) {
        assertEquals(x, v.x, 1e-4, "x of " + v);
        assertEquals(y, v.y, 1e-4, "y of " + v);
        assertEquals(z, v.z, 1e-4, "z of " + v);
    }

    // ---------------------------------------------------------------- tests

    @Test
    void loadsStructure() throws IOException {
        GltfModel m = model("LINEAR");
        assertEquals(3, m.nodes.size());
        assertEquals(0, m.nodes.get(1).parent, "knee is a child of hip");
        assertEquals(-1, m.nodes.get(0).parent);
        assertEquals(6, m.meshes.get(0).primitives.get(0).vertexCount());
        assertEquals(12, m.meshes.get(0).primitives.get(0).indices.length);
        assertEquals(2, m.skins.get(0).joints.length);
        assertEquals(1.0f, m.animationByName.get("bend").duration, 1e-6);
        assertEquals(1, m.nodeByName.get("knee"));
        // parent before child
        int posHip = -1, posKnee = -1;
        for (int i = 0; i < m.topoOrder.length; i++) {
            if (m.topoOrder[i] == 0) posHip = i;
            if (m.topoOrder[i] == 1) posKnee = i;
        }
        assertTrue(posHip < posKnee);
    }

    @Test
    void bindPoseLeavesVerticesUntouched() throws IOException {
        GltfModel m = model("LINEAR");
        Pose bind = Pose.bind(m);
        assertVec(-.5f, 0, 0, skinned(m, bind, 0));
        assertVec(.5f, 2, 0, skinned(m, bind, 5));
    }

    @Test
    void animationDrivesSkinning() throws IOException {
        GltfModel m = model("LINEAR");
        Pose p = Pose.bind(m);
        p.sample(m.animationByName.get("bend"), 0.5f, false);
        // hip at y=1; knee bent 45deg about Z. Vertex 4 (-.5,2,0): ibm -> (-.5,1,0), rotate 45deg -> (-.5c - s, -.5s + c)
        // keys are identity and 90deg about Z; t=.5 -> 45deg
        double a = Math.PI / 4;
        double ex = -.5 * Math.cos(a) - 1 * Math.sin(a);
        double ey = -.5 * Math.sin(a) + 1 * Math.cos(a) + 1 /*knee offset*/ + 1 /*hip lift*/;
        assertVec((float) ex, (float) ey, 0, skinned(m, p, 4));
        // vertex bound only to the hip just rides the hip translation
        assertVec(-.5f, 1f, 0, skinned(m, p, 0));
    }

    @Test
    void loopingAndClamping() throws IOException {
        GltfModel m = model("LINEAR");
        GltfModel.Animation a = m.animationByName.get("bend");
        Pose looped = Pose.bind(m), wrapped = Pose.bind(m), clamped = Pose.bind(m), end = Pose.bind(m);
        looped.sample(a, 0.25f, true);
        wrapped.sample(a, 2.25f, true);
        assertEquals(looped.rotation[1].z, wrapped.rotation[1].z, 1e-5);
        clamped.sample(a, 9.0f, false);
        end.sample(a, 1.0f, false);
        assertEquals(end.rotation[1].z, clamped.rotation[1].z, 1e-6);
        Pose neg = Pose.bind(m);
        neg.sample(a, -0.75f, true); // -0.75 wraps to 0.25
        assertEquals(looped.rotation[1].z, neg.rotation[1].z, 1e-5);
    }

    @Test
    void stepAndCubicInterpolation() throws IOException {
        GltfModel step = model("STEP");
        Pose p = Pose.bind(step);
        p.sample(step.animationByName.get("bend"), 0.99f, false);
        assertEquals(0.0f, p.rotation[1].z, 1e-6, "STEP holds the first key until the next one");

        GltfModel cubic = model("CUBICSPLINE");
        Pose q = Pose.bind(cubic);
        q.sample(cubic.animationByName.get("bend"), 0.5f, false);
        // zero tangents: Hermite midpoint = average of the keys, renormalised -> 22.5deg about Z... average of (0,0,0,1) and (0,0,s,c)
        Quaternionf expect = new Quaternionf(0, 0, (float) Math.sin(Math.PI / 4) / 2, (1 + (float) Math.cos(Math.PI / 4)) / 2).normalize();
        assertEquals(expect.z, q.rotation[1].z, 1e-5);
        assertEquals(expect.w, q.rotation[1].w, 1e-5);
    }

    @Test
    void maskedBlendOnlyTouchesTheSubtree() throws IOException {
        GltfModel m = model("LINEAR");
        Pose base = Pose.bind(m);
        Pose layer = Pose.bind(m);
        layer.sample(m.animationByName.get("bend"), 1.0f, false);   // hip y=2, knee 90deg
        boolean[] kneeOnly = Pose.subtreeMask(m, 1);
        assertTrue(kneeOnly[1] && !kneeOnly[0]);
        base.blendToward(layer, 1.0f, kneeOnly);
        assertEquals(0.0f, base.translation[0].y, 1e-6, "hip is outside the mask");
        assertEquals((float) Math.sin(Math.PI / 4), base.rotation[1].z, 1e-5, "knee took the layer");
        Pose half = Pose.bind(m);
        half.blendToward(layer, 0.5f, null);
        assertEquals(1.0f, half.translation[0].y, 1e-6);
    }

    @Test
    void additiveLayerAddsDeltaOnly() throws IOException {
        GltfModel m = model("LINEAR");
        Pose ref = Pose.bind(m);
        Pose layer = Pose.bind(m);
        layer.sample(m.animationByName.get("bend"), 1.0f, false);
        Pose out = Pose.bind(m);
        out.translation[0].set(5, 0, 0);
        out.addAdditive(layer, ref, 0.5f, null);
        assertEquals(5.0f, out.translation[0].x, 1e-6, "existing offset is kept");
        assertEquals(1.0f, out.translation[0].y, 1e-6, "half of the +2 delta");
        // half of a 90deg delta = 45deg
        assertEquals(Math.toRadians(45), 2 * Math.asin(out.rotation[1].z), 1e-4);
        Pose none = Pose.bind(m);
        none.addAdditive(layer, ref, 0f, null);
        assertEquals(0.0f, none.translation[0].y, 1e-9);
    }

    @Test
    void rejectsBadAssetsLoudly() {
        assertThrows(IOException.class, () -> GltfLoader.load(buildGlb("LINEAR", true, -1), null), "sparse");
        assertThrows(IOException.class, () -> GltfLoader.load(buildGlb("LINEAR", false, 99), null), "index out of range");
        assertThrows(IOException.class, () -> GltfLoader.load("not gltf".getBytes(StandardCharsets.UTF_8), null));
        try {
            byte[] good = buildGlb("LINEAR", false, -1);
            byte[] cut = java.util.Arrays.copyOf(good, good.length - 100);
            assertThrows(IOException.class, () -> GltfLoader.load(cut, null), "truncated GLB");
        } catch (IOException e) {
            fail(e);
        }
    }
}
