package com.titans.client;

import com.mojang.blaze3d.pipeline.RenderPipeline;
import com.mojang.blaze3d.platform.NativeImage;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.renderpearl.api.pipeline.PrimitiveTopology;
import com.titans.TitansMod;
import com.titans.engine.gltf.GltfLoader;
import com.titans.engine.gltf.GltfModel;
import java.io.IOException;
import java.io.InputStream;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.pipeline.RenderPipelines;
import net.minecraft.client.renderer.pipeline.variant.EntityRenderPipelineVariant;
import net.minecraft.client.renderer.rendertype.RenderSetup;
import net.minecraft.client.renderer.rendertype.RenderType;
import net.minecraft.client.renderer.rendertype.RenderTypes;
import net.minecraft.client.renderer.texture.MipmapStrategy;
import net.minecraft.client.renderer.texture.TextureContents;
import net.minecraft.client.renderer.texture.TextureProvider2d;
import net.minecraft.client.resources.metadata.texture.TextureMetadataSection;
import net.minecraft.resources.Identifier;
import net.minecraft.server.packs.resources.ResourceManager;
import org.joml.Matrix4f;

/**
 * The XO-16 chaingun: the converted Titanfall viewmodel, skinned on the CPU like the Titan, with its mechanisms
 * (ammo belt, sprocket, bolt, reload) driven from {@link TitanGunFx}. Gun space: +Z along the barrel, +Y up, +X to the left.
 */
final class Xo16Gun {
    private static final RenderPipeline SOLID = RenderPipelines.entity(
                    new RenderPipelines.EntityParameters(EntityRenderPipelineVariant.SOLID, null))
            .toBuilder()
            .withLocation(id("pipeline/xo16_triangles"))
            .withPrimitiveTopology(PrimitiveTopology.TRIANGLES)
            .build();

    final Xo16Rig rig;
    private final Matrix4f[] restJoints, emptyJoints;
    private final List<Part> parts = new ArrayList<>();
    private static Xo16Gun instance;
    private static boolean failed;

    static Xo16Gun get(ResourceManager resources) {
        if (instance == null && !failed) {
            try (InputStream stream = resources.open(id("models/xo16.glb"))) {
                instance = new Xo16Gun(GltfLoader.load(stream.readAllBytes(), null));
            } catch (IOException | RuntimeException e) {
                TitansMod.LOGGER.error("Could not load the XO-16 model", e);
                failed = true;
            }
        }
        return instance;
    }

    private Xo16Gun(GltfModel model) throws IOException {
        this.rig = new Xo16Rig(model);
        this.restJoints = this.rig.restJoints(false);
        this.emptyJoints = this.rig.restJoints(true);
        boolean[] drumJoints = this.rig.drumJoints();

        List<Identifier> textures = new ArrayList<>();
        for (int index = 0; index < model.images.size(); index++) {
            textures.add(texture("textures/entity/xo16/" + index, model.images.get(index).data));
        }
        for (int root : model.rootNodes) {
            GltfModel.Node node = model.nodes.get(root);
            if (node.mesh < 0) {
                continue;
            }
            for (GltfModel.Primitive geometry : model.meshes.get(node.mesh).primitives) {
                GltfModel.Material material = model.materials.get(geometry.material);
                Identifier albedo = textures.get(material.baseColorImage);
                RenderType type = solid(albedo);
                RenderType emissive = material.emissiveImage >= 0
                        ? RenderTypes.entityTranslucentEmissive(textures.get(material.emissiveImage)) : null;
                this.parts.add(new Part(geometry, type, emissive,
                        emissive == null ? new int[0] : Skinner.glowing(geometry, model.images.get(material.emissiveImage).data), drumJoints));
            }
        }
        TitansMod.LOGGER.info("Loaded XO-16: {} parts, {} joints", this.parts.size(), model.skins.getFirst().joints.length);
    }

    private static Identifier texture(String name, byte[] png) {
        Identifier path = id(name);
        Minecraft.getInstance().getTextureManager().registerProvider(path, new TextureProvider2d() {
            @Override
            public TextureContents prepareState(ResourceManager ignored, Identifier location) throws IOException {
                return new TextureContents(NativeImage.read(png), new TextureMetadataSection(true, false, MipmapStrategy.AUTO, 0));
            }
        });
        return path;
    }

    private static RenderType solid(Identifier texture) {
        return RenderType.create("xo16_triangles", RenderSetup.nonOitBuilder(SOLID)
                .withTexture("Sampler0", texture).useLightmap().useOverlay().createRenderSetup());
    }

    /** A lit, textured triangle material from an embedded image. */
    static RenderType solid(String name, byte[] png) {
        return solid(texture(name, png));
    }

    void animate(TitanGunFx fx, float reloadSeconds, boolean boltLocked) {
        this.rig.animate(fx.fed - fx.feedLag, fx.feedLag, fx.rounds, fx.bolt, boltLocked, reloadSeconds);
    }

    void submit(PoseStack stack, SubmitNodeCollector submits, int light, int overlay) {
        Matrix4f[] joints = this.rig.joints;
        if (joints == null) {
            return;
        }
        for (Part part : this.parts) {
            submits.submitCustomGeometry(stack, part.renderType,
                    (transform, buffer) -> part.draw(transform, buffer, joints, light, overlay, false, part.geometry.indices));
            if (part.emissive != null && part.glow.length > 0) {
                submits.submitCustomGeometry(stack, part.emissive,
                        (transform, buffer) -> part.draw(transform, buffer, joints, light, overlay, true, part.glow));
            }
        }
    }

    /** The drum and the rounds in it, lying where the Titan threw them. The stack is at the gun's origin. */
    void submitDrum(PoseStack stack, SubmitNodeCollector submits, int light, int overlay, boolean empty) {
        Matrix4f[] joints = empty ? this.emptyJoints : this.restJoints;
        for (Part part : this.parts) {
            if (part.drum.length > 0) {
                submits.submitCustomGeometry(stack, part.renderType,
                        (transform, buffer) -> part.draw(transform, buffer, joints, light, overlay, false, part.drum));
            }
        }
    }

    private static Identifier id(String path) {
        return Identifier.fromNamespaceAndPath(TitansMod.MODID, path);
    }

    private static final class Part {
        private final GltfModel.Primitive geometry;
        private final RenderType renderType;
        private final RenderType emissive;
        private final int[] drum;
        private final float[] positions;
        private final float[] normals;
        private final int[] glow;
        private final int[] seen;

        private Part(GltfModel.Primitive geometry, RenderType renderType, RenderType emissive, int[] glow, boolean[] drumJoints) {
            this.geometry = geometry;
            this.renderType = renderType;
            this.emissive = emissive;
            this.positions = new float[geometry.positions.length];
            this.normals = new float[geometry.normals.length];
            this.glow = glow;
            this.seen = new int[geometry.indices.length];
            int[] all = geometry.indices;
            int[] own = new int[all.length];
            int count = 0;
            for (int t = 0; t + 2 < all.length; t += 3) {
                float share = 0;
                for (int i = 0; i < 4; i++) {
                    share += drumJoints[geometry.joints[all[t] * 4 + i]] ? geometry.weights[all[t] * 4 + i] : 0;
                }
                if (share > 0.5F) {
                    System.arraycopy(all, t, own, count, 3);
                    count += 3;
                }
            }
            this.drum = java.util.Arrays.copyOf(own, count);
        }

        private void draw(com.mojang.blaze3d.vertex.PoseStack.Pose transform, VertexConsumer buffer, Matrix4f[] joints,
                          int light, int overlay, boolean quads, int[] triangles) {
            Skinner.skin(this.geometry, new org.joml.Matrix4f(transform.pose()), joints, this.positions, this.normals);
            int count = Skinner.visible(triangles, this.positions, this.normals, this.seen);
            Skinner.write(buffer, this.seen, count, quads, this.positions, this.geometry.uv0, this.normals, overlay, light);
        }
    }
}
