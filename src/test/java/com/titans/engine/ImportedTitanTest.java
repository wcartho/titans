package com.titans.engine;

import com.titans.engine.anim.Pose;
import com.titans.engine.gltf.GltfLoader;
import org.joml.Matrix4f;
import org.joml.Vector3f;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class ImportedTitanTest {
    @Test
    void correctedPoseIsGroundedAndWalkAlternatesFeet() throws Exception {
        try (var asset = getClass().getResourceAsStream("/assets/titans/models/titan.glb")) {
            assertNotNull(asset);
            var model = GltfLoader.load(asset.readAllBytes(), null);
            var idle = model.animationByName.get("idle");
            var walk = model.animationByName.get("walk_f");
            assertNotNull(idle);
            assertNotNull(walk);
            var pose = Pose.bind(model);
            pose.sample(idle, 0, false);
            Matrix4f[] globals = pose.globals(model, null);
            assertTrue(height(globals, model.nodeByName.get("def_l_wrist"))
                    < height(globals, model.nodeByName.get("def_l_shoulder")) - 1.0F);

            var joints = Pose.skinMatrices(model, 0, globals, null);
            var position = new Vector3f();
            float minHeight = Float.POSITIVE_INFINITY;
            float maxHeight = Float.NEGATIVE_INFINITY;
            for (var mesh : model.meshes) {
                for (var part : mesh.primitives) {
                    assertTrue(model.materials.get(part.material).baseColorImage >= 0);
                    for (int vertex = 0; vertex < part.vertexCount(); vertex++) {
                        Pose.skinPosition(part, vertex, joints, position);
                        minHeight = Math.min(minHeight, position.y);
                        maxHeight = Math.max(maxHeight, position.y);
                    }
                }
            }
            assertEquals(0, minHeight, 0.02F);
            assertEquals(8, maxHeight, 0.02F);

            int leftAnkle = model.nodeByName.get("def_l_ankle");
            int rightAnkle = model.nodeByName.get("def_r_ankle");
            pose.sample(walk, walk.duration * 0.25F, false);
            pose.globals(model, globals);
            assertTrue(height(globals, rightAnkle) - height(globals, leftAnkle) > 0.3F);
            pose.sample(walk, walk.duration * 0.75F, false);
            pose.globals(model, globals);
            assertTrue(height(globals, leftAnkle) - height(globals, rightAnkle) > 0.3F);
        }
    }

    private static float height(Matrix4f[] globals, int node) {
        return globals[node].m31();
    }
}
