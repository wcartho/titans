package com.titans.client;

import com.mojang.blaze3d.pipeline.RenderPipeline;
import com.mojang.blaze3d.platform.NativeImage;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.renderpearl.api.pipeline.PrimitiveTopology;
import com.titans.TitansMod;
import com.titans.engine.anim.Pose;
import com.titans.engine.gltf.GltfLoader;
import com.titans.engine.gltf.GltfModel;
import java.io.IOException;
import java.io.InputStream;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.entity.LivingEntityRenderer;
import net.minecraft.client.renderer.entity.layers.RenderLayer;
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
import com.titans.weapon.Xo16;
import net.minecraft.world.phys.Vec3;
import org.joml.Matrix4f;
import org.joml.Quaternionf;
import org.joml.Vector3f;

/** Submits the engine's skinned triangles to Minecraft's world render passes. */
final class TitanMeshLayer extends RenderLayer<TitanRenderState, TitanModel> implements TitanCockpit.CabinPainter {
    private static final Identifier MODEL = id("models/titan.glb");
    private static final RenderPipeline SOLID = RenderPipelines.entity(
                    new RenderPipelines.EntityParameters(EntityRenderPipelineVariant.SOLID, null))
            .toBuilder()
            .withLocation(id("pipeline/titan_triangles"))
            .withPrimitiveTopology(PrimitiveTopology.TRIANGLES)
            .build();

    private final GltfModel model;
    private final TitanRig rig;
    private final RenderType[] scorched = new RenderType[2];
    private Xo16Gun gun;
    private boolean gunVisible;
    /** Hexagon-texture islands of the cabin atlas: u0, u1, v0, v1. Each is one display. */
    private static final float[][] ISLANDS = {
            {0.513F, 0.764F, 0.018F, 0.454F}, {0.781F, 0.988F, 0.024F, 0.158F},
            {0.662F, 0.808F, 0.371F, 0.484F}, {0.815F, 0.988F, 0.187F, 0.479F}};
    private static final float ISLAND_INSET = -0.007F;
    private static final float SCREEN_LIFT = 0.012F;
    /** Cabin triangles centred ahead of this model-space depth are rim pieces around the opening. */
    private static final float RIM_Z = 0.95F;
    private static final float RIM_UPPER_Z = 0.55F;
    private static final float RIM_UPPER_Y = 6.4F;
    private Matrix4f[] hatchJoints;
    private int hatchLight;
    private int hatchOverlay;
    private final List<Part> parts = new ArrayList<>();

    static TitanMeshLayer load(TitanRenderer renderer, ResourceManager resources) throws IOException {
        try (InputStream stream = resources.open(MODEL)) {
            return new TitanMeshLayer(renderer, GltfLoader.load(stream.readAllBytes(), null));
        }
    }

    private TitanMeshLayer(TitanRenderer renderer, GltfModel model) throws IOException {
        super(renderer);
        this.model = model;
        try {
            this.rig = new TitanRig(model);
        } catch (IllegalArgumentException e) {
            throw new IOException(e.getMessage(), e);
        }
        boolean[] leftArm = Pose.subtreeMask(model, model.nodeByName.get("def_l_shoulder"));
        boolean[] rightArm = Pose.subtreeMask(model, model.nodeByName.get("def_r_shoulder"));
        boolean[] armJoints = new boolean[model.skins.getFirst().joints.length];
        for (int j = 0; j < armJoints.length; j++) {
            int node = model.skins.getFirst().joints[j];
            armJoints[j] = leftArm[node] || rightArm[node];
        }

        List<Identifier> textures = new ArrayList<>();
        for (int index = 0; index < model.images.size(); index++) {
            byte[] image = model.images.get(index).data;
            if (image == null) {
                throw new IOException("Titan texture " + index + " must be embedded");
            }
            Identifier path = id("textures/entity/titan_glb/" + index);
            Minecraft.getInstance().getTextureManager().registerProvider(path, new TextureProvider2d() {
                @Override
                public TextureContents prepareState(ResourceManager ignored, Identifier location) throws IOException {
                    return new TextureContents(NativeImage.read(image), new TextureMetadataSection(true, false, MipmapStrategy.AUTO, 0));
                }
            });
            textures.add(path);
        }
        // the armour again, scarred and burnt
        byte[] armour = model.images.getFirst().data;
        for (int stage = 1; stage <= 2; stage++) {
            int level = stage;
            Identifier path = id("textures/entity/titan_glb/scorched" + stage);
            Minecraft.getInstance().getTextureManager().registerProvider(path, new TextureProvider2d() {
                @Override
                public TextureContents prepareState(ResourceManager ignored, Identifier location) throws IOException {
                    return new TextureContents(TitanDamage.scorch(NativeImage.read(armour), level), new TextureMetadataSection(true, false, MipmapStrategy.AUTO, 0));
                }
            });
            this.scorched[stage - 1] = RenderType.create("titan_triangles", RenderSetup.nonOitBuilder(SOLID)
                    .withTexture("Sampler0", path).useLightmap().useOverlay().createRenderSetup());
        }

        int triangles = 0;
        for (int root : model.rootNodes) {
            GltfModel.Node node = model.nodes.get(root);
            if (node.mesh < 0) {
                continue;
            }
            boolean hatch = "hatch".equals(node.name);
            if (node.skin != 0) {
                throw new IOException("Titan mesh node must use the shared skin: " + node.name);
            }
            for (GltfModel.Primitive geometry : model.meshes.get(node.mesh).primitives) {
                GltfModel.Material material = model.materials.get(geometry.material);
                if (geometry.joints == null || geometry.normals == null || geometry.uv0 == null || material.baseColorImage < 0) {
                    throw new IOException("Titan mesh is missing skin weights, normals, UVs or an albedo texture");
                }
                Identifier albedo = textures.get(material.baseColorImage);
                boolean blended = "BLEND".equals(material.alphaMode);
                RenderType renderType = blended
                        ? RenderTypes.entityTranslucent(albedo)
                        : RenderType.create("titan_triangles", RenderSetup.nonOitBuilder(SOLID)
                                .withTexture("Sampler0", albedo).useLightmap().useOverlay().createRenderSetup());
                RenderType emissive = material.emissiveImage >= 0
                        ? RenderTypes.entityTranslucentEmissive(textures.get(material.emissiveImage)) : null;
                int[] glow = emissive == null ? new int[0] : Skinner.glowing(geometry, model.images.get(material.emissiveImage).data);
                this.parts.add(new Part(geometry, hatch, blended, renderType, emissive, glow, "cockpit".equals(material.name), "armor".equals(material.name)));
                triangles += geometry.indices.length / 3;
            }
        }
        if (this.parts.isEmpty()) {
            throw new IOException("Titan model has no drawable mesh");
        }
        // Drop the cabin's loose rim pieces around the window opening; the frame is drawn as the bezel overlay.
        Matrix4f[] idleJoints = Pose.skinMatrices(model, 0, this.rig.idlePose.globals(model, null), null);
        for (Part part : this.parts) {
            part.cullRim(idleJoints);
            part.findArms(armJoints);
        }
        TitansMod.LOGGER.info("Loaded Titan mesh: {} triangles, {} weighted joints", triangles, model.skins.getFirst().joints.length);
    }

    @Override
    public void submit(PoseStack stack, SubmitNodeCollector submits, int light,
                       TitanRenderState state, float yaw, float pitch) {
        if (state.isInvisible) {
            return;
        }

        TitanRig rig = this.rig;
        if (this.gun == null) {
            this.gun = Xo16Gun.get(Minecraft.getInstance().getResourceManager());
        }
        this.gunVisible = this.gun != null && state.gun != null;
        state.rig.hasGun = this.gunVisible;
        if (this.gunVisible) {
            this.gun.rig.external = state.rig.external;
            this.gun.animate(state.gun, state.reloadSeconds, state.gun.boltLocked);
        }
        rig.pose(state.rig, this.gun == null ? null : this.gun.rig);
        Matrix4f[] joints = rig.skin(state.rig);
        // Submitted geometry is drawn later: another Titan may have posed the shared rig by then.
        Matrix4f gunMatrix = new Matrix4f(rig.gunMatrix);
        Matrix4f swordMatrix = new Matrix4f(rig.swordMatrix);

        stack.pushPose();
        // Undo the living renderer's vanilla model-space transform. GLB metres are world blocks.
        stack.translate(0, 1.501F, 0);
        stack.scale(-1, -1, 1);
        stack.scale(-1, 1, -1); // The living renderer applies a 180-degree facing offset.
        int overlay = LivingEntityRenderer.getOverlayCoords(state, 0);
        if (state.pilotView) {
            // The pilot's displays ride on the spine joint of this same mesh. The hatch is painted in the
            // first-person pass so the outside capture shows the world and not the hatch.
            this.hatchJoints = joints;
            this.hatchLight = light;
            this.hatchOverlay = overlay;
            TitanCockpit.anchor(stack.last().pose(), rig.globals[rig.spine], rig.spineRest, this);
        }
        for (Part part : this.parts) {
            if (state.pilotView) {
                // In the pilot's view the cabin is painted in the first-person pass instead, so the outside capture
                // is the clean world. Only the arms stay in the world: they are what the pilot sees holding the gun.
                if (part.armIndices.length > 0) {
                    submits.submitCustomGeometry(stack, part.renderType,
                            (transform, buffer) -> part.draw(transform, buffer, joints, light, overlay, part.blended, part.armIndices, true));
                }
                continue;
            }
            RenderType skin = state.scorch > 0 && part.armour ? this.scorched[state.scorch - 1] : part.renderType;
            submits.submitCustomGeometry(stack, skin,
                    (transform, buffer) -> part.draw(transform, buffer, joints, light, overlay, part.blended, part.geometry.indices, true));
            if (part.emissive != null && part.glow.length > 0) {
                submits.submitCustomGeometry(stack, part.emissive,
                        (transform, buffer) -> part.draw(transform, buffer, joints, light, overlay, true, part.glow, true));
            }
        }
        TitanSword sword = TitanSword.get(Minecraft.getInstance().getResourceManager());
        boolean drawn = state.rig.blade > 0.01F || state.rig.swordSeconds >= SwordMove.GRAB && state.rig.swordSeconds <= SwordMove.STOWED;
        if (sword != null && (!state.pilotView || drawn)) { // on its clamp it is behind the pilot
            stack.pushPose();
            stack.mulPose(swordMatrix);
            sword.submit(stack, submits, light, overlay);
            stack.popPose();
            if (state.gun != null) {
                GunEffects.slash(submits, stack, state.gun.swordTrail, swordMatrix, state.rig.swordSeconds, state.rig.blade > 0.5F);
            }
        }
        if (!state.pilotView && state.gun != null && state.gun.thrust > 0.03F) {
            // the turbine and the two lower nozzles, placed from the exhaust bones of the .blend
            Matrix4f torso = new Matrix4f(rig.globals[rig.spine]).mul(rig.spineRest.invert(new Matrix4f()));
            float power = state.gun.thrust;
            float flicker = 0.88F + 0.12F * (float) Math.sin(state.ageInTicks * 7.3F);
            for (int i = 0; i < 3; i++) {
                Vector3f nozzle = torso.transformPosition(i == 0 ? new Vector3f(0, 7.02F, -1.42F) : new Vector3f(i == 1 ? 0.50F : -0.50F, 6.18F, -1.02F));
                Vector3f out = torso.transformDirection(new Vector3f(0, i == 0 ? -0.58F : -0.68F, i == 0 ? -0.81F : -0.73F)).normalize();
                GunEffects.jet(submits, stack, nozzle, out, (i == 0 ? 3.6F : 2.5F) * (0.4F + 0.6F * power) * flicker, i == 0 ? 0.55F : 0.32F, power, 0xFFFFFFFF);
            }
        }
        if (state.rig.vortex > 0.25F) {
            Vector3f out = new Matrix4f(rig.globals[rig.spine]).mul(rig.spineRest.invert(new Matrix4f())).transformDirection(new Vector3f(-0.06F, 0.10F, 1)).normalize();
            float power = (state.rig.vortex - 0.25F) / 0.75F;
            GunEffects.vortex(submits, stack, new Vector3f(rig.vortexAt), out, (state.pilotView ? 1.25F : 1.7F) * (0.4F + 0.6F * power), power, state.ageInTicks, state.caught);
        }
        if (!state.pilotView && (state.fires > 0 || state.dropping)) {
            Matrix4f torso = new Matrix4f(rig.globals[rig.spine]).mul(rig.spineRest.invert(new Matrix4f()));
            for (int i = 0; i < state.fires; i++) {
                float[] w = TitanDamage.WOUNDS[i];
                float lick = 0.75F + 0.25F * (float) Math.sin(state.ageInTicks * (0.9F + 0.13F * i) + i * 2.1F);
                Vector3f up = new Vector3f(0.18F * (float) Math.sin(state.ageInTicks * 0.31F + i), 1, 0.18F * (float) Math.cos(state.ageInTicks * 0.27F + i * 2)).normalize();
                GunEffects.jet(submits, stack, torso.transformPosition(new Vector3f(w[0], w[1], w[2])), up, (1.25F + 0.3F * (i % 3)) * lick, 0.42F, 0.8F, 0xFFFFC890);
                Vector3f side = new Vector3f((float) Math.sin(i * 2.4F + state.ageInTicks * 0.11F), 1.5F, (float) Math.cos(i * 1.7F + state.ageInTicks * 0.13F)).normalize();
                GunEffects.jet(submits, stack, torso.transformPosition(new Vector3f(w[0] + 0.16F, w[1] - 0.1F, w[2] - 0.12F)), side, 0.95F * (1.6F - lick), 0.30F, 0.75F, 0xFFFFB070);
            }
            if (state.dropping) {
                // wrapped in the fire of re-entry
                float roar = 0.9F + 0.1F * (float) Math.sin(state.ageInTicks * 3.7F);
                GunEffects.jet(submits, stack, new Vector3f(0, 1.0F, 0), new Vector3f(0, 1, 0), 22 * roar, 2.6F, 0.9F, 0xFFFFFFFF, 3.2F);
                for (int side = -1; side <= 1; side += 2) {
                    GunEffects.jet(submits, stack, new Vector3f(side * 0.9F, 0.3F, 0), new Vector3f(side * 0.12F, 1, -0.05F).normalize(), 9 * roar, 0.7F, 0.9F, 0xFFFFFFFF, 2.2F);
                }
            }
        }
        if (this.gunVisible && this.gun != null && state.rig.blade < 0.35F) { // in sword mode the gun is slung out of sight
            stack.pushPose();
            stack.mulPose(gunMatrix);
            // the muzzle flash lights the gun and the hands behind it
            int gunLight = state.gun.flash > 0.3F
                    ? net.minecraft.util.LightCoordsUtil.pack(Math.max(net.minecraft.util.LightCoordsUtil.block(light), 13), net.minecraft.util.LightCoordsUtil.sky(light))
                    : light;
            this.gun.submit(stack, submits, gunLight, overlay);
            stack.popPose();
            // world positions of the muzzle and the ejection port, for the effects
            Vec3 cam = Minecraft.getInstance().gameRenderer.mainCamera().position();
            Matrix4f toWorld = new Matrix4f(stack.last().pose()).mul(gunMatrix);
            TitanGunFx fx = state.gun;
            Vector3f m = toWorld.transformPosition(new Vector3f(Xo16.MUZZLE_X, Xo16.MUZZLE_Y, Xo16.MUZZLE_Z));
            Vector3f e = toWorld.transformPosition(new Vector3f(Xo16.EJECT_X, Xo16.EJECT_Y, Xo16.EJECT_Z));
            Vector3f back = toWorld.transformPosition(new Vector3f(Xo16.MUZZLE_X, Xo16.MUZZLE_Y, Xo16.MUZZLE_Z - 1));
            Vector3f side = toWorld.transformPosition(new Vector3f(Xo16.EJECT_X - 1, Xo16.EJECT_Y, Xo16.EJECT_Z));
            fx.muzzleWorld = new Vec3(m).add(cam);
            fx.muzzleDir = new Vec3(m).subtract(new Vec3(back)).normalize();
            fx.ejectWorld = new Vec3(e).add(cam);
            fx.ejectDir = new Vec3(side).subtract(new Vec3(e)).normalize();
            GunEffects.submit(submits, fx, cam, light, overlay);
            if (TitansAutotest.ENABLED) {
                TitansAutotest.sample(fx.reloadClock, state.pilotView, toWorld.transformPosition(new Vector3f(0, 0.3F, 2)),
                        stack.last().pose().transformPosition(rig.at(rig.leftArm.wrist)), stack.last().pose().transformPosition(rig.at(rig.leftArm.elbow)));
            }
            if (fx.tossDrum) {
                fx.tossDrum = false;
                Matrix4f drum = toWorld.mul(this.gun.rig.tossed(), new Matrix4f());
                var random = state.titan.getRandom();
                Vector3f hand = toWorld.transformDirection(new Vector3f(1.0F, -0.35F, 0.0F)).normalize();
                fx.drums.add(new TitanGunFx.Drum(new Vec3(drum.transformPosition(new Vector3f(Xo16Rig.DRUM))).add(cam),
                        drum.getNormalizedRotation(new Quaternionf()), new Vec3(hand).scale(2.6 + 1.6 * random.nextDouble()).add(1.6 * random.nextDouble() - 0.8, -2.0, 1.6 * random.nextDouble() - 0.8).add(state.titan.getDeltaMovement().scale(20)), state.titan.ammo() == 0));
            }
            for (TitanGunFx.Drum drum : fx.drums) {
                PoseStack world = new PoseStack(); // camera-relative world space
                world.translate(drum.pos.x - cam.x, drum.pos.y - cam.y - drum.sink(), drum.pos.z - cam.z);
                world.mulPose(new Matrix4f().rotation(drum.rotation));
                world.translate(-Xo16Rig.DRUM.x, -Xo16Rig.DRUM.y, -Xo16Rig.DRUM.z);
                this.gun.submitDrum(world, submits, light, overlay, drum.empty);
            }
        }
        stack.popPose();
    }

    @Override
    public void paintHatch(SubmitNodeCollector submits, PoseStack stack) {
        if (System.getProperty("titans.hide", "").contains("cabin")) {
            return;
        }
        for (Part part : this.parts) {
            if (part.exteriorShell || part.hatch) {
                // The hatch frame is replaced by the bezel overlay; its display surface is painted as a screen.
                continue;
            }
            submits.submitCustomGeometry(stack, part.renderType,
                    (transform, buffer) -> part.draw(transform, buffer, this.hatchJoints, this.hatchLight, this.hatchOverlay, part.blended, part.solidIndices, false));
            if (part.emissive != null && part.glow.length > 0) {
                submits.submitCustomGeometry(stack, part.emissive,
                        (transform, buffer) -> part.draw(transform, buffer, this.hatchJoints, this.hatchLight, this.hatchOverlay, true, part.solidGlow(), false));
            }
        }
    }

    /** Draws every hexagon-textured surface of the cabin as a live display. */
    @Override
    public void paintScreens(SubmitNodeCollector submits, PoseStack stack, RenderType display,
                             java.util.function.IntUnaryOperator colorOfScreen, Vector3f eye) {
        if (System.getProperty("titans.hide", "").contains("screens")) {
            return;
        }
        for (Part part : this.parts) {
            if (part.screenIndices.length == 0) {
                continue;
            }
            // Every display is a window onto the same forward camera image, so they read as one continuous view.
            submits.submitCustomGeometry(stack, display,
                    (transform, buffer) -> part.drawScreens(transform, buffer, this.hatchJoints, eye, colorOfScreen));
        }
    }

    private static Identifier id(String path) {
        return Identifier.fromNamespaceAndPath(TitansMod.MODID, path);
    }

    private static final class Part {
        private final GltfModel.Primitive geometry;
        private final boolean hatch;
        private final boolean blended;
        private final boolean armour;
        private final RenderType renderType;
        private final RenderType emissive;
        private final float[] positions;
        private final float[] normals;
        private final int[] seen;
        /** The triangles that carry any light of their own. */
        private final int[] glow;
        private int[] solidGlow;

        /** Outer armour: left out of the pilot's view so the cabin's side displays show the world beyond the hull. */
        private final boolean exteriorShell;
        private int[] solidIndices;
        private int[] armIndices = new int[0];
        private final int[] screenIndices;
        private final int[] screenOf;

        private Part(GltfModel.Primitive geometry, boolean hatch, boolean blended, RenderType renderType, RenderType emissive,
                     int[] glow, boolean cockpit, boolean armour) {
            this.armour = armour;
            this.geometry = geometry;
            this.hatch = hatch;
            this.blended = blended;
            this.renderType = renderType;
            this.emissive = emissive;
            this.positions = new float[geometry.positions.length];
            this.normals = new float[geometry.normals.length];
            this.seen = new int[geometry.indices.length];
            this.glow = glow;
            this.exteriorShell = !cockpit && !hatch;
            // Triangles lying wholly inside a hexagon-texture island of the cabin atlas are display surfaces.
            int[] all = geometry.indices;
            int[] solid = new int[all.length];
            int[] screens = new int[all.length];
            int[] owner = new int[all.length / 3];
            int solidCount = 0;
            int screenCount = 0;
            for (int t = 0; t + 2 < all.length; t += 3) {
                int island = cockpit ? islandOf(geometry.uv0, all[t], all[t + 1], all[t + 2]) : -1;
                if (island < 0) {
                    System.arraycopy(all, t, solid, solidCount, 3);
                    solidCount += 3;
                } else {
                    owner[screenCount / 3] = island;
                    System.arraycopy(all, t, screens, screenCount, 3);
                    screenCount += 3;
                }
            }
            this.solidIndices = java.util.Arrays.copyOf(solid, solidCount);
            this.screenIndices = java.util.Arrays.copyOf(screens, screenCount);
            this.screenOf = java.util.Arrays.copyOf(owner, screenCount / 3);
        }

        /**
         * A triangle is a display when its centre lies inside one of the hexagon islands of the cabin atlas.
         * The dark frame ring around each island is left to the model.
         */
        private static int islandOf(float[] uv, int a, int b, int c) {
            float u = (uv[a * 2] + uv[b * 2] + uv[c * 2]) / 3;
            float v = (uv[a * 2 + 1] + uv[b * 2 + 1] + uv[c * 2 + 1]) / 3;
            for (int island = 0; island < ISLANDS.length; island++) {
                float[] r = ISLANDS[island];
                if (u >= r[0] + ISLAND_INSET && u <= r[1] - ISLAND_INSET
                        && v >= r[2] + ISLAND_INSET && v <= r[3] - ISLAND_INSET) {
                    return island;
                }
            }
            return -1;
        }

        /** Removes solid triangles that rest ahead of the display plane. They are the opening's rim, not cabin furniture. */
        /** The glowing triangles among those the pilot sees of the cabin. */
        private int[] solidGlow() {
            if (this.solidGlow == null) {
                java.util.Set<Long> lit = new java.util.HashSet<>();
                for (int t = 0; t < this.glow.length; t += 3) {
                    lit.add(key(this.glow, t));
                }
                int[] out = new int[this.solidIndices.length];
                int count = 0;
                for (int t = 0; t < this.solidIndices.length; t += 3) {
                    if (lit.contains(key(this.solidIndices, t))) {
                        System.arraycopy(this.solidIndices, t, out, count, 3);
                        count += 3;
                    }
                }
                this.solidGlow = java.util.Arrays.copyOf(out, count);
            }
            return this.solidGlow;
        }

        private static long key(int[] triangles, int t) {
            return (long) triangles[t] << 42 | (long) triangles[t + 1] << 21 | triangles[t + 2];
        }

        /** Triangles skinned mostly to the arms: the part of the Titan the pilot sees holding the gun. */
        private void findArms(boolean[] armJoint) {
            if (!this.exteriorShell || this.geometry.weights == null) {
                return;
            }
            int[] all = this.geometry.indices;
            int[] arms = new int[all.length];
            int count = 0;
            for (int t = 0; t + 2 < all.length; t += 3) {
                float share = 0;
                for (int k = 0; k < 3; k++) {
                    int vertex = all[t + k];
                    for (int i = 0; i < 4; i++) {
                        if (armJoint[this.geometry.joints[vertex * 4 + i]]) {
                            share += this.geometry.weights[vertex * 4 + i] / 3;
                        }
                    }
                }
                if (share > 0.5F) {
                    System.arraycopy(all, t, arms, count, 3);
                    count += 3;
                }
            }
            this.armIndices = java.util.Arrays.copyOf(arms, count);
        }

        private void cullRim(Matrix4f[] joints) {
            if (this.screenIndices.length == 0) {
                return;
            }
            Vector3f[] corner = {new Vector3f(), new Vector3f(), new Vector3f()};
            Vector3f normal = new Vector3f();
            Vector3f scratch = new Vector3f();
            int[] kept = new int[this.solidIndices.length];
            int count = 0;
            for (int t = 0; t < this.solidIndices.length; t += 3) {
                float z = 0;
                float y = 0;
                for (int k = 0; k < 3; k++) {
                    this.skin(this.solidIndices[t + k], joints, corner[k], normal, scratch);
                    z += corner[k].z / 3;
                    y += corner[k].y / 3;
                }
                // Loose wall pieces around the window: ahead of the pilot and above the consoles.
                boolean rim = z > RIM_Z || z > RIM_UPPER_Z && y > RIM_UPPER_Y;
                if (!rim) {
                    System.arraycopy(this.solidIndices, t, kept, count, 3);
                    count += 3;
                }
            }
            this.solidIndices = java.util.Arrays.copyOf(kept, count);
        }

        private void drawScreens(PoseStack.Pose transform, VertexConsumer buffer, Matrix4f[] joints, Vector3f eye,
                                 java.util.function.IntUnaryOperator colorOfScreen) {
            Vector3f position = new Vector3f();
            Vector3f normal = new Vector3f();
            Vector3f scratch = new Vector3f();
            for (int t = 0; t < this.screenIndices.length; t += 3) {
                int island = this.screenOf[t / 3];
                int color = colorOfScreen.applyAsInt(island);
                float[] r = ISLANDS[island];
                for (int k : new int[] {0, 1, 2, 2}) {
                    int vertex = this.screenIndices[t + k];
                    this.skin(vertex, joints, position, normal, scratch);
                    // Lift each vertex a little toward the pilot so the display wins the depth test against its own
                    // surface. Per-vertex lifting keeps neighbouring triangles joined.
                    normal.normalize();
                    float side = normal.dot(eye.x - position.x, eye.y - position.y, eye.z - position.z) < 0 ? -1 : 1;
                    position.fma(side * SCREEN_LIFT, normal);
                    transform.pose().transformPosition(position);
                    buffer.addVertex(position.x, position.y, position.z)
                            .setUv((this.geometry.uv0[vertex * 2] - r[0]) / (r[1] - r[0]),
                                    (this.geometry.uv0[vertex * 2 + 1] - r[2]) / (r[3] - r[2]))
                            .setColor(color);
                }
            }
        }

        private void skin(int vertex, Matrix4f[] joints, Vector3f position, Vector3f normal, Vector3f scratch) {
            int xyz = vertex * 3;
            position.zero();
            normal.zero();
            for (int influence = 0; influence < 4; influence++) {
                int index = vertex * 4 + influence;
                float weight = this.geometry.weights[index];
                if (weight == 0) {
                    continue;
                }
                Matrix4f joint = joints[this.geometry.joints[index]];
                joint.transformPosition(this.geometry.positions[xyz], this.geometry.positions[xyz + 1],
                        this.geometry.positions[xyz + 2], scratch);
                position.fma(weight, scratch);
                joint.transformDirection(this.geometry.normals[xyz], this.geometry.normals[xyz + 1],
                        this.geometry.normals[xyz + 2], scratch);
                normal.fma(weight, scratch);
            }
        }

        private void draw(PoseStack.Pose transform, VertexConsumer buffer, Matrix4f[] joints,
                          int light, int overlay, boolean useQuads, int[] triangles, boolean cull) {
            Skinner.skin(this.geometry, new org.joml.Matrix4f(transform.pose()), joints, this.positions, this.normals);
            int count = triangles.length;
            if (cull && !this.blended) {
                count = Skinner.visible(triangles, this.positions, this.normals, this.seen);
                triangles = this.seen;
            }
            // The translucent entity pass sorts quads: there each triangle's second half is degenerate.
            Skinner.write(buffer, triangles, count, useQuads, this.positions, this.geometry.uv0, this.normals, overlay, light);
        }
    }
}
