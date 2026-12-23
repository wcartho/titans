package com.titans.client;

import com.mojang.blaze3d.vertex.PoseStack;
import com.titans.TitansMod;
import com.titans.engine.gltf.GltfLoader;
import com.titans.engine.gltf.GltfModel;
import java.io.IOException;
import java.io.InputStream;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.rendertype.RenderType;
import net.minecraft.resources.Identifier;
import net.minecraft.server.packs.resources.ResourceManager;

/** The Titan sword: a rigid mesh, drawn wherever {@link TitanRig#swordMatrix} says. */
final class TitanSword {
    private static TitanSword instance;
    private static boolean failed;
    private final GltfModel.Primitive mesh;
    private final RenderType type;

    static TitanSword get(ResourceManager resources) {
        if (instance == null && !failed) {
            try (InputStream stream = resources.open(Identifier.fromNamespaceAndPath(TitansMod.MODID, "models/sword.glb"))) {
                instance = new TitanSword(GltfLoader.load(stream.readAllBytes(), null));
            } catch (IOException | RuntimeException e) {
                TitansMod.LOGGER.error("Could not load the Titan sword", e);
                failed = true;
            }
        }
        return instance;
    }

    private TitanSword(GltfModel model) {
        this.mesh = model.meshes.getFirst().primitives.getFirst();
        this.type = Xo16Gun.solid("textures/entity/sword/0", model.images.getFirst().data);
    }

    void submit(PoseStack stack, SubmitNodeCollector submits, int light, int overlay) {
        float[] p = this.mesh.positions, n = this.mesh.normals, uv = this.mesh.uv0;
        submits.submitCustomGeometry(stack, this.type, (pose, buffer) -> {
            for (int i : this.mesh.indices) {
                buffer.addVertex(pose, p[i * 3], p[i * 3 + 1], p[i * 3 + 2]).setColor(-1).setUv(uv[i * 2], uv[i * 2 + 1])
                        .setOverlay(overlay).setLight(light).setNormal(pose, n[i * 3], n[i * 3 + 1], n[i * 3 + 2]);
            }
        });
    }
}
