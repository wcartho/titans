package com.titans.client;

import com.mojang.blaze3d.vertex.PoseStack;
import com.titans.entity.TitanRocket;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.entity.EntityRenderer;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.entity.state.EntityRenderState;
import net.minecraft.client.renderer.state.level.CameraRenderState;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.world.phys.Vec3;
import org.joml.Matrix4f;
import org.joml.Quaternionf;
import org.joml.Vector3f;

/** A shoulder missile: a finned body with a warhead band, burning at the tail. */
public class TitanRocketRenderer extends EntityRenderer<TitanRocket, TitanRocketRenderer.State> {
    public static class State extends EntityRenderState {
        Vector3f heading = new Vector3f(0, 0, 1);
        float age;
        float spin;
    }

    private static final float RADIUS = 0.075F;
    /** Along the body from tail to nose: position, radius, colour. */
    private static final float[][] PROFILE = {{-0.46F, 0.6F}, {-0.40F, 1}, {0.16F, 1}, {0.17F, 1.06F}, {0.24F, 1.06F}, {0.25F, 1}, {0.36F, 0.82F}, {0.45F, 0.42F}, {0.49F, 0}};
    private static final int[] SHADES = {0xFF2B2D2E, 0xFF5B6048, 0xFFD07A2A, 0xFFD07A2A, 0xFFD07A2A, 0xFFB9B4A4, 0xFFB9B4A4, 0xFF3A3A3A};

    public TitanRocketRenderer(EntityRendererProvider.Context context) {
        super(context);
    }

    @Override
    public State createRenderState() {
        return new State();
    }

    @Override
    public void extractRenderState(TitanRocket rocket, State s, float pt) {
        super.extractRenderState(rocket, s, pt);
        Vec3 v = rocket.getDeltaMovement();
        if (v.lengthSqr() > 1.0E-6) {
            s.heading = v.toVector3f().normalize();
        }
        s.age = rocket.tickCount + pt;
        s.spin = s.age * 0.6F;
    }

    @Override
    public void submit(State s, PoseStack stack, SubmitNodeCollector submits, CameraRenderState camera) {
        super.submit(s, stack, submits, camera);
        stack.pushPose();
        stack.translate(0, 0.17F, 0);
        stack.mulPose(new Matrix4f().rotation(new Quaternionf().rotationTo(new Vector3f(0, 0, 1), s.heading).rotateZ(s.spin)));
        submits.submitCustomGeometry(stack, GunEffects.solid(), (pose, buffer) -> {
            int sides = 10;
            for (int ring = 0; ring < PROFILE.length - 1; ring++) {
                for (int k = 0; k < sides; k++) {
                    float a = (float) (k * 2 * Math.PI / sides), b = (float) ((k + 1) * 2 * Math.PI / sides);
                    GunEffects.lit(pose, buffer, SHADES[ring], s.lightCoords, OverlayTexture.NO_OVERLAY,
                            point(PROFILE[ring], a), point(PROFILE[ring], b), point(PROFILE[ring + 1], b), point(PROFILE[ring + 1], a));
                }
            }
            for (int f = 0; f < 4; f++) {
                float a = (float) (f * Math.PI / 2);
                Vector3f out = new Vector3f((float) Math.cos(a), (float) Math.sin(a), 0);
                GunEffects.lit(pose, buffer, 0xFF33362E, s.lightCoords, OverlayTexture.NO_OVERLAY,
                        new Vector3f(out).mul(RADIUS).add(0, 0, -0.18F), new Vector3f(out).mul(RADIUS * 2.5F).add(0, 0, -0.38F),
                        new Vector3f(out).mul(RADIUS * 2.5F).add(0, 0, -0.47F), new Vector3f(out).mul(RADIUS).add(0, 0, -0.45F));
            }
        });
        if (s.age > 3.5F) {
            float flicker = 0.85F + 0.15F * (float) Math.sin(s.age * 5.1F);
            GunEffects.jet(submits, stack, new Vector3f(0, 0, -0.44F), new Vector3f(0, 0, -1), 1.5F * flicker, 0.20F, 1, 0xFFFFFFFF);
        }
        stack.popPose();
    }

    private static Vector3f point(float[] ring, float a) {
        return new Vector3f((float) Math.cos(a) * RADIUS * ring[1], (float) Math.sin(a) * RADIUS * ring[1], ring[0]);
    }
}
