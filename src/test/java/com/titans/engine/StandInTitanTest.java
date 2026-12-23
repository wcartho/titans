package com.titans.engine;

import static org.junit.jupiter.api.Assertions.*;

import com.titans.engine.anim.Pose;
import com.titans.engine.gltf.GltfLoader;
import com.titans.engine.gltf.GltfModel;
import com.titans.engine.gltf.StandInTitan;
import java.io.IOException;
import java.util.List;
import org.joml.Matrix4f;
import org.joml.Vector3f;
import org.junit.jupiter.api.Test;

class StandInTitanTest {
    /** Joint names required by docs/ASSET_SPEC.md. */
    private static final List<String> REQUIRED = List.of("root", "hips", "spine", "chest", "head", "thigh_L", "thigh_R",
            "shin_L", "shin_R", "foot_L", "foot_R", "toe_L", "toe_R", "upperarm_L", "upperarm_R", "forearm_L", "forearm_R",
            "hand_L", "hand_R", "cockpit_eye", "muzzle_R", "muzzle_L", "thruster_L", "thruster_R", "thruster_back");

    private static GltfModel load() throws IOException {
        return GltfLoader.load(StandInTitan.glb(), null);
    }

    @Test
    void hasEveryRequiredJointAndClip() throws IOException {
        GltfModel m = load();
        for (String name : REQUIRED) {
            assertTrue(m.nodeByName.containsKey(name), "missing joint " + name);
        }
        assertNotNull(m.animationByName.get("idle"));
        assertNotNull(m.animationByName.get("walk_f"));
        GltfModel.Skin skin = m.skins.get(0);
        assertTrue(skin.joints.length <= 128);
        GltfModel.Primitive p = m.meshes.get(0).primitives.get(0);
        for (int v = 0; v < p.vertexCount(); v++) {
            float sum = p.weights[v * 4] + p.weights[v * 4 + 1] + p.weights[v * 4 + 2] + p.weights[v * 4 + 3];
            assertEquals(1.0f, sum, 1e-5);
            assertTrue(p.joints[v * 4] < skin.joints.length);
        }
    }

    @Test
    void standsOnTheGroundAtTitanHeight() throws IOException {
        GltfModel m = load();
        Pose bind = Pose.bind(m);
        Matrix4f[] sk = Pose.skinMatrices(m, 0, bind.globals(m, null), null);
        GltfModel.Primitive p = m.meshes.get(0).primitives.get(0);
        float min = Float.MAX_VALUE, max = -Float.MAX_VALUE;
        Vector3f out = new Vector3f();
        for (int v = 0; v < p.vertexCount(); v++) {
            Pose.skinPosition(p, v, sk, out);
            assertEquals(p.positions[v * 3 + 1], out.y, 1e-4, "bind pose must not move vertices");
            min = Math.min(min, out.y);
            max = Math.max(max, out.y);
        }
        assertEquals(0.0f, min, 0.1f, "feet on the ground");
        assertTrue(max > 6.5f && max < 7.5f, "about 7 m tall, was " + max);
    }

    @Test
    void trianglesFaceOutward() throws IOException {
        GltfModel.Primitive p = load().meshes.get(0).primitives.get(0);
        for (int t = 0; t < p.indices.length; t += 3) {
            Vector3f a = GltfLoader.vec3(p.positions, p.indices[t]);
            Vector3f b = GltfLoader.vec3(p.positions, p.indices[t + 1]);
            Vector3f c = GltfLoader.vec3(p.positions, p.indices[t + 2]);
            Vector3f n = b.sub(a, new Vector3f()).cross(c.sub(a, new Vector3f()));
            Vector3f vn = GltfLoader.vec3(p.normals, p.indices[t]);
            assertTrue(n.dot(vn) > 0, "triangle " + t / 3 + " winds against its normal");
        }
    }

    @Test
    void walkCycleMovesLegsInOpposition() throws IOException {
        GltfModel m = load();
        GltfModel.Animation walk = m.animationByName.get("walk_f");
        assertEquals(1.0f, walk.duration, 1e-5);
        int footL = m.nodeByName.get("foot_L"), footR = m.nodeByName.get("foot_R");
        float minZL = 9, maxZL = -9, front = -9, back = 9;
        Pose pose = Pose.bind(m);
        for (int i = 0; i <= 20; i++) {
            pose.setBind(m);
            pose.sample(walk, i / 20.0f, true);
            Matrix4f[] g = pose.globals(m, null);
            Vector3f l = g[footL].getTranslation(new Vector3f());
            Vector3f r = g[footR].getTranslation(new Vector3f());
            minZL = Math.min(minZL, l.z);
            maxZL = Math.max(maxZL, l.z);
            assertEquals(0.0f, Math.min(l.y, r.y), 0.15f, "the planted foot stays on the ground, y=" + Math.min(l.y, r.y));
            assertTrue(Math.max(l.y, r.y) < 1.2f, "swing foot clears the ground by a believable amount");
            front = Math.max(front, l.z - r.z);
            back = Math.min(back, l.z - r.z);
        }
        assertTrue(front > 0.5f && back < -0.5f, "the feet swap front and back, range " + back + ".." + front);
        assertTrue(maxZL - minZL > 1.0f, "stride covers more than a metre, was " + (maxZL - minZL));
        // half a cycle later the legs have swapped
        Pose a = Pose.bind(m), b = Pose.bind(m);
        a.sample(walk, 0.25f, false);
        b.sample(walk, 0.75f, false);
        int tl = m.nodeByName.get("thigh_L");
        assertEquals(-b.rotation[tl].x, a.rotation[tl].x, 1e-4);
    }
}
