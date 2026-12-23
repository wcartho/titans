package com.titans.engine.gltf;

import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import java.util.ArrayList;
import java.util.List;

/**
 * Procedural, original, bone-rigged stand-in titan (about 7 m tall) written as a real GLB that follows docs/ASSET_SPEC.md.
 * It exists so the renderer, cockpit and animation system can be built and tested end to end before the final art arrives;
 * replacing it is a matter of dropping in a different GLB with the same joint and clip names.
 */
public final class StandInTitan {
    private StandInTitan() {}

    private record Bone(String name, String parent, float x, float y, float z) {}

    private record Box(String bone, float cx, float cy, float cz, float sx, float sy, float sz) {}

    private static final List<Bone> BONES = List.of(
            new Bone("root", null, 0, 0, 0),
            new Bone("hips", "root", 0, 3.5f, 0),
            new Bone("spine", "hips", 0, 0.5f, 0),
            new Bone("chest", "spine", 0, 0.8f, 0),
            new Bone("head", "chest", 0, 1.5f, 0.3f),
            new Bone("thigh_L", "hips", 0.8f, -0.2f, 0), new Bone("shin_L", "thigh_L", 0, -1.6f, 0),
            new Bone("foot_L", "shin_L", 0, -1.7f, 0), new Bone("toe_L", "foot_L", 0, 0, 0.7f),
            new Bone("thigh_R", "hips", -0.8f, -0.2f, 0), new Bone("shin_R", "thigh_R", 0, -1.6f, 0),
            new Bone("foot_R", "shin_R", 0, -1.7f, 0), new Bone("toe_R", "foot_R", 0, 0, 0.7f),
            new Bone("upperarm_L", "chest", 1.7f, 1.0f, 0), new Bone("forearm_L", "upperarm_L", 0, -1.3f, 0),
            new Bone("hand_L", "forearm_L", 0, -1.3f, 0),
            new Bone("upperarm_R", "chest", -1.7f, 1.0f, 0), new Bone("forearm_R", "upperarm_R", 0, -1.3f, 0),
            new Bone("hand_R", "forearm_R", 0, -1.3f, 0),
            new Bone("cockpit_eye", "chest", 0, 0.9f, 0.6f),
            new Bone("muzzle_R", "hand_R", 0, -0.3f, 1.6f), new Bone("muzzle_L", "hand_L", 0, -0.3f, 0.4f),
            new Bone("thruster_L", "chest", 0.9f, 0.3f, -1.1f), new Bone("thruster_R", "chest", -0.9f, 0.3f, -1.1f),
            new Bone("thruster_back", "chest", 0, 0.2f, -1.3f));

    private static final List<Box> BOXES = List.of(
            new Box("hips", 0, 0, 0, 2.2f, 0.9f, 1.6f),
            new Box("spine", 0, 0.4f, 0, 1.8f, 0.9f, 1.4f),
            new Box("chest", 0, 0.6f, 0, 3.0f, 1.9f, 2.2f),
            new Box("chest", 0, 0.9f, -0.9f, 2.2f, 1.4f, 0.9f),
            new Box("head", 0, 0.25f, 0.2f, 0.9f, 0.7f, 1.1f),
            new Box("thigh_L", 0, -0.8f, 0, 0.9f, 1.8f, 1.0f), new Box("shin_L", 0, -0.85f, 0, 0.8f, 1.8f, 0.9f),
            new Box("foot_L", 0, 0.15f, 0.25f, 1.0f, 0.35f, 1.7f),
            new Box("thigh_R", 0, -0.8f, 0, 0.9f, 1.8f, 1.0f), new Box("shin_R", 0, -0.85f, 0, 0.8f, 1.8f, 0.9f),
            new Box("foot_R", 0, 0.15f, 0.25f, 1.0f, 0.35f, 1.7f),
            new Box("upperarm_L", 0, -0.6f, 0, 0.8f, 1.5f, 0.8f), new Box("forearm_L", 0, -0.65f, 0, 0.9f, 1.5f, 0.9f),
            new Box("hand_L", 0, -0.2f, 0.2f, 0.9f, 0.7f, 1.0f),
            new Box("upperarm_R", 0, -0.6f, 0, 0.8f, 1.5f, 0.8f), new Box("forearm_R", 0, -0.65f, 0, 0.9f, 1.5f, 0.9f),
            new Box("hand_R", 0, -0.2f, 0.2f, 0.9f, 0.7f, 1.0f),
            new Box("hand_R", 0, -0.3f, 0.9f, 0.35f, 0.4f, 2.2f)); // weapon

    public static List<String> boneNames() {
        List<String> n = new ArrayList<>();
        for (Bone b : BONES) {
            n.add(b.name);
        }
        return n;
    }

    private static int index(String name) {
        for (int i = 0; i < BONES.size(); i++) {
            if (BONES.get(i).name.equals(name)) {
                return i;
            }
        }
        throw new IllegalArgumentException("no bone " + name);
    }

    public static byte[] glb() {
        GlbWriter w = new GlbWriter();
        int n = BONES.size();

        // ---- bind-pose global positions (bones have no bind rotation, so translation accumulation is exact)
        float[][] global = new float[n][3];
        for (int i = 0; i < n; i++) {
            Bone b = BONES.get(i);
            float px = 0, py = 0, pz = 0;
            if (b.parent != null) {
                float[] pg = global[index(b.parent)];
                px = pg[0];
                py = pg[1];
                pz = pg[2];
            }
            global[i][0] = px + b.x;
            global[i][1] = py + b.y;
            global[i][2] = pz + b.z;
        }

        // ---- geometry: one box per entry, rigidly skinned to its bone
        List<float[]> pos = new ArrayList<>(), nor = new ArrayList<>(), uv = new ArrayList<>();
        List<Integer> jnt = new ArrayList<>();
        List<Integer> idx = new ArrayList<>();
        for (Box bx : BOXES) {
            int bi = index(bx.bone);
            float cx = global[bi][0] + bx.cx, cy = global[bi][1] + bx.cy, cz = global[bi][2] + bx.cz;
            addBox(pos, nor, uv, jnt, idx, bi, cx, cy, cz, bx.sx / 2, bx.sy / 2, bx.sz / 2);
        }
        float[] positions = flatten(pos, 3), normals = flatten(nor, 3), uvs = flatten(uv, 2);
        int vcount = pos.size();
        int[] joints = new int[vcount * 4];
        float[] weights = new float[vcount * 4];
        for (int v = 0; v < vcount; v++) {
            joints[v * 4] = jnt.get(v);
            weights[v * 4] = 1.0F;
        }
        int[] indices = idx.stream().mapToInt(Integer::intValue).toArray();

        float[] ibm = new float[n * 16];
        for (int i = 0; i < n; i++) {
            // column-major translation(-global)
            int o = i * 16;
            ibm[o] = 1;
            ibm[o + 5] = 1;
            ibm[o + 10] = 1;
            ibm[o + 15] = 1;
            ibm[o + 12] = -global[i][0];
            ibm[o + 13] = -global[i][1];
            ibm[o + 14] = -global[i][2];
        }

        int aPos = w.floats(positions, "VEC3");
        int aNor = w.floats(normals, "VEC3");
        int aUv = w.floats(uvs, "VEC2");
        int aJoints = w.ushorts(joints, "VEC4");
        int aWeights = w.floats(weights, "VEC4");
        int aIdx = w.ushorts(indices, "SCALAR");
        int aIbm = w.floats(ibm, "MAT4");

        JsonObject root = new JsonObject();

        // ---- nodes: bones first (parents before children), then the skinned mesh node
        JsonArray nodes = new JsonArray();
        for (int i = 0; i < n; i++) {
            Bone b = BONES.get(i);
            JsonObject node = new JsonObject();
            node.addProperty("name", b.name);
            node.add("translation", floats3(b.x, b.y, b.z));
            JsonArray kids = new JsonArray();
            for (int c = 0; c < n; c++) {
                if (b.name.equals(BONES.get(c).parent)) {
                    kids.add(c);
                }
            }
            if (kids.size() > 0) {
                node.add("children", kids);
            }
            nodes.add(node);
        }
        JsonObject bodyNode = new JsonObject();
        bodyNode.addProperty("name", "titan_body");
        bodyNode.addProperty("mesh", 0);
        bodyNode.addProperty("skin", 0);
        nodes.add(bodyNode);
        root.add("nodes", nodes);
        JsonArray sceneNodes = new JsonArray();
        sceneNodes.add(0);
        sceneNodes.add(n);
        JsonObject scene = new JsonObject();
        scene.add("nodes", sceneNodes);
        JsonArray scenes = new JsonArray();
        scenes.add(scene);
        root.add("scenes", scenes);
        root.addProperty("scene", 0);

        JsonObject attrs = new JsonObject();
        attrs.addProperty("POSITION", aPos);
        attrs.addProperty("NORMAL", aNor);
        attrs.addProperty("TEXCOORD_0", aUv);
        attrs.addProperty("JOINTS_0", aJoints);
        attrs.addProperty("WEIGHTS_0", aWeights);
        JsonObject prim = new JsonObject();
        prim.add("attributes", attrs);
        prim.addProperty("indices", aIdx);
        prim.addProperty("material", 0);
        JsonArray prims = new JsonArray();
        prims.add(prim);
        JsonObject mesh = new JsonObject();
        mesh.addProperty("name", "titan_body");
        mesh.add("primitives", prims);
        JsonArray meshes = new JsonArray();
        meshes.add(mesh);
        root.add("meshes", meshes);

        JsonObject mat = new JsonObject();
        mat.addProperty("name", "standin_steel");
        JsonObject pbr = new JsonObject();
        JsonArray base = new JsonArray();
        base.add(0.35f); base.add(0.37f); base.add(0.40f); base.add(1.0f);
        pbr.add("baseColorFactor", base);
        pbr.addProperty("metallicFactor", 0.8f);
        pbr.addProperty("roughnessFactor", 0.5f);
        mat.add("pbrMetallicRoughness", pbr);
        JsonArray mats = new JsonArray();
        mats.add(mat);
        root.add("materials", mats);

        JsonObject skin = new JsonObject();
        skin.addProperty("name", "titan_skin");
        JsonArray sj = new JsonArray();
        for (int i = 0; i < n; i++) {
            sj.add(i);
        }
        skin.add("joints", sj);
        skin.addProperty("skeleton", 0);
        skin.addProperty("inverseBindMatrices", aIbm);
        JsonArray skins = new JsonArray();
        skins.add(skin);
        root.add("skins", skins);

        JsonArray anims = new JsonArray();
        anims.add(idleClip(w));
        anims.add(walkClip(w));
        root.add("animations", anims);
        return w.finish(root);
    }

    // ------------------------------------------------------------------ clips

    private static final class Clip {
        final JsonObject anim = new JsonObject();
        final JsonArray samplers = new JsonArray();
        final JsonArray channels = new JsonArray();
        final GlbWriter w;
        final int timesAccessor;
        final int keys;

        Clip(GlbWriter w, String name, float[] times) {
            this.w = w;
            this.keys = times.length;
            this.timesAccessor = w.floats(times, "SCALAR");
            this.anim.addProperty("name", name);
        }

        void rotX(String bone, float[] angles) {
            float[] q = new float[angles.length * 4];
            for (int i = 0; i < angles.length; i++) {
                q[i * 4] = (float) Math.sin(angles[i] / 2);
                q[i * 4 + 3] = (float) Math.cos(angles[i] / 2);
            }
            this.add(bone, "rotation", this.w.floats(q, "VEC4"));
        }

        void rotZ(String bone, float[] angles) {
            float[] q = new float[angles.length * 4];
            for (int i = 0; i < angles.length; i++) {
                q[i * 4 + 2] = (float) Math.sin(angles[i] / 2);
                q[i * 4 + 3] = (float) Math.cos(angles[i] / 2);
            }
            this.add(bone, "rotation", this.w.floats(q, "VEC4"));
        }

        void translate(String bone, float[][] values) {
            float[] t = new float[values.length * 3];
            for (int i = 0; i < values.length; i++) {
                t[i * 3] = values[i][0];
                t[i * 3 + 1] = values[i][1];
                t[i * 3 + 2] = values[i][2];
            }
            this.add(bone, "translation", this.w.floats(t, "VEC3"));
        }

        private void add(String bone, String path, int outputAccessor) {
            JsonObject s = new JsonObject();
            s.addProperty("input", this.timesAccessor);
            s.addProperty("output", outputAccessor);
            s.addProperty("interpolation", "LINEAR");
            this.samplers.add(s);
            JsonObject c = new JsonObject();
            c.addProperty("sampler", this.samplers.size() - 1);
            JsonObject t = new JsonObject();
            t.addProperty("node", index(bone));
            t.addProperty("path", path);
            c.add("target", t);
            this.channels.add(c);
        }

        JsonObject build() {
            this.anim.add("samplers", this.samplers);
            this.anim.add("channels", this.channels);
            return this.anim;
        }
    }

    private static float[] sampled(int keys, java.util.function.DoubleUnaryOperator f) {
        float[] out = new float[keys];
        for (int i = 0; i < keys; i++) {
            out[i] = (float) f.applyAsDouble(2 * Math.PI * i / (keys - 1));
        }
        return out;
    }

    private static JsonObject idleClip(GlbWriter w) {
        int keys = 9;
        float[] t = new float[keys];
        for (int i = 0; i < keys; i++) {
            t[i] = 4.0F * i / (keys - 1);
        }
        Clip c = new Clip(w, "idle", t);
        c.rotX("chest", sampled(keys, p -> 0.02 * Math.sin(p)));
        c.rotX("head", sampled(keys, p -> -0.015 * Math.sin(p)));
        c.rotX("upperarm_L", sampled(keys, p -> -0.03 + 0.01 * Math.sin(p)));
        c.rotX("upperarm_R", sampled(keys, p -> -0.55 + 0.01 * Math.sin(p)));
        c.rotX("forearm_R", sampled(keys, p -> -0.9));
        return c.build();
    }

    private static JsonObject walkClip(GlbWriter w) {
        int keys = 17;
        float[] t = new float[keys];
        for (int i = 0; i < keys; i++) {
            t[i] = 1.0F * i / (keys - 1);
        }
        Clip c = new Clip(w, "walk_f", t);
        c.rotX("thigh_L", sampled(keys, p -> -0.4 * Math.sin(p)));
        c.rotX("thigh_R", sampled(keys, p -> 0.4 * Math.sin(p)));
        c.rotX("shin_L", sampled(keys, p -> 0.9 * Math.max(0, Math.cos(p))));
        c.rotX("shin_R", sampled(keys, p -> 0.9 * Math.max(0, -Math.cos(p))));
        c.rotX("foot_L", sampled(keys, p -> 0.4 * Math.sin(p) - 0.9 * Math.max(0, Math.cos(p)) * 0.5));
        c.rotX("foot_R", sampled(keys, p -> -0.4 * Math.sin(p) - 0.9 * Math.max(0, -Math.cos(p)) * 0.5));
        c.rotX("upperarm_L", sampled(keys, p -> 0.3 * Math.sin(p) - 0.1));
        c.rotX("upperarm_R", sampled(keys, p -> -0.55 + 0.03 * Math.sin(p)));
        c.rotX("forearm_R", sampled(keys, p -> -0.9));
        c.rotX("forearm_L", sampled(keys, p -> -0.4));
        c.rotZ("hips", sampled(keys, p -> 0.03 * Math.sin(p)));
        c.rotX("chest", sampled(keys, p -> 0.05));
        float[][] bob = new float[keys][];
        for (int i = 0; i < keys; i++) {
            double p = 2 * Math.PI * i / (keys - 1);
            // hips ride the planted leg: height = leg length * cos(leg angle) keeps the stance foot on the ground
            bob[i] = new float[]{0, (float) (3.5 * Math.cos(0.4 * Math.abs(Math.sin(p)))), 0};
        }
        c.translate("hips", bob);
        return c.build();
    }

    // ------------------------------------------------------------------ geometry helpers

    private static void addBox(List<float[]> pos, List<float[]> nor, List<float[]> uv, List<Integer> jnt, List<Integer> idx,
                               int bone, float cx, float cy, float cz, float hx, float hy, float hz) {
        float[][] normals = {{1, 0, 0}, {-1, 0, 0}, {0, 1, 0}, {0, -1, 0}, {0, 0, 1}, {0, 0, -1}};
        for (float[] nrm : normals) {
            // two tangent axes spanning the face
            float[] u, v;
            if (nrm[0] != 0) {
                u = new float[]{0, 0, 1};
                v = new float[]{0, 1, 0};
            } else if (nrm[1] != 0) {
                u = new float[]{1, 0, 0};
                v = new float[]{0, 0, 1};
            } else {
                u = new float[]{1, 0, 0};
                v = new float[]{0, 1, 0};
            }
            int base = pos.size();
            float[][] corners = {{-1, -1}, {1, -1}, {1, 1}, {-1, 1}};
            for (float[] cr : corners) {
                float x = cx + hx * (nrm[0] + cr[0] * u[0] + cr[1] * v[0]);
                float y = cy + hy * (nrm[1] + cr[0] * u[1] + cr[1] * v[1]);
                float z = cz + hz * (nrm[2] + cr[0] * u[2] + cr[1] * v[2]);
                pos.add(new float[]{x, y, z});
                nor.add(nrm.clone());
                uv.add(new float[]{(cr[0] + 1) / 2, (cr[1] + 1) / 2});
                jnt.add(bone);
            }
            // winding so the geometric normal matches nrm: (u x v) . nrm decides the order
            float cross = (u[1] * v[2] - u[2] * v[1]) * nrm[0] + (u[2] * v[0] - u[0] * v[2]) * nrm[1] + (u[0] * v[1] - u[1] * v[0]) * nrm[2];
            if (cross > 0) {
                idx.add(base); idx.add(base + 1); idx.add(base + 2);
                idx.add(base); idx.add(base + 2); idx.add(base + 3);
            } else {
                idx.add(base); idx.add(base + 2); idx.add(base + 1);
                idx.add(base); idx.add(base + 3); idx.add(base + 2);
            }
        }
    }

    private static float[] flatten(List<float[]> list, int comps) {
        float[] out = new float[list.size() * comps];
        for (int i = 0; i < list.size(); i++) {
            System.arraycopy(list.get(i), 0, out, i * comps, comps);
        }
        return out;
    }

    private static JsonArray floats3(float x, float y, float z) {
        JsonArray a = new JsonArray();
        a.add(x);
        a.add(y);
        a.add(z);
        return a;
    }
}
