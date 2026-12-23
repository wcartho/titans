package com.titans.client;

import org.joml.Matrix3f;
import org.joml.Matrix4f;
import org.joml.Quaternionf;
import org.joml.Vector3f;

/**
 * The sword stroke: the hand snaps to the hilt over the shoulder and in the same motion cuts flat across the front from
 * right to left, fast. Then it puts the blade back. No Minecraft classes.
 *
 * <p>Sword space: origin at the guard, +Y to the tip, edges along Z. Everything here is in the torso's rest frame.
 */
final class SwordMove {
    private SwordMove() {}

    static final float GRAB = 0.09F;
    /** The cut itself: out to the right, across, and spent on the left. */
    static final float SWING = 0.17F;
    /** The edge crosses the middle. The server strikes on this beat. */
    static final float STRIKE = 0.27F;
    static final float SWUNG = 0.37F;
    static final float STOWED = 1.12F;
    static final float DONE = 1.38F;
    /** Sword mode: a quick pull back, a very fast cut, a held beat where it lands, and a slow return to guard. */
    static final float B_SWING = 0.14F;
    static final float B_STRIKE = 0.20F;
    static final float B_SWUNG = 0.26F;
    static final float B_HOLD = 0.34F;
    static final float B_END = 0.78F;
    /** Where on the hilt the hand closes, in sword space. */
    static final Vector3f HILT = new Vector3f(0, -0.52F, 0);
    /** On the clamp of the right missile arm: the authored placement of the .blend. */
    static final Matrix4f STOW = new Matrix4f().translationRotate(new Vector3f(-1.26F, 7.28F, -0.995F),
            new Quaternionf(-0.0493F, -0.0005F, 0.9987F, 0.0101F).normalize());

    private record Key(float time, Vector3f hilt, Quaternionf turn) {}

    private static final Key[] KEYS = {
            stowed(GRAB),
            cut(SWING, -2.35F, 6.35F, 0.10F, -30, 14),
            cut(0.22F, -2.30F, 6.05F, 1.00F, 16, 8),
            cut(STRIKE, -1.25F, 5.80F, 1.90F, 74, 3),
            cut(0.32F, -0.45F, 5.62F, 1.85F, 134, 0),
            cut(SWUNG, -0.10F, 5.52F, 1.55F, 176, -3),
            cut(0.56F, -0.02F, 5.45F, 1.40F, 190, -5),
            key(0.76F, -1.45F, 6.40F, 1.40F, 0.25F, 0.90F, 0.35F, 0.6F, -0.4F, 0.6F),
            key(0.92F, -1.80F, 8.05F, 0.05F, -0.30F, 0.35F, -0.88F, 0.2F, 0.8F, 0.35F),
            key(1.02F, -1.55F, 8.10F, -0.65F, -0.28F, -0.62F, -0.72F, 0.1F, -0.7F, 0.65F),
            stowed(STOWED),
    };

    /** The same stroke staged for the pilot: farther forward, just under eye level, so the whole blade crosses the hatch. */
    private static final Key[] SEAT = {
            stowed(GRAB),
            cut(SWING, -1.45F, 6.42F, 2.10F, -8, 6),
            cut(0.22F, -1.15F, 6.34F, 2.50F, 12, 6),
            cut(STRIKE, -0.35F, 6.24F, 2.75F, 56, 5),
            cut(0.32F, 0.45F, 6.14F, 2.65F, 116, 3),
            cut(SWUNG, 0.80F, 6.06F, 2.40F, 165, 1),
            cut(0.56F, 0.86F, 6.00F, 2.30F, 180, 0),
            key(0.76F, -0.75F, 5.95F, 2.30F, 0.30F, 0.88F, 0.38F, 0.6F, -0.4F, 0.6F),
            key(0.92F, -1.85F, 7.20F, 1.25F, -0.35F, 0.80F, -0.48F, 0.3F, 0.6F, 0.7F),
            key(1.02F, -1.65F, 8.00F, -0.45F, -0.28F, -0.35F, -0.88F, 0.1F, -0.9F, 0.4F),
            stowed(STOWED),
    };

    /** The blade held level: {@code sweep} 0 is straight out to the right, 90 ahead, 180 to the left; it leads with the edge. */
    private static Key cut(float time, float x, float y, float z, float sweep, float rise) {
        double a = Math.toRadians(sweep), r = Math.toRadians(rise);
        return key(time, x, y, z, (float) (-Math.cos(a) * Math.cos(r)), (float) Math.sin(r), (float) (Math.sin(a) * Math.cos(r)),
                (float) Math.sin(a), 0, (float) Math.cos(a));
    }

    /**
     * Two hands on a heavy blade: it is held in front of the chest, not out at the side. Two guards that it settles into in turn, and the
     * block, with the broad face of the blade to the enemy.
     */
    private static final Key[][] STANCE = {
            // low ready: the hilt at the waist, the blade standing up and out ahead, edges up and down
            {key(0, -0.42F, 4.80F, 1.55F, 0.10F, 0.80F, 0.60F, 0.0F, 0.60F, -0.80F), key(0, -0.55F, 5.10F, 1.60F, 0.35F, 0.90F, 0.25F, 0.0F, 0.27F, -0.96F)},
            {key(0, -0.38F, 5.15F, 2.15F, 0.10F, 0.80F, 0.60F, 0.0F, 0.60F, -0.80F), key(0, -0.50F, 5.40F, 2.20F, 0.35F, 0.90F, 0.25F, 0.0F, 0.27F, -0.96F)}};
    /** The raised blade stands in front of the chest, tilted off the vertical, its broad face to the enemy. */
    private static final Key[] BLOCK = {key(0, -0.30F, 5.05F, 1.90F, 0.40F, 0.88F, 0.25F, 0.90F, -0.40F, 0.0F),
            key(0, -0.28F, 5.45F, 2.35F, 0.40F, 0.88F, 0.25F, 0.90F, -0.40F, 0.0F)};

    /** Four kinds of cut, round and round: right to left across and down, left to right rising, right to left flat, left to right down. */
    private static final Key[][][] HEAVY = new Key[4][2][];

    /** Positions are for a cut from the right: time, hilt x, y, z, sweep, rise. */
    private static final float[][] CUT_OUT = {
            {0.08F, -1.25F, 6.30F, 0.95F, -35, 22}, {B_SWING, -1.30F, 6.20F, 0.85F, -42, 25}, {0.17F, -1.00F, 5.95F, 1.40F, 5, 10},
            {B_STRIKE, -0.55F, 5.70F, 1.95F, 74, 3}, {0.23F, 0.00F, 5.55F, 2.00F, 134, 0}, {B_SWUNG, 0.45F, 5.50F, 1.85F, 170, -3},
            {B_HOLD, 0.55F, 5.48F, 1.80F, 176, -4}, {0.54F, 0.10F, 5.50F, 1.90F, 118, 12}};
    private static final float[][] CUT_SEAT = {
            {0.08F, -1.10F, 5.90F, 1.90F, -22, 14}, {B_SWING, -1.15F, 5.85F, 1.85F, -27, 16}, {0.17F, -0.80F, 5.62F, 2.40F, 15, 7},
            {B_STRIKE, -0.25F, 5.50F, 2.90F, 56, 4}, {0.23F, 0.35F, 5.45F, 2.90F, 116, 2}, {B_SWUNG, 0.70F, 5.42F, 2.70F, 165, 0},
            {B_HOLD, 0.75F, 5.40F, 2.60F, 180, 0}, {0.54F, 0.20F, 5.45F, 2.45F, 120, 10}};

    static {
        for (int kind = 0; kind < 4; kind++) {
            for (int seat = 0; seat < 2; seat++) {
                HEAVY[kind][seat] = build(kind, seat == 1);
            }
        }
    }

    private static Key[] build(int kind, boolean seated) {
        boolean fromRight = kind % 2 == 0;
        // how the cut falls or climbs on the way: height gained or lost, and the lean of the blade
        float[] rise = {0.55F, -0.5F, 0, 0.45F};
        float[] lean = {14, -12, 0, 12};
        float[][] table = seated ? CUT_SEAT : CUT_OUT;
        Key[] keys = new Key[table.length + 2];
        keys[0] = at(STANCE[seated ? 1 : 0][kind % 2], 0);
        for (int i = 0; i < table.length; i++) {
            float[] r = table[i];
            float u = (r[0] - table[0][0]) / (table[table.length - 1][0] - table[0][0]);
            float x = r[1], sweep = r[4];
            if (!fromRight) {
                x = -0.70F - x; // mirrored about the middle of the stance
                sweep = 180 - sweep;
            }
            float shift = rise[kind] * (1 - 2 * Math.min(1, u * 1.25F)), tilt = lean[kind] * (1 - 2 * Math.min(1, u * 1.25F));
            keys[i + 1] = cut(r[0], x, r[2] + shift, r[3], sweep, r[5] + tilt);
        }
        keys[keys.length - 1] = at(STANCE[seated ? 1 : 0][(kind + 1) % 2], B_END);
        return keys;
    }

    private static Key[] heavy(int count, boolean seated) {
        return HEAVY[Math.floorMod(count - 1, 4)][seated ? 1 : 0];
    }

    private static Key at(Key k, float time) {
        return new Key(time, new Vector3f(k.hilt), new Quaternionf(k.turn));
    }

    private static Key stowed(float time) {
        return new Key(time, STOW.transformPosition(new Vector3f(HILT)), STOW.getNormalizedRotation(new Quaternionf()));
    }

    /** Hilt position, blade direction, and the way its leading edge faces. */
    private static Key key(float time, float x, float y, float z, float bx, float by, float bz, float ex, float ey, float ez) {
        Vector3f blade = new Vector3f(bx, by, bz).normalize();
        Vector3f edge = new Vector3f(ex, ey, ez);
        edge.fma(-edge.dot(blade), blade).normalize();
        return new Key(time, new Vector3f(x, y, z), new Quaternionf().setFromNormalized(new Matrix3f(new Vector3f(blade).cross(edge), blade, edge)));
    }

    static {
        java.util.List<Key[]> all = new java.util.ArrayList<>(java.util.List.of(KEYS, SEAT));
        for (Key[][] kind : HEAVY) {
            all.addAll(java.util.List.of(kind));
        }
        for (Key[] keys : all) {
            for (int i = 1; i < keys.length; i++) {
                if (keys[i].turn.dot(keys[i - 1].turn) < 0) {
                    keys[i].turn.mul(-1);
                }
            }
        }
    }

    /** The sword's placement in the torso frame, on its clamp or in the hand ready, blocking or cutting. */
    static Matrix4f at(float t, boolean seated, float blade, float guard, int count, float age) {
        if (blade <= 0.01F) {
            return at(t, seated);
        }
        // idle, cut and block are one motion: the pose is always the stance, the cut or the block, mixed by how far each is
        Key a = STANCE[seated ? 1 : 0][Math.floorMod(count, 2)], b = BLOCK[seated ? 1 : 0];
        float g = Xo16Rig.ease(guard);
        Vector3f breath = new Vector3f(0.025F * (float) Math.sin(age * 0.07F), 0.03F * (float) Math.sin(age * 0.05F + 1), 0.02F * (float) Math.sin(age * 0.06F + 2));
        Matrix4f base;
        if (t >= 0) {
            // the breathing fades out into the cut and back in at the end of it, so nothing steps
            float time = Math.min(t, B_END);
            float calm = Math.max(0, 1 - time / 0.10F) + Math.max(0, (time - (B_END - 0.22F)) / 0.22F);
            Matrix4f cut = along(heavy(count, seated), time);
            Matrix4f block = place(new Key(0, new Vector3f(b.hilt), new Quaternionf(b.turn)));
            base = g > 0.001F ? blend(cut, block, g) : cut;
            base.translateLocal(breath.mul(Math.min(1, calm)));
        } else {
            Key held = new Key(0, new Vector3f(a.hilt).lerp(b.hilt, g).add(breath.mul(1 - g)), new Quaternionf(a.turn).slerp(b.turn, g));
            base = place(held);
        }
        return blend(new Matrix4f(STOW), base, Xo16Rig.ease(blade));
    }

    private static Matrix4f place(Key k) {
        return new Matrix4f().translationRotate(k.hilt, k.turn).translate(-HILT.x, -HILT.y, -HILT.z);
    }

    private static Matrix4f blend(Matrix4f a, Matrix4f b, float f) {
        return new Matrix4f().translationRotate(a.getTranslation(new Vector3f()).lerp(b.getTranslation(new Vector3f()), f),
                a.getNormalizedRotation(new Quaternionf()).slerp(b.getNormalizedRotation(new Quaternionf()), f));
    }

    static Matrix4f at(float t, boolean seated) {
        Key[] keys = seated ? SEAT : KEYS;
        if (t <= keys[0].time || t >= STOWED) {
            return new Matrix4f(STOW);
        }
        return along(keys, t);
    }

    private static Matrix4f along(Key[] keys, float t) {
        int i = 0;
        while (i < keys.length - 2 && t > keys[i + 1].time) {
            i++;
        }
        Key a = keys[i], b = keys[i + 1], before = keys[Math.max(0, i - 1)], after = keys[Math.min(keys.length - 1, i + 2)];
        float span = b.time - a.time, u = (t - a.time) / span;
        // cubic through the keys, so neither the hand nor the blade ever changes speed abruptly
        float u2 = u * u, u3 = u2 * u;
        float h0 = 2 * u3 - 3 * u2 + 1, h1 = u3 - 2 * u2 + u, h2 = -2 * u3 + 3 * u2, h3 = u3 - u2;
        float ma = before == a ? 0 : span / (b.time - before.time), mb = after == b ? 0 : span / (after.time - a.time);
        Vector3f hilt = new Vector3f(a.hilt).mul(h0).fma(h2, b.hilt)
                .fma(h1 * ma, new Vector3f(b.hilt).sub(before.hilt)).fma(h3 * mb, new Vector3f(after.hilt).sub(a.hilt));
        float[] q = new float[4];
        for (int k = 0; k < 4; k++) {
            q[k] = part(a, k) * h0 + part(b, k) * h2 + (part(b, k) - part(before, k)) * h1 * ma + (part(after, k) - part(a, k)) * h3 * mb;
        }
        Quaternionf turn = new Quaternionf(q[0], q[1], q[2], q[3]).normalize();
        return new Matrix4f().translationRotate(hilt, turn).translate(-HILT.x, -HILT.y, -HILT.z);
    }

    private static float part(Key k, int i) {
        return switch (i) {
            case 0 -> k.turn.x;
            case 1 -> k.turn.y;
            case 2 -> k.turn.z;
            default -> k.turn.w;
        };
    }

    /** 0 with the hand on the gun, 1 with it on the hilt. */
    static float hand(float t) {
        return t < 0 ? 0 : Math.min(Xo16Rig.ease(t / GRAB), 1 - Xo16Rig.ease((t - STOWED) / (DONE - STOWED)));
    }

    /** How far the gun has been handed to the left. */
    static float aside(float t) {
        return t < 0 ? 0 : Math.min(Xo16Rig.ease(t / 0.16F), 1 - Xo16Rig.ease((t - 0.98F) / (DONE - 0.98F)));
    }

    /** The torso winds up to the right and whips through the cut, degrees. */
    static float twist(float t) {
        if (t < 0) {
            return 0;
        }
        float wind = Xo16Rig.ease(t / SWING) * (1 - Xo16Rig.ease((t - SWING) / (SWUNG - SWING)));
        float through = Xo16Rig.ease((t - SWING) / (SWUNG - SWING)) * (1 - Xo16Rig.ease((t - 0.56F) / 0.45F));
        return -30 * wind + 38 * through;
    }

    /** The body leans into the cut. */
    static float bow(float t) {
        return t < 0 ? 0 : 6 * Xo16Rig.ease((t - SWING) / 0.15F) * (1 - Xo16Rig.ease((t - 0.56F) / 0.4F));
    }

    /** Sword mode: the torso coils for the cut, whips through it and stays down in it for the beat it lands. */
    static float heavyTwist(float t, int count) {
        if (t < 0) {
            return 0;
        }
        float wind = Xo16Rig.ease(t / B_SWING) * (1 - Xo16Rig.ease((t - B_SWING) / (B_SWUNG - B_SWING)));
        float through = Xo16Rig.ease((t - B_SWING) / (B_SWUNG - B_SWING)) * (1 - Xo16Rig.ease((t - B_HOLD) / (B_END - B_HOLD)));
        return (Math.floorMod(count - 1, 2) == 0 ? 1 : -1) * (-38 * wind + 46 * through);
    }

    static float heavyBow(float t) {
        return t < 0 ? 0 : 9 * Xo16Rig.ease((t - B_SWING) / 0.09F) * (1 - Xo16Rig.ease((t - B_HOLD) / (B_END - B_HOLD)));
    }
}
