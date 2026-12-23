package com.titans.client;

import org.joml.Matrix3f;
import org.joml.Quaternionf;
import org.joml.Vector3f;

/** Small things a Titan does while nobody is aboard. No Minecraft classes. */
final class IdleActs {
    private IdleActs() {}

    static final int NONE = 0, SURVEY = 1, CHECK_GUN = 2, SHOULDERS = 3, THUMBS_UP = 4, FLEX_HAND = 5;
    private static final float[] LENGTH = {0, 7.5F, 6.5F, 4.2F, 3.4F, 4.6F};

    static float length(int act) {
        return LENGTH[act];
    }

    /** What an act adds to the resting pose. */
    static final class Pose {
        float yaw, pitch, roll, eyeYaw, eyePitch;
        /** Weight shifted onto one leg, metres to the left. */
        float lean;
        /** 0..1: the gun brought up in front, and turned over for a look, degrees. */
        float gunUp, gunRoll, gunYaw;
        /** 0..1: the left hand taken to {@link #hand}. */
        float handWeight;
        final Vector3f hand = new Vector3f();
        final Quaternionf turn = new Quaternionf();
        float[] fingers = Xo16Rig.RELAXED;
        float leftShrug, rightShrug;
    }

    private static final float[] FIST = {82, 98, 62, 82, 98, 62, 84, 98, 62, 0, 0, 0};

    private static float hold(float t, float in, float from, float to, float out) {
        return Math.min(Xo16Rig.ease((t - from) / in), 1 - Xo16Rig.ease((t - to) / out));
    }

    private static Quaternionf hand(Vector3f fingers, Vector3f thumb) {
        Vector3f x = new Vector3f(fingers).normalize();
        Vector3f z = new Vector3f(thumb).fma(-thumb.dot(x), x).normalize();
        return new Quaternionf().setFromNormalized(new Matrix3f(x, new Vector3f(z).cross(x), z));
    }

    static Pose at(int act, float t) {
        Pose p = new Pose();
        if (act == NONE || t < 0 || t > LENGTH[act]) {
            return p;
        }
        switch (act) {
            case SURVEY -> {
                // left, a pause, right, a second look, back; the eye always gets there first
                float body = sweep(t), eye = sweep(t + 0.28F);
                p.yaw = 38 * body;
                p.eyeYaw = 24 * (eye - body) + 7 * eye;
                p.pitch = 3 * hold(t, 0.8F, 1.0F, 5.0F, 1.0F);
                p.lean = 0.10F * body;
                p.eyePitch = -6 * hold(t, 0.3F, 2.0F, 2.5F, 0.4F) + 7 * hold(t, 0.3F, 4.4F, 4.9F, 0.4F);
            }
            case CHECK_GUN -> {
                float up = hold(t, 1.1F, 0, 5.2F, 1.2F);
                p.gunUp = up;
                p.gunRoll = -34 * hold(t, 0.7F, 1.5F, 2.5F, 0.6F) + 42 * hold(t, 0.7F, 3.0F, 4.2F, 0.7F);
                p.gunYaw = 16 * up;
                p.pitch = 7 * up;
                p.yaw = -8 * up;
                p.eyePitch = 10 * up;
                p.eyeYaw = -6 * up + 8 * hold(t, 0.4F, 3.0F, 4.0F, 0.4F);
            }
            case SHOULDERS -> {
                float cycle = hold(t, 0.4F, 0, 3.6F, 0.6F);
                p.leftShrug = 13 * cycle * (float) Math.max(0, Math.sin(t * 3.0));
                p.rightShrug = 13 * cycle * (float) Math.max(0, Math.sin(t * 3.0 - 1.6));
                p.roll = 4.5F * cycle * (float) Math.sin(t * 1.5);
                p.yaw = 7 * cycle * (float) Math.sin(t * 1.5 + 0.7);
                p.lean = 0.12F * cycle * (float) Math.sin(t * 1.5);
                p.pitch = -4 * cycle;
            }
            case THUMBS_UP -> {
                float w = hold(t, 0.65F, 0.05F, 2.5F, 0.8F);
                p.handWeight = w;
                float pump = 0.10F * (float) Math.exp(-5 * Math.max(0, t - 0.68F)) * (float) Math.sin(Math.max(0, t - 0.68F) * 14);
                p.hand.set(1.62F, 5.95F + pump, 1.98F);
                p.turn.set(hand(new Vector3f(-0.72F, 0.05F, 0.60F), new Vector3f(0, 1, 0.05F)));
                p.fingers = FIST;
                p.yaw = -7 * w;
                p.pitch = 3 * w + 4 * hold(t, 0.25F, 0.9F, 1.1F, 0.3F);
                p.eyePitch = 5 * hold(t, 0.2F, 0.9F, 1.1F, 0.25F);
            }
            case FLEX_HAND -> {
                float w = hold(t, 0.9F, 0, 3.5F, 1.0F);
                p.handWeight = w;
                p.hand.set(1.05F, 4.95F, 1.75F);
                float turnOver = Xo16Rig.ease((t - 1.9F) / 0.6F);
                p.turn.set(hand(new Vector3f(-0.65F, 0.35F, 0.60F), new Vector3f(-0.5F + turnOver, 0.6F, -0.7F + 0.5F * turnOver)));
                // opens and closes, finger after finger
                float[] f = new float[12];
                for (int i = 0; i < 12; i++) {
                    float grip = 0.5F + 0.5F * (float) Math.sin(t * 4.2 - (i / 3) * 0.55);
                    f[i] = i < 9 ? 6 + grip * (i % 3 == 1 ? 88 : 62) : grip * 25;
                }
                p.fingers = f;
                p.pitch = 7 * w;
                p.yaw = 6 * w;
                p.eyePitch = 13 * w;
                p.eyeYaw = 7 * w;
            }
            default -> { }
        }
        return p;
    }

    private static float sweep(float t) {
        return Xo16Rig.ease((t - 0.4F) / 1.1F) - 1.9F * Xo16Rig.ease((t - 2.5F) / 1.6F) + 0.45F * Xo16Rig.ease((t - 4.5F) / 0.7F) + 0.45F * Xo16Rig.ease((t - 6.0F) / 1.2F);
    }
}
