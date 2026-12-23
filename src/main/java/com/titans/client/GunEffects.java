package com.titans.client;

import com.mojang.blaze3d.pipeline.RenderPipeline;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.renderpearl.api.pipeline.BlendFunction;
import com.mojang.renderpearl.api.pipeline.ColorTargetState;
import com.mojang.renderpearl.api.pipeline.CompareOp;
import com.mojang.renderpearl.api.pipeline.DepthStencilState;
import com.mojang.renderpearl.api.pipeline.PrimitiveTopology;
import net.minecraft.client.renderer.BindGroupLayouts;
import net.minecraft.client.renderer.rendertype.RenderSetup;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.rendertype.RenderType;
import net.minecraft.client.renderer.rendertype.RenderTypes;
import net.minecraft.resources.Identifier;
import net.minecraft.util.ARGB;
import net.minecraft.world.phys.Vec3;
import org.joml.Matrix4f;
import org.joml.Vector3f;

/** Emissive effects of the gun: muzzle flash, tracers and spent casings. Positions are absolute world coordinates. */
final class GunEffects {
    private static final Identifier WHITE = Identifier.fromNamespaceAndPath(com.titans.TitansMod.MODID, "textures/effect/white.png");
    /** Fire makes its own light: no shading, no lightmap, and it leaves the depth buffer alone. */
    private static final RenderPipeline FIRE = RenderPipeline.builder()
            .withLocation(Identifier.fromNamespaceAndPath(com.titans.TitansMod.MODID, "pipeline/muzzle_fire"))
            .withVertexShader(Identifier.withDefaultNamespace("core/position_tex_color"))
            .withFragmentShader(Identifier.withDefaultNamespace("core/position_tex_color"))
            .withBindGroupLayout(BindGroupLayouts.PROJECTION)
            .withBindGroupLayout(BindGroupLayouts.DYNAMIC_TRANSFORMS)
            .withBindGroupLayout(BindGroupLayouts.SAMPLER0)
            .withVertexBinding(0, DefaultVertexFormat.POSITION_TEX_COLOR)
            .withPrimitiveTopology(PrimitiveTopology.QUADS)
            .withDepthStencilState(new DepthStencilState(CompareOp.GREATER_THAN_OR_EQUAL, false))
            .withColorTargetState(new ColorTargetState(BlendFunction.TRANSLUCENT))
            .withCull(false)
            .build();
    private static RenderType plume, burst, halo, swirl, plain;
    private static RenderType solid;

    private static final float SLASH_SECONDS = 0.13F;

    private GunEffects() {}

    private static RenderType sprite(String name) {
        return RenderType.create("titan_" + name, RenderSetup.nonOitBuilder(FIRE).withTexture("Sampler0",
                Identifier.fromNamespaceAndPath(com.titans.TitansMod.MODID, "textures/effect/" + name + ".png")).createRenderSetup());
    }

    static RenderType solid() {
        if (solid == null) {
            solid = RenderTypes.entityTranslucent(WHITE);
        }
        return solid;
    }

    private static void load() {
        if (plume == null) {
            plume = sprite("flash_plume");
            burst = sprite("flash_burst");
            halo = sprite("glow");
            swirl = sprite("vortex");
            plain = sprite("white");
        }
    }

    /**
     * A steady jet of fire: two crossed planes of flame, a white-hot core inside and a glow at the nozzle. Origin and
     * direction are in the stack's own space.
     */
    static void jet(SubmitNodeCollector submits, PoseStack stack, Vector3f origin, Vector3f dir, float length, float width, float power, int tint) {
        jet(submits, stack, origin, dir, length, width, power, tint, 0);
    }

    /** With {@code behind}, the flame stands that many blocks further from the viewer, so it frames what it wraps. */
    static void jet(SubmitNodeCollector submits, PoseStack stack, Vector3f origin, Vector3f dir, float length, float width, float power, int tint, float behind) {
        load();
        // work in camera space, so the flame can always turn its broad side to the viewer
        org.joml.Matrix4f pose = stack.last().pose();
        Vector3f o = pose.transformPosition(new Vector3f(origin));
        if (behind > 0) {
            o.fma(behind, new Vector3f(o).normalize());
        }
        Vector3f d = pose.transformDirection(new Vector3f(dir)).normalize();
        Vector3f view = new Vector3f(o).fma(length * 0.3F, d).normalize();
        Vector3f across = new Vector3f(d).cross(view);
        float side = Math.min(1, across.length() * 1.6F); // 0 looking straight up the flame
        across.normalize();
        Vector3f through = new Vector3f(d).cross(across).normalize();
        int outer = ARGB.color((int) (240 * power), ARGB.red(tint), ARGB.green(tint), ARGB.blue(tint));
        PoseStack world = new PoseStack();
        submits.submitCustomGeometry(world, plume, (p, buffer) -> {
            for (int layer = 0; layer < 3; layer++) {
                // a wide ragged flame, a tighter one, and a pale core
                float l = length * (layer == 0 ? 1 : layer == 1 ? 0.72F : 0.45F) * (0.35F + 0.65F * side);
                float w = width * (layer == 0 ? 2.1F : layer == 1 ? 1.3F : 0.75F);
                int color = layer < 2 ? outer : ARGB.color((int) (255 * power), 222, 238, 255);
                Vector3f back = new Vector3f(o).fma(-0.05F * l, d).fma(-0.02F * layer, view), tip = new Vector3f(o).fma(l, d).fma(-0.02F * layer, view);
                Vector3f u = new Vector3f(across).mul(layer == 1 ? -w : w);
                sprite(p, buffer, new Vector3f(back).add(u), new Vector3f(tip).add(u), new Vector3f(tip).sub(u), new Vector3f(back).sub(u), color);
            }
        });
        submits.submitCustomGeometry(world, halo, (p, buffer) -> {
            Vector3f right = new Vector3f(view).cross(0, 1, 0);
            right = right.lengthSquared() < 1.0E-4F ? new Vector3f(1, 0, 0) : right.normalize();
            Vector3f up = new Vector3f(right).cross(view).normalize();
            for (int k = 0; k < 2; k++) {
                float r = k == 0 ? width * 4.2F : width * 1.5F;
                int color = k == 0 ? ARGB.color((int) (130 * power), 255, 166, 84) : ARGB.color((int) (230 * power), 255, 240, 214);
                Vector3f c = new Vector3f(o).fma((k == 0 ? 0.16F : 0.02F) * length, d).fma(-0.05F, view);
                sprite(p, buffer, new Vector3f(c).fma(-r, right).fma(r, up), new Vector3f(c).fma(r, right).fma(r, up),
                        new Vector3f(c).fma(r, right).fma(-r, up), new Vector3f(c).fma(-r, right).fma(-r, up), color);
            }
        });
    }

    /** A swirling disc of light that faces {@code out}: the vortex. Origin and direction in the stack's space. */
    static void vortex(SubmitNodeCollector submits, PoseStack stack, Vector3f origin, Vector3f out, float radius, float power, float age, int caught) {
        load();
        org.joml.Matrix4f pose = stack.last().pose();
        Vector3f o = pose.transformPosition(new Vector3f(origin));
        Vector3f n = pose.transformDirection(new Vector3f(out)).normalize();
        Vector3f a = new Vector3f(n).cross(Math.abs(n.y) > 0.9F ? new Vector3f(1, 0, 0) : new Vector3f(0, 1, 0)).normalize();
        Vector3f b = new Vector3f(n).cross(a).normalize();
        PoseStack world = new PoseStack();
        submits.submitCustomGeometry(world, halo, (p, buffer) -> {
            for (int k = 0; k < 3; k++) {
                float r = radius * (k == 0 ? 1.45F : k == 1 ? 0.95F : 0.4F) * (1 + 0.04F * (float) Math.sin(age * 0.9F + k));
                int color = k == 0 ? ARGB.color((int) (90 * power), 64, 150, 255) : k == 1 ? ARGB.color((int) (110 * power), 120, 214, 255)
                        : ARGB.color((int) (180 * power), 224, 250, 255);
                Vector3f c = new Vector3f(o).fma(0.03F * k, n);
                sprite(p, buffer, new Vector3f(c).fma(-r, a).fma(r, b), new Vector3f(c).fma(r, a).fma(r, b), new Vector3f(c).fma(r, a).fma(-r, b), new Vector3f(c).fma(-r, a).fma(-r, b), color);
            }
        });
        submits.submitCustomGeometry(world, swirl, (p, buffer) -> {
            // two discs turning at different speeds, the smaller one sunk toward the palm
            for (int k = 0; k < 2; k++) {
                float turn = -age * (k == 0 ? 0.21F : 0.37F) + k;
                float r = radius * (k == 0 ? 1.08F : 0.62F);
                Vector3f u = new Vector3f(a).mul((float) Math.cos(turn) * r).fma((float) Math.sin(turn) * r, b);
                Vector3f v = new Vector3f(b).mul((float) Math.cos(turn) * r).fma((float) -Math.sin(turn) * r, a);
                Vector3f c = new Vector3f(o).fma(k == 0 ? 0.10F : -0.06F, n);
                sprite(p, buffer, new Vector3f(c).sub(u).add(v), new Vector3f(c).add(u).add(v), new Vector3f(c).add(u).sub(v), new Vector3f(c).sub(u).sub(v),
                        ARGB.color((int) ((k == 0 ? 225 : 255) * power), 255, 255, 255));
            }
        });
        if (caught > 0) {
            submits.submitCustomGeometry(world, burst, (p, buffer) -> {
                // what has been caught circles in the eye
                for (int k = 0; k < Math.min(caught, 14); k++) {
                    double turn = k * 2.4 - age * 0.33;
                    float at = radius * (0.35F + 0.5F * ((k * 0.37F) % 1));
                    Vector3f c = new Vector3f(o).fma((float) Math.cos(turn) * at, a).fma((float) Math.sin(turn) * at, b).fma(0.12F, n);
                    float r = 0.16F;
                    sprite(p, buffer, new Vector3f(c).fma(-r, a).fma(r, b), new Vector3f(c).fma(r, a).fma(r, b), new Vector3f(c).fma(r, a).fma(-r, b), new Vector3f(c).fma(-r, a).fma(-r, b), 0xFFFFFFFF);
                }
            });
        }
    }

    /** The air the blade has just cut: a pale sheet from its middle to its tip, gone in a moment. */
    static void slash(SubmitNodeCollector submits, PoseStack stack, java.util.ArrayDeque<float[]> trail, Matrix4f sword, float t, boolean heavy) {
        float from = heavy ? SwordMove.B_SWING : SwordMove.SWING, to = heavy ? SwordMove.B_HOLD : SwordMove.SWUNG;
        if (t < from || t > to + SLASH_SECONDS) {
            trail.clear();
            return;
        }
        load();
        if (trail.isEmpty() || trail.peekLast()[0] < t) {
            Vector3f mid = sword.transformPosition(new Vector3f(0, 1.5F, 0)), tip = sword.transformPosition(new Vector3f(0, 5.2F, 0));
            trail.addLast(new float[] {t, mid.x, mid.y, mid.z, tip.x, tip.y, tip.z});
        }
        while (trail.peekFirst()[0] < t - SLASH_SECONDS) {
            trail.removeFirst();
        }
        float[][] at = trail.toArray(new float[0][]);
        submits.submitCustomGeometry(stack, plain, (pose, buffer) -> {
            for (int i = 1; i < at.length; i++) {
                Vector3f lastMid = null, lastTip = null;
                int lastColor = 0;
                for (int k = 0; k <= 5; k++) {
                    float u = k / 5F, age = (t - at[i - 1][0] - (at[i][0] - at[i - 1][0]) * u) / SLASH_SECONDS;
                    Vector3f mid = new Vector3f(at[i - 1][1], at[i - 1][2], at[i - 1][3]).lerp(new Vector3f(at[i][1], at[i][2], at[i][3]), u);
                    Vector3f along = new Vector3f(at[i - 1][4], at[i - 1][5], at[i - 1][6]).lerp(new Vector3f(at[i][4], at[i][5], at[i][6]), u).sub(mid);
                    Vector3f tip = along.normalize().mul(3.7F).add(mid); // frames are far apart in a fast cut: bow the edge between them
                    int color = ARGB.color((int) (120 * Math.max(0, 1 - age) * Math.max(0, 1 - age)), 226, 240, 255);
                    if (lastMid != null) {
                        glowing(pose, buffer, lastMid, lastColor & 0xFFFFFF, 0.5F, 0.5F);
                        glowing(pose, buffer, lastTip, lastColor, 0.5F, 0.5F);
                        glowing(pose, buffer, tip, color, 0.5F, 0.5F);
                        glowing(pose, buffer, mid, color & 0xFFFFFF, 0.5F, 0.5F);
                    }
                    lastMid = mid;
                    lastTip = tip;
                    lastColor = color;
                }
            }
        });
    }

    /** One flat, lit quad. */
    static void lit(PoseStack.Pose pose, VertexConsumer buffer, int color, int light, int overlayCoords, Vector3f a, Vector3f b, Vector3f c, Vector3f d) {
        overlay = overlayCoords;
        quad(pose, buffer, a, b, c, d, color, light);
    }

    private static int overlay;

    static void submit(SubmitNodeCollector submits, TitanGunFx fx, Vec3 camera, int light, int overlayCoords) {
        overlay = overlayCoords;
        PoseStack stack = new PoseStack(); // camera-relative world space
        load();
        if (!fx.tracers.isEmpty()) {
            submits.submitCustomGeometry(stack, halo, (pose, buffer) -> tracers(pose, buffer, fx, camera));
        }
        if (fx.flash > 0.02F) {
            submits.submitCustomGeometry(stack, halo, (pose, buffer) -> flash(pose, buffer, fx, camera, 0));
            submits.submitCustomGeometry(stack, plume, (pose, buffer) -> flash(pose, buffer, fx, camera, 1));
            submits.submitCustomGeometry(stack, burst, (pose, buffer) -> flash(pose, buffer, fx, camera, 2));
        }
        if (!fx.casings.isEmpty()) {
            submits.submitCustomGeometry(stack, solid(), (pose, buffer) -> casings(pose, buffer, fx, camera, light));
        }
    }

    /** Layers: 0 the soft halo, 1 the plume along the barrel, 2 the burst facing the viewer. */
    private static void flash(PoseStack.Pose pose, VertexConsumer buffer, TitanGunFx fx, Vec3 camera, int layer) {
        Vector3f origin = fx.muzzleWorld.subtract(camera).toVector3f();
        Vector3f axis = new Vector3f((float) fx.muzzleDir.x, (float) fx.muzzleDir.y, (float) fx.muzzleDir.z).normalize();
        Vector3f view = new Vector3f(origin).normalize();
        float f = fx.flash;
        // the fire swells as it dies
        float grow = 1.15F - 0.35F * f;
        java.util.Random random = new java.util.Random(fx.flashSeed);
        float length = (2.1F + random.nextFloat() * 1.1F) * grow;
        float width = (0.55F + random.nextFloat() * 0.25F) * grow;
        float spin = random.nextFloat() * 6.2832F;
        boolean flip = random.nextBoolean();
        int white = ARGB.color((int) (255 * Math.min(1, f * 1.4F)), 255, 255, 255);
        if (layer == 1) {
            // one plane turned to the viewer so the plume always has a full side, one across it for body
            Vector3f side = new Vector3f(axis).cross(view);
            float seen = side.length(); // 0 when looking straight down the barrel
            if (seen < 0.05F) {
                return;
            }
            side.normalize();
            Vector3f other = new Vector3f(axis).cross(side).normalize();
            Vector3f back = new Vector3f(origin).fma(-0.12F, axis);
            Vector3f tip = new Vector3f(origin).fma(length, axis);
            for (int plane = 0; plane < 2; plane++) {
                Vector3f across = new Vector3f(plane == 0 ? side : other).mul(flip ? -width : width);
                sprite(pose, buffer, new Vector3f(back).add(across), new Vector3f(tip).add(across),
                        new Vector3f(tip).sub(across), new Vector3f(back).sub(across), white);
            }
            return;
        }
        Vector3f right = new Vector3f(view).cross(0, 1, 0);
        if (right.lengthSquared() < 1.0E-4F) {
            right.set(1, 0, 0);
        }
        right.normalize();
        Vector3f up = new Vector3f(right).cross(view).normalize();
        float cos = (float) Math.cos(spin), sin = (float) Math.sin(spin);
        Vector3f a = new Vector3f(right).mul(cos).fma(sin, up), b = new Vector3f(up).mul(cos).fma(-sin, right);
        float size = layer == 0 ? 2.3F * grow : (0.85F + 0.35F * random.nextFloat()) * grow;
        int color = layer == 0 ? ARGB.color((int) (110 * f), 255, 158, 64) : white;
        Vector3f center = new Vector3f(origin).fma(0.15F, axis).fma(-0.1F * layer, view);
        sprite(pose, buffer, new Vector3f(center).fma(-size, a).fma(size, b), new Vector3f(center).fma(size, a).fma(size, b),
                new Vector3f(center).fma(size, a).fma(-size, b), new Vector3f(center).fma(-size, a).fma(-size, b), color);
    }

    private static void sprite(PoseStack.Pose pose, VertexConsumer buffer, Vector3f a, Vector3f b, Vector3f c, Vector3f d, int color) {
        glowing(pose, buffer, a, color, 0, 0);
        glowing(pose, buffer, b, color, 1, 0);
        glowing(pose, buffer, c, color, 1, 1);
        glowing(pose, buffer, d, color, 0, 1);
    }

    private static void tracers(PoseStack.Pose pose, VertexConsumer buffer, TitanGunFx fx, Vec3 camera) {
        for (TitanGunFx.Tracer t : fx.tracers) {
            Vec3 d = t.to.subtract(t.from);
            double dist = d.length();
            if (dist < 1.0E-3) {
                continue;
            }
            Vec3 dir = d.scale(1.0 / dist);
            double head = Math.min(dist, 1500.0 * t.age + 2.0);
            double tail = Math.max(0, head - 11.0);
            if (tail >= dist) {
                continue;
            }
            Vector3f a = t.from.add(dir.scale(tail)).subtract(camera).toVector3f();
            Vector3f b = t.from.add(dir.scale(head)).subtract(camera).toVector3f();
            Vector3f view = new Vector3f(a).add(b).mul(0.5F);
            // a thin hot streak: constant on-screen thickness, bright core, orange halo, fading to nothing at the tail
            float fade = 1.0F - t.age / 0.12F;
            float thin = 0.016F + 0.0017F * view.length();
            Vector3f across = new Vector3f(b).sub(a).cross(view).normalize();
            for (int layer = 0; layer < 2; layer++) {
                float width = layer == 0 ? thin * 2.2F : thin * 5.5F;
                int headColor = layer == 0 ? ARGB.color((int) (255 * fade), 255, 244, 190) : ARGB.color((int) (120 * fade), 255, 150, 40);
                int tailColor = ARGB.color(0, 255, 150, 40);
                Vector3f side = new Vector3f(across).mul(width);
                // v runs across the sprite's soft profile, u from its edge at the tail to its centre at the head
                glowing(pose, buffer, new Vector3f(a).add(side), tailColor, 0.2F, 0);
                glowing(pose, buffer, new Vector3f(b).add(side), headColor, 0.5F, 0);
                glowing(pose, buffer, new Vector3f(b).sub(side), headColor, 0.5F, 1);
                glowing(pose, buffer, new Vector3f(a).sub(side), tailColor, 0.2F, 1);
            }
        }
    }

    private static void glowing(PoseStack.Pose pose, VertexConsumer buffer, Vector3f p, int color, float u, float v) {
        buffer.addVertex(pose, p.x, p.y, p.z).setUv(u, v).setColor(color);
    }

    private static void casings(PoseStack.Pose pose, VertexConsumer buffer, TitanGunFx fx, Vec3 camera, int light) {
        for (TitanGunFx.Casing c : fx.casings) {
            Vector3f p = c.pos.subtract(camera).toVector3f();
            org.joml.Quaternionf q = new org.joml.Quaternionf().rotationXYZ(c.tumble, c.tumble * 0.7F + 1.0F, c.tumble * 0.3F);
            float hx = 0.045F, hy = 0.045F, hz = 0.13F;
            Vector3f[] v = new Vector3f[8];
            for (int i = 0; i < 8; i++) {
                v[i] = q.transform(new Vector3f((i & 1) == 0 ? -hx : hx, (i & 2) == 0 ? -hy : hy, (i & 4) == 0 ? -hz : hz)).add(p);
            }
            int[][] faces = {{0, 1, 3, 2}, {4, 6, 7, 5}, {0, 4, 5, 1}, {2, 3, 7, 6}, {0, 2, 6, 4}, {1, 5, 7, 3}};
            float[] shade = {0.55F, 1.0F, 0.6F, 0.95F, 0.75F, 0.8F};
            for (int f = 0; f < 6; f++) {
                int color = ARGB.color(255, (int) (225 * shade[f]), (int) (170 * shade[f]), (int) (60 * shade[f]));
                quad(pose, buffer, v[faces[f][0]], v[faces[f][1]], v[faces[f][2]], v[faces[f][3]], color, light);
            }
        }
    }

    private static void quad(PoseStack.Pose pose, VertexConsumer buffer, Vector3f a, Vector3f b, Vector3f c, Vector3f d, int color) {
        quad(pose, buffer, a, b, c, d, color, 0xF000F0);
    }

    private static void quad(PoseStack.Pose pose, VertexConsumer buffer, Vector3f a, Vector3f b, Vector3f c, Vector3f d, int color, int light) {
        Vector3f n = new Vector3f(b).sub(a).cross(new Vector3f(d).sub(a)).normalize();
        vertex(pose, buffer, a, color, 0, 0, light, n);
        vertex(pose, buffer, b, color, 1, 0, light, n);
        vertex(pose, buffer, c, color, 1, 1, light, n);
        vertex(pose, buffer, d, color, 0, 1, light, n);
    }

    private static void vertex(PoseStack.Pose pose, VertexConsumer buffer, Vector3f p, int color, float u, float v, int light, Vector3f n) {
        buffer.addVertex(pose, p.x, p.y, p.z).setColor(color).setUv(u, v)
                .setOverlay(overlay).setLight(light).setNormal(pose, n.x, n.y, n.z);
    }
}
