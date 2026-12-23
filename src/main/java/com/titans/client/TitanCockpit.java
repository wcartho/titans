package com.titans.client;

import com.mojang.blaze3d.pipeline.RenderPipeline;
import com.mojang.blaze3d.pipeline.RenderTarget;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.renderpearl.api.pipeline.BlendFunction;
import com.mojang.renderpearl.api.pipeline.ColorTargetState;
import com.mojang.renderpearl.api.pipeline.CompareOp;
import com.mojang.renderpearl.api.pipeline.DepthStencilState;
import com.mojang.renderpearl.api.pipeline.PrimitiveTopology;
import com.mojang.renderpearl.api.textures.FilterMode;
import com.mojang.renderpearl.api.textures.GpuTexture;
import com.mojang.renderpearl.api.textures.GpuTextureView;
import com.titans.TitansMod;
import com.titans.entity.TitanAccess;
import com.titans.entity.TitanEntity;
import com.titans.weapon.Arsenal;
import com.titans.weapon.Xo16;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.renderer.BindGroupLayouts;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.rendertype.RenderSetup;
import net.minecraft.client.renderer.rendertype.RenderType;
import net.minecraft.client.renderer.state.level.CameraRenderState;
import net.minecraft.client.renderer.texture.ExternalTextureProvider;
import net.minecraft.client.renderer.texture.TextureResources;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.util.ARGB;
import net.minecraft.util.Mth;
import org.joml.Matrix4f;

/**
 * Pilot-only displays. The cabin, frame and hatch are the Titan model's own meshes. This class only draws what
 * the pilot alone sees: four display panels that fill the model's front viewport, and the projected readouts.
 * The panels are fixed to the model's spine joint, so they follow the cabin as it pitches.
 */
public final class TitanCockpit {
    private static final Identifier OUTSIDE = id("frame/cockpit_outside");
    private static final int AMBER = 0xFFD59F53;
    private static final int SIGNAL = 0xFF7EEBD3;
    private static final int HUD_TRACK = 0xA0102028;
    private static final int FULL_LIGHT = 0xF000F0;

    /** HUD frame on the flat upper part of the hatch's inner panel (model space, spine rest pose). */
    private static final float HUD_Y = 6.90F;
    private static final float HUD_Z = 0.65F;

    private static final RenderType PROJECTED = RenderType.create("titan_projected_hud",
            RenderSetup.nonOitBuilder(pipeline("cockpit_hud", false)).createRenderSetup());
    private static final RenderType FILTER = RenderType.create("titan_view_filter",
            RenderSetup.nonOitBuilder(pipeline("cockpit_filter", false)).createRenderSetup());
    private static final RenderType DISPLAY = RenderType.create("titan_forward_feed",
            RenderSetup.nonOitBuilder(pipeline("cockpit_feed", true)).withTexture("Sampler0", OUTSIDE).createRenderSetup());

    /** Start-up order of the displays (hatch first, then the walls), indexed like the mesh layer's islands. */
    private static final int[] FEED_ORDER = {3, 0, 2, 1};

    /** Outline of the hatch's display panel in the cabin's rest pose (x, y), measured from the GLB. */
    private static final float[][] PANEL_OUTLINE = {{-0.529F, 6.761F}, {-0.529F, 6.662F}, {-0.526F, 6.562F}, {-0.518F, 6.463F}, {-0.511F, 6.364F}, {-0.503F, 6.264F}, {-0.496F, 6.165F}, {-0.488F, 6.066F}, {-0.480F, 5.967F}, {-0.473F, 5.867F}, {-0.407F, 5.829F}, {-0.308F, 5.829F}, {-0.208F, 5.829F}, {-0.109F, 5.829F}, {-0.009F, 5.829F}, {0.090F, 5.829F}, {0.190F, 5.829F}, {0.289F, 5.829F}, {0.389F, 5.829F}, {0.471F, 5.849F}, {0.479F, 5.948F}, {0.487F, 6.048F}, {0.494F, 6.147F}, {0.502F, 6.246F}, {0.509F, 6.345F}, {0.517F, 6.445F}, {0.525F, 6.544F}, {0.529F, 6.643F}, {0.529F, 6.743F}, {0.527F, 6.842F}, {0.525F, 6.942F}, {0.523F, 7.041F}, {0.520F, 7.141F}, {0.475F, 7.224F}, {0.406F, 7.293F}, {0.307F, 7.303F}, {0.208F, 7.311F}, {0.109F, 7.316F}, {0.009F, 7.316F}, {-0.090F, 7.316F}, {-0.190F, 7.313F}, {-0.289F, 7.304F}, {-0.388F, 7.295F}, {-0.463F, 7.237F}, {-0.519F, 7.159F}, {-0.522F, 7.060F}, {-0.525F, 6.960F}, {-0.527F, 6.861F}};
    /** The panel's surface depth by height (y, z): it curves toward the pilot toward the top. */
    private static final float[][] PANEL_DEPTH = {{5.83F, 1.005F}, {6.20F, 0.99F}, {6.40F, 0.95F}, {6.60F, 0.875F}, {7.00F, 0.85F}, {7.32F, 0.81F}};
    private static final float FRAME_SCALE = 0.42F;
    private static final float BEZEL_WIDTH = 0.0085F / FRAME_SCALE;
    /** Height where the lower hatch meets the upper hatch on the panel, from the joint weights of the mesh. */
    private static final float HATCH_SEAM_Y = 6.55F;
    private static final float BEZEL_LIFT = 0.012F;
    private static final int FILTER_COLOR = 0x58D69A3C;
    /** Through the display pipeline: power 0 draws the dark glass colour, alpha 0 keeps the reticle off. */
    private static final int BEZEL_COLOR = ARGB.color(0, 0, 255, 0);
    /** A hair-thin lighter edge on the outside of the frame gives it a machined bevel. */
    private static final float BEZEL_EDGE = 0.0022F / FRAME_SCALE;
    private static final int BEZEL_EDGE_COLOR = ARGB.color(0, 70, 255, 0);

    private static final Matrix4f MODEL_TO_CAMERA = new Matrix4f();
    private static final Matrix4f SPINE_RELATIVE = new Matrix4f();
    private static final Matrix4f SPINE_REST_INVERSE = new Matrix4f();
    private static CabinPainter cabin;
    private static final org.joml.Vector3f EYE = new org.joml.Vector3f();
    private static boolean anchored;
    private static boolean loggedEye;
    private static TextureResources outside;

    private TitanCockpit() {}

    /** Called by the Titan mesh layer while drawing the piloted Titan: model space to camera-relative world space. */
    static void anchor(Matrix4f modelToCamera, Matrix4f spinePose, Matrix4f spineRest, CabinPainter painter) {
        MODEL_TO_CAMERA.set(modelToCamera);
        SPINE_RELATIVE.set(spinePose).mul(spineRest.invert(SPINE_REST_INVERSE));
        cabin = painter;
        modelToCamera.invert(new Matrix4f()).transformPosition(EYE.zero());
        anchored = true;
        if (!loggedEye) {
            loggedEye = true;
            var eye = modelToCamera.invert(new Matrix4f()).transformPosition(new org.joml.Vector3f());
            TitansMod.LOGGER.info("Titan cockpit: pilot eye in model space is ({}, {}, {}); HUD frame is (0, {}, {})",
                    eye.x, eye.y, eye.z, HUD_Y, HUD_Z);
        }
    }

    /** The mesh layer draws the hatch and the hexagon-textured displays here, in the first-person pass. */
    interface CabinPainter {
        void paintHatch(SubmitNodeCollector submits, PoseStack stack);

        void paintScreens(SubmitNodeCollector submits, PoseStack stack, RenderType display,
                          java.util.function.IntUnaryOperator colorOfScreen, org.joml.Vector3f eye);
    }

    private static RenderPipeline pipeline(String name, boolean textured) {
        RenderPipeline.Builder builder = RenderPipeline.builder()
                .withLocation(id("pipeline/" + name))
                .withVertexShader(Identifier.withDefaultNamespace("core/position_tex_color"))
                .withFragmentShader(id("core/" + ("cockpit_filter".equals(name) ? "cockpit_hud" : name)))
                .withBindGroupLayout(BindGroupLayouts.PROJECTION)
                .withBindGroupLayout(BindGroupLayouts.DYNAMIC_TRANSFORMS)
                .withVertexBinding(0, DefaultVertexFormat.POSITION_TEX_COLOR)
                .withPrimitiveTopology(PrimitiveTopology.QUADS)
                .withDepthStencilState(DepthStencilState.DEFAULT)
                .withColorTargetState(ColorTargetState.DEFAULT)
                .withCull(false);
        if ("cockpit_filter".equals(name)) {
            // A translucent wash over the whole view.
            builder.withColorTargetState(new ColorTargetState(BlendFunction.TRANSLUCENT))
                    .withDepthStencilState(new DepthStencilState(CompareOp.ALWAYS_PASS, false));
        }
        if ("cockpit_hud".equals(name)) {
            builder.withColorTargetState(new ColorTargetState(BlendFunction.TRANSLUCENT))
                    .withDepthStencilState(new DepthStencilState(CompareOp.GREATER_THAN_OR_EQUAL, false));
        }
        if (textured) {
            builder.withBindGroupLayout(BindGroupLayouts.SAMPLER0);
        }
        if ("cockpit_feed".equals(name)) {
            builder.withBindGroupLayout(BindGroupLayouts.GLOBALS);
        }
        return builder.build();
    }

    public static void capture(float partialTick) {
        TitanEntity titan = TitanCamera.pilotedTitan();
        if (titan == null) {
            release();
            return;
        }
        if (!showCabin(titan, partialTick)) {
            return;
        }

        var minecraft = Minecraft.getInstance();
        RenderTarget target = minecraft.gameRenderer.mainRenderTarget();
        GpuTexture source = target.getColorTexture();
        if (source == null) {
            return;
        }
        var device = RenderSystem.getDevice();
        if (outside == null || outside.texture().getWidth(0) != target.width
                || outside.texture().getHeight(0) != target.height || outside.texture().getFormat() != source.getFormat()) {
            release();
            GpuTexture texture = device.createTexture(() -> "Titan forward camera",
                    GpuTexture.USAGE_COPY_DST | GpuTexture.USAGE_TEXTURE_BINDING, source.getFormat(), target.width, target.height, 1, 1);
            GpuTextureView view = device.createTextureView(texture);
            outside = new TextureResources(texture, view, RenderSystem.getSamplerCache().getClampToEdge(FilterMode.LINEAR));
            minecraft.getTextureManager().registerProvider(OUTSIDE, new ExternalTextureProvider(outside));
        }
        // The cabin pass samples this copy while Minecraft writes to the main target.
        device.createCommandEncoder().copyTextureToTexture(source, outside.texture(), 0, 0, 0, 0, 0, target.width, target.height);
    }

    public static void release() {
        if (outside != null) {
            Minecraft.getInstance().getTextureManager().release(OUTSIDE);
            outside.close();
            outside = null;
        }
    }

    private static boolean showCabin(TitanEntity titan, float partialTick) {
        float p = titan.accessProgress(partialTick);
        return switch (titan.access()) {
            case BOARDING -> p > 0.67F;
            case EXITING -> p < 0.42F;
            case READY, BOOTING -> true;
        };
    }

    public static void submit(SubmitNodeCollector submits, CameraRenderState camera) {
        TitanEntity titan = TitanCamera.pilotedTitan();
        float pt = camera.cameraEntityPartialTicks;
        boolean ready = anchored;
        anchored = false;
        if (!ready || titan == null || outside == null || camera.isPanoramicMode || !showCabin(titan, pt)) {
            return;
        }
        TitanAccess access = titan.access();
        float progress = titan.accessProgress(pt);
        float latch = access == TitanAccess.BOOTING ? TitanCamera.latchImpact(titan.accessElapsed(pt)) : 0;
        TitanCamera motion = TitanCamera.INSTANCE;

        // The hand pass has its own field of view. Match the world pass so the panels register with the model.
        float handTan = (float) Math.tan(camera.hudFov * Mth.DEG_TO_RAD * 0.5F);
        float match = Math.clamp(handTan * camera.projectionMatrix.m11(), 0.6F, 1.6F);
        PoseStack stack = new PoseStack();
        stack.scale(match, match, 1);
        stack.mulPose(camera.viewRotationMatrix);
        stack.mulPose(MODEL_TO_CAMERA);
        float elapsed = titan.accessElapsed(pt);
        float dashLean = Mth.lerp(pt, titan.dashLeanO, titan.dashLean);
        float shake = Math.clamp(dashLean * 0.24F + Math.abs(motion.rollOffset()) * 0.027F
                + Math.abs(latch) * 0.4F, 0, 0.66F);
        if (cabin != null) {
            cabin.paintHatch(submits, stack);
            cabin.paintScreens(submits, stack, DISPLAY, island -> {
                float feedAge = elapsed - TitanAccess.VIEW_FEED_TICK - FEED_ORDER[island] * TitanAccess.VIEW_FEED_INTERVAL;
                float power = switch (access) {
                    case READY -> 1;
                    case BOARDING -> 0;
                    case EXITING -> 1 - TitanAccess.ease(progress, 0, 0.105F);
                    case BOOTING -> feedAge < 0 ? 0 : (feedAge >= 2.2F && feedAge < 3.6F)
                            ? 0.39F : 0.69F + 0.31F * TitanAccess.ease(feedAge, 0, 11);
                };
                float sync = access == TitanAccess.BOOTING ? TitanAccess.ease(feedAge, 0, 11) : 1;
                return ARGB.color(access == TitanAccess.READY && !Minecraft.getInstance().gui.hud.isHidden()
                        ? 255 - Math.round(120 * TitanGunFx.of(titan).hitMarker) : 0,
                        Math.round(255 * power), Math.round(255 * sync), Math.round(255 * shake));
            }, EYE);
        }
        stack.mulPose(SPINE_RELATIVE);
        if (access != TitanAccess.BOARDING && !Boolean.getBoolean("titans.noBezel")) {
            // The frame is an overlay: drawn from the same model anchor but shrunk toward the eye, which keeps it exactly
            // where it appears on screen while putting it nearer than everything it frames.
            PoseStack frame = new PoseStack();
            frame.scale(FRAME_SCALE, FRAME_SCALE, FRAME_SCALE);
            frame.scale(match, match, 1);
            frame.mulPose(camera.viewRotationMatrix);
            frame.mulPose(MODEL_TO_CAMERA);
            frame.mulPose(SPINE_RELATIVE);
            submits.submitCustomGeometry(frame, DISPLAY, TitanCockpit::drawBezel);
        }
        if (!Minecraft.getInstance().gui.hud.isHidden()) {
            // Plane-local axes: x to the pilot's right, y up, -z away from the pilot (model +Z is forward, +X is left).
            stack.translate(0, HUD_Y, HUD_Z);
            stack.scale(-1, 1, -1);
            drawInstruments(submits, stack, titan, access, progress, pt);
        }
        // A dusty, sun-bleached wash over everything the pilot sees (view space, in front of the whole scene).
        submits.submitCustomGeometry(new PoseStack(), FILTER, (pose, buffer) -> {
            for (float[] c : new float[][] {{-1, -1}, {1, -1}, {1, 1}, {-1, 1}}) {
                buffer.addVertex(pose, c[0], c[1], -0.25F).setUv(0, 0).setColor(filterColor());
            }
        });
    }

    /** Ammunition: segmented bar of the magazine, the round count, and the reload sweep. */
    private static void drawAmmo(SubmitNodeCollector submits, PoseStack stack, TitanEntity titan, float pt) {
        int ammo = titan.ammo();
        int reload = titan.reloadLeft();
        float reloadProgress = reload > 0 ? 1.0F - (reload - pt) / Xo16.RELOAD_TICKS : 0;
        boolean empty = ammo == 0 && reload == 0;
        int color = empty ? 0xFFFF7B5C : reload > 0 ? AMBER : 0xFFE6F2F4;
        Component line = reload > 0 ? Component.translatable("hud.titans.reloading")
                : empty ? Component.translatable("hud.titans.empty")
                : Component.translatable("hud.titans.ammo").append(Component.literal("  " + ammo + "/" + Xo16.MAGAZINE));
        label(submits, stack, 0.12F, 0.085F, line, color);
        float spin = titan.gunSpin();
        submits.submitCustomGeometry(stack, PROJECTED, (pose, buffer) -> {
            float x0 = 0.12F, width = 0.17F, step = width / Xo16.MAGAZINE;
            int lit = reload > 0 ? Math.round(reloadProgress * Xo16.MAGAZINE) : ammo;
            for (int i = 0; i < Xo16.MAGAZINE; i++) {
                int tint = i < lit ? (empty ? 0xFFFF7B5C : reload > 0 ? AMBER : 0xFFE6F2F4) : 0x60204048;
                face(x0 + i * step, 0.052F, x0 + (i + 0.62F) * step, 0.068F, 0.003F, tint).emit(pose, buffer, tint);
            }
            // feed-wheel spin gauge under the magazine
            if (spin > 0.01F) {
                bar(pose, buffer, x0, 0.040F, width, 0.004F, spin, SIGNAL);
            }
        });
    }

    private static Component keyName(net.minecraft.client.KeyMapping key) {
        Component name = key.getTranslatedKeyMessage();
        if (name.getString().length() <= 4) {
            return name;
        }
        return Component.literal(switch (key.saveString()) {
            case "key.mouse.left" -> "LMB";
            case "key.mouse.right" -> "RMB";
            case "key.mouse.middle" -> "MMB";
            default -> name.getString().substring(0, 4);
        });
    }

    /** A system that recharges: its name and key when ready, a filling bar while it is not. */
    private static void drawSystem(SubmitNodeCollector submits, PoseStack stack, float x, float y, String name, net.minecraft.client.KeyMapping key,
                                   boolean busy, float charge) {
        boolean ready = charge >= 1 && !busy;
        int color = busy ? AMBER : ready ? 0xFFE6F2F4 : 0xFF8FA6AA;
        label(submits, stack, x, y, Component.translatable(name).append(Component.literal("  "))
                .append(ready ? Component.literal("[").append(keyName(key)).append("]")
                        : Component.literal(busy ? "" : Math.round(Math.clamp(charge, 0.0F, 1.0F) * 100) + "%")), color);
        submits.submitCustomGeometry(stack, PROJECTED, (pose, buffer) ->
                bar(pose, buffer, x, y - 0.034F, 0.17F, 0.008F, Math.clamp(charge, 0.0F, 1.0F), busy ? AMBER : ready ? 0xFF83DED2 : 0xFF6E8E92));
    }

    /** The desert wash, turning to alarm red as the hull fails. */
    private static int filterColor() {
        TitanEntity titan = TitanCamera.pilotedTitan();
        if (titan == null) {
            return FILTER_COLOR;
        }
        float h = TitanDamage.health(titan);
        boolean doomed = titan.state() == com.titans.entity.TitanState.DOOMED;
        float danger = doomed ? 1 : Math.clamp((0.35F - h) / 0.35F, 0.0F, 1.0F);
        if (danger <= 0) {
            return FILTER_COLOR;
        }
        float pulse = 0.5F + 0.5F * (float) Math.sin(System.nanoTime() / 1.0E9 * (doomed ? 9 : 5));
        return net.minecraft.util.ARGB.srgbLerp(danger * (0.35F + 0.5F * pulse), FILTER_COLOR, 0x80D02410);
    }

    private static float panelDepth(float y) {
        float[][] d = PANEL_DEPTH;
        if (y <= d[0][0]) {
            return d[0][1];
        }
        for (int i = 1; i < d.length; i++) {
            if (y <= d[i][0]) {
                return Mth.lerp((y - d[i - 1][0]) / (d[i][0] - d[i - 1][0]), d[i - 1][1], d[i][1]);
            }
        }
        return d[d.length - 1][1];
    }

    /** One even black frame around the hatch display. It rides on the spine like the model. */
    private static void drawBezel(PoseStack.Pose pose, VertexConsumer buffer) {
        int n = PANEL_OUTLINE.length;
        for (int i = 0; i < n; i++) {
            float[] a = PANEL_OUTLINE[i];
            float[] b = PANEL_OUTLINE[(i + 1) % n];
            float[] before = PANEL_OUTLINE[Math.floorMod(i - 1, n)];
            float[] after = PANEL_OUTLINE[(i + 2) % n];
            float[] sa = bezelNormal(before, b);
            float[] sb = bezelNormal(a, after);
            strip(pose, buffer, a, b, sa, sb, BEZEL_WIDTH * 0.5F, -BEZEL_WIDTH * 0.5F, BEZEL_COLOR);
            strip(pose, buffer, a, b, sa, sb, BEZEL_WIDTH * 0.5F + BEZEL_EDGE, BEZEL_WIDTH * 0.5F, BEZEL_EDGE_COLOR);
        }
        // The line where the two hatches meet. It spans the panel from edge to edge.
        float seamHalf = 0.527F;
        float[] left = {-seamHalf, HATCH_SEAM_Y};
        float[] right = {seamHalf, HATCH_SEAM_Y};
        float[] up = {0, 1};
        strip(pose, buffer, left, right, up, up, BEZEL_WIDTH * 0.5F, -BEZEL_WIDTH * 0.5F, BEZEL_COLOR);
        strip(pose, buffer, left, right, up, up, BEZEL_WIDTH * 0.5F + BEZEL_EDGE, BEZEL_WIDTH * 0.5F, BEZEL_EDGE_COLOR);
    }

    /** Outward unit normal (in the panel's x/y plane) at the joint between two outline points. */
    private static float[] bezelNormal(float[] before, float[] after) {
        float tx = after[0] - before[0];
        float ty = after[1] - before[1];
        float length = Mth.sqrt(tx * tx + ty * ty);
        return new float[] {ty / length, -tx / length};
    }

    private static void strip(PoseStack.Pose pose, VertexConsumer buffer, float[] a, float[] b, float[] na, float[] nb,
                              float outer, float inner, int color) {
        float[][] corners = {
                {a[0] + na[0] * outer, a[1] + na[1] * outer}, {a[0] + na[0] * inner, a[1] + na[1] * inner},
                {b[0] + nb[0] * inner, b[1] + nb[1] * inner}, {b[0] + nb[0] * outer, b[1] + nb[1] * outer}};
        for (float[] c : corners) {
            buffer.addVertex(pose, c[0], c[1], panelDepth(c[1]) - BEZEL_LIFT).setUv(0, 0).setColor(color);
        }
    }

    private static void drawInstruments(SubmitNodeCollector submits, PoseStack stack, TitanEntity titan,
                                        TitanAccess access, float progress, float pt) {
        if (access == TitanAccess.BOARDING) {
            return;
        }
        if (access == TitanAccess.BOOTING) {
            float elapsed = titan.accessElapsed(pt);
            if (elapsed >= TitanAccess.VIEW_FEED_TICK) {
                String phase = elapsed >= TitanAccess.ALIGN_TICK ? "hud.titans.aligning"
                        : elapsed >= TitanAccess.LINK_POWER_TICK ? "hud.titans.linking" : "hud.titans.power_bus";
                centeredLabel(submits, stack, 0, -0.02F, Component.translatable(phase), AMBER);
            }
            return;
        }
        if (access == TitanAccess.EXITING) {
            if (progress < 0.12F) {
                label(submits, stack, -0.12F, -0.10F, Component.translatable("hud.titans.exiting"), AMBER);
            }
            return;
        }

        float hull = Math.clamp(titan.getHealth() / titan.getMaxHealth(), 0, 1);
        if (titan.state() == com.titans.entity.TitanState.DOOMED) {
            boolean blink = (titan.tickCount / 5) % 2 == 0;
            centeredLabel(submits, stack, 0.0F, 0.245F, Component.translatable("hud.titans.critical"), blink ? 0xFFFF4B33 : 0xFFFFB08A);
            centeredLabel(submits, stack, -0.12F, -0.135F, Component.translatable("hud.titans.eject", TitansClient.DISEMBARK.getTranslatedKeyMessage()), blink ? 0xFFFFE0B0 : 0xFFFF7B5C);
        }
        float charge = titan.getDashCharges();
        float exitHeld = TitansClient.exitHoldProgress();
        int max = titan.maxDashCharges();
        int integrityTint = hull < 0.3F ? 0xFFFFB66D : 0xFFC8F4FA;
        submits.submitCustomGeometry(stack, PROJECTED, (pose, buffer) -> {
            bar(pose, buffer, -0.17F, 0.158F, 0.34F, 0.011F, hull, integrityTint);
            float width = 0.17F / max;
            for (int i = 0; i < max; i++) {
                bar(pose, buffer, 0.12F + i * width, -0.046F, width * 0.83F, 0.011F,
                        Math.clamp(charge - i, 0, 1), 0xFF83DED2);
            }
            if (exitHeld > 0) {
                bar(pose, buffer, -0.30F, -0.188F, 0.17F, 0.010F, exitHeld, AMBER);
            }
        });

        centeredLabel(submits, stack, 0, 0.19F, Component.translatable("hud.titans.hull")
                .append(Component.literal("  " + Math.round(hull * 100) + "%")), integrityTint);
        label(submits, stack, 0.12F, -0.010F, Component.translatable("hud.titans.dash")
                .append(Component.literal("  " + (int) charge + "/" + max)), SIGNAL);
        if (titan.state() != com.titans.entity.TitanState.DOOMED) {
            label(submits, stack, -0.30F, -0.152F,
                    titan.tickCount / 70 % 2 == 0 ? Component.translatable("hud.titans.exit_hint", TitansClient.DISEMBARK.getTranslatedKeyMessage())
                            : Component.translatable("hud.titans.eject_hint", TitansClient.DISEMBARK.getTranslatedKeyMessage()), 0xFFE6F2F4);
        }
        if (titan.bladeOut()) {
            centeredLabel(submits, stack, -0.02F, -0.19F, Component.translatable("hud.titans.blade_mode", TitansClient.GUN.getTranslatedKeyMessage()), 0xFFFFD27A);
        }
        drawAmmo(submits, stack, titan, pt);
        drawSystem(submits, stack, 0.12F, -0.082F, "hud.titans.missiles", TitansClient.MISSILES, titan.salvoLeft() > 0,
                1 - (titan.salvoWait() - pt) / Arsenal.SALVO_COOLDOWN);
        drawSystem(submits, stack, 0.12F, -0.152F, "hud.titans.sword", TitansClient.SWORD, titan.strokeLeft() > 0,
                1 - (titan.strokeWait() - pt) / Arsenal.STROKE_COOLDOWN);
        drawSystem(submits, stack, -0.35F, 0.098F, "hud.titans.vortex", Minecraft.getInstance().options.keyUse, titan.vortexUp(), titan.vortexEnergy());
        drawSystem(submits, stack, -0.35F, 0.028F, "hud.titans.smoke", TitansClient.SMOKE, false, 1 - (titan.smokeWait() - pt) / Arsenal.SMOKE_COOLDOWN);
        drawSystem(submits, stack, -0.35F, -0.042F, "hud.titans.core", TitansClient.CORE, titan.coreLeft() > 0,
                titan.coreLeft() > 0 ? titan.coreLeft() / (float) Arsenal.CORE_TICKS : titan.coreCharge());
        int heading = Math.floorMod(Math.round(Mth.wrapDegrees(titan.getYRot(pt))) + 180, 360);
        label(submits, stack, -0.35F, 0.19F, Component.literal(String.format(Locale.ROOT, "HDG %03d°", heading)), 0xFFE6F2F4);
    }

    private static final float LABEL_SCALE = 0.0032F;

    private static void centeredLabel(SubmitNodeCollector submits, PoseStack stack, float x, float y, Component value, int color) {
        label(submits, stack, x - Minecraft.getInstance().font.width(value) * LABEL_SCALE * 0.5F, y, value, color);
    }

    private static void label(SubmitNodeCollector submits, PoseStack stack, float x, float y, Component value, int color) {
        stack.pushPose();
        stack.translate(x, y, 0.004F);
        stack.scale(LABEL_SCALE, -LABEL_SCALE, LABEL_SCALE);
        submits.submitText(stack, 0, 0, value.getVisualOrderText(), true, Font.DisplayMode.NORMAL, FULL_LIGHT, color, 0, 0);
        stack.popPose();
    }

    private static void bar(PoseStack.Pose pose, VertexConsumer buffer, float x, float y, float width, float height,
                            float value, int color) {
        int rim = 0xB02A555D;
        face(x - 0.002F, y - 0.002F, x + width + 0.002F, y + height + 0.002F, -0.001F, rim)
                .emit(pose, buffer, rim);
        face(x, y, x + width, y + height, 0.001F, HUD_TRACK).emit(pose, buffer, HUD_TRACK);
        if (value > 0) {
            face(x, y, x + width * value, y + height, 0.003F, color).emit(pose, buffer, color);
        }
    }


    private static Quad face(float x0, float y0, float x1, float y1, float z, int color) {
        return new Quad(new Vec(x0, y1, z), new Vec(x0, y0, z), new Vec(x1, y0, z), new Vec(x1, y1, z), color);
    }

    private static Identifier id(String path) {
        return Identifier.fromNamespaceAndPath(TitansMod.MODID, path);
    }

    private record Vec(float x, float y, float z) {
        void emit(PoseStack.Pose pose, VertexConsumer buffer, int color, float u, float v) {
            buffer.addVertex(pose, this.x, this.y, this.z).setUv(u, v).setColor(color);
        }
    }

    private record Quad(Vec a, Vec b, Vec c, Vec d, int color) {
        void emit(PoseStack.Pose pose, VertexConsumer buffer, int tint) {
            this.a.emit(pose, buffer, tint, 1, 0);
            this.b.emit(pose, buffer, tint, 1, 1);
            this.c.emit(pose, buffer, tint, 0, 1);
            this.d.emit(pose, buffer, tint, 0, 0);
        }
    }
}
