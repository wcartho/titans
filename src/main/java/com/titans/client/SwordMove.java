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
    static final float B_SWING = 0.16F;
    static final float B_STRIKE = 0.24F;
    static final float B_SWUNG = 0.32F;
    static final float B_HOLD = 0.44F;
    static final float B_END = 0.78F;
    /** How far the torso coils for the cut and whips through it, degrees. */
    static float TWIST_WIND = Float.parseFloat(System.getProperty("titans.twistWind", "72")), TWIST_THROUGH = Float.parseFloat(System.getProperty("titans.twistThrough", "84"));
    /** Where on the hilt the hand closes, in sword space. */
    static final Vector3f HILT = new Vector3f(0, -0.52F, 0);
    /** In sword mode both hands are choked up under the blade: the grip is the middle of the two fists. */
    static final Vector3f GRIP = new Vector3f(0, 0.33F, 0);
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
    private static Key cut(float time, float x, float y, float z, float sweep, float rise, float roll) {
        double a = Math.toRadians(sweep), r = Math.toRadians(rise);
        Key k = key(time, x, y, z, (float) (-Math.cos(a) * Math.cos(r)), (float) Math.sin(r), (float) (Math.sin(a) * Math.cos(r)),
                (float) Math.sin(a), 0, (float) Math.cos(a));
        k.turn.rotateY((float) Math.toRadians(roll));
        return k;
    }

    private static Key cut(float time, float x, float y, float z, float sweep, float rise) {
        return cut(time, x, y, z, sweep, rise, 0);
    }

    /**
     * Two hands on a heavy blade: it is held in front of the chest, not out at the side. Two guards that it settles into in turn, and the
     * block, with the broad face of the blade to the enemy.
     */
    private static final Key[][] STANCE = new Key[2][2];
    /**
     * The ready stance, outside and in the cockpit, for the cut that comes next from the right and from the left: hilt x, y, z, the
     * direction of the blade, and its turn about its length. The blade points on ahead and up at the enemy, edge down, the way a sword is
     * held in front of the body; the guard that leads into a cut from the right sits on the right and the other on the left.
     */
    static float[][][] STANCEP = {
            {{-0.44F, 5.30F, 1.19F, 0.23F, 0.63F, 0.78F, 0F}, {0.13F, 5.05F, 1.22F, 0.13F, 0.67F, 0.59F, 1F}},
            {{-0.45F, 5.09F, 1.79F, 0.11F, 0.76F, 0.67F, -27F}, {0.19F, 5.34F, 1.70F, 0.12F, 0.82F, 0.75F, 0F}}};

    static {
        rebuildStance();
    }

    static void rebuildStance() {
        for (int seat = 0; seat < 2; seat++) {
            for (int side = 0; side < 2; side++) {
                float[] p = STANCEP[seat][side];
                Key k = key(0, p[0], p[1], p[2], p[3], p[4], p[5], 0.0F, -0.80F, 0.60F);
                k.turn.rotateY((float) Math.toRadians(p[6]));
                STANCE[seat][side] = k;
            }
        }
    }

    /**
     * The blade turns a quarter about its length from the guard so its broad face meets the blow, the way that the wrists turn easily.
     */
    private static final Key[][] REST = new Key[2][2];
    /**
     * Where the sword is left at the end of a cut, and where the next cut from that side starts: on the side it swung to, not back in
     * the middle. [cockpit or outside][right, left]: hilt x, y, z, then the blade's yaw (0 right, 90 ahead, 180 left), its rise and its roll.
     * From the cockpit it is off the edge of the screen, the way every cut starts and ends.
     */
    static float[][][] RESTP = {
            {{-0.42F, 4.60F, 1.70F, 32F, 27F, -61F}, {-0.01F, 4.77F, 0.99F, 162F, 21F, -113F}},
            {{-1.51F, 5.90F, 1.17F, 28F, 55F, -49F}, {1.73F, 5.24F, 0.96F, 149F, 54F, -98F}}};

    static {
        rebuildRest();
    }

    static void rebuildRest() {
        for (int seat = 0; seat < 2; seat++) {
            for (int side = 0; side < 2; side++) {
                float[] p = RESTP[seat][side];
                REST[seat][side] = cut(0, p[0], p[1], p[2], p[3], p[4], p[5]);
            }
        }
    }

    private static final Key[] BLOCK = new Key[2];
    /**
     * The block, in the cockpit and outside: hilt x, y, z, blade direction, and the turn of the blade about its length from the guard. The
     * broad face of the blade meets the blow. Tuned offline (RigPreview {@code tuneblock}) so that neither wrist bends far.
     */
    static float[][] BLOCKP = {{0.83F, 5.95F, 1.45F, 0.86F, 1.19F, -0.16F, -48F}, {-0.45F, 4.80F, 1.50F, -0.30F, 1.30F, 0.06F, -47F}};

    static {
        rebuildBlock();
    }

    static void rebuildBlock() {
        for (int i = 0; i < 2; i++) {
            float[] p = BLOCKP[i];
            Key k = key(0, p[0], p[1], p[2], p[3], p[4], p[5], 0.0F, -0.21F, 0.98F);
            k.turn.rotateY((float) Math.toRadians(p[6]));
            BLOCK[i] = k;
        }
    }

    /** Which hand is on top of the grip: 0 the right, 1 the left. It is the one on the side the next cut comes from, and changes hands as the blade comes back. */
    static float swap(float t, int count) {
        float next = Math.floorMod(count, 2);
        if (t < 0) {
            return next;
        }
        float cut = Math.floorMod(count - 1, 2);
        return cut + (next - cut) * Xo16Rig.ease((t - (B_HOLD - 0.04F)) / (B_END - B_HOLD + 0.04F));
    }

    /** Four kinds of cut, round and round: right to left across and down, left to right rising, right to left flat, left to right down. */
    private static final Key[][][] HEAVY = new Key[4][2][];

    /**
     * The cuts: one table for each direction, in the cockpit and outside. Rows are time, hilt x, y, z, the blade's yaw as seen from above
     * with the torso's own twist included (0 right, 90 ahead, 180 left), its rise, and its roll about its own length. The numbers were
     * tuned offline (RigPreview {@code tunecut}) until both wrists stay comfortable and both hands stay on the hilt all the way through.
     */
    static float[][][] TABLES = new float[4][][];

    static {
        TABLES[0] = new float[][] {{0.08F, -0.39F, 5.78F, 1.20F, 36F, 49F, -35F}, {0.16F, -0.66F, 6.35F, 0.76F, -66F, 54F, 6F}, {0.20F, -0.52F, 6.00F, 1.06F, -14F, 54F, -20F}, {0.24F, -0.50F, 5.46F, 1.44F, 101F, 36F, -50F}, {0.28F, 0.36F, 5.30F, 1.62F, 143F, 32F, -79F}, {0.32F, 0.00F, 5.32F, 1.54F, 173F, 32F, -70F}, {0.42F, 0.29F, 5.31F, 1.28F, 172F, 35F, -107F}, {0.60F, 0.18F, 5.32F, 1.25F, 136F, 47F, -116F}};
        TABLES[1] = new float[][] {{0.08F, -2.22F, 5.84F, 1.17F, 23F, 73F, -69F}, {0.16F, -1.56F, 6.03F, 1.16F, 7F, 49F, -52F}, {0.20F, -1.26F, 5.30F, 1.36F, 77F, 43F, -5F}, {0.24F, 0.11F, 5.23F, 1.43F, 111F, 43F, -13F}, {0.28F, 1.40F, 5.29F, 1.38F, 132F, 39F, -26F}, {0.32F, 2.36F, 5.37F, 1.00F, 140F, 26F, -44F}, {0.42F, 2.35F, 5.30F, 1.21F, 137F, 39F, -76F}, {0.60F, 2.29F, 5.35F, 1.28F, 155F, 51F, -92F}};
        TABLES[2] = new float[][] {{0.08F, 0.39F, 5.79F, 1.12F, 131F, 87F, -93F}, {0.16F, 0.09F, 6.19F, 0.82F, 171F, 87F, -68F}, {0.20F, 0.05F, 6.07F, 1.31F, 143F, 91F, -90F}, {0.24F, 0.14F, 5.36F, 1.38F, 86F, 30F, -88F}, {0.28F, -0.21F, 5.36F, 1.49F, 40F, 14F, -93F}, {0.32F, -0.43F, 5.37F, 1.41F, 17F, 11F, -122F}, {0.42F, -0.33F, 5.30F, 1.31F, 7F, 8F, -121F}, {0.60F, -0.33F, 5.34F, 1.28F, 39F, 35F, -103F}};
        TABLES[3] = new float[][] {{0.08F, 2.05F, 5.57F, 1.18F, 160F, 80F, 223F}, {0.16F, 1.50F, 5.91F, 1.15F, 182F, 47F, 204F}, {0.20F, 0.69F, 5.34F, 1.38F, 97F, 37F, 189F}, {0.24F, -0.16F, 5.20F, 1.42F, 76F, 37F, 186F}, {0.28F, -1.52F, 5.24F, 1.31F, 57F, 31F, 196F}, {0.32F, -2.41F, 5.48F, 0.79F, 49F, 28F, 170F}, {0.42F, -2.64F, 5.31F, 0.94F, 52F, 40F, 247F}, {0.60F, -2.47F, 5.43F, 1.28F, 27F, 46F, 278F}};
        rebuild();
    }

    static void rebuild() {
        for (int kind = 0; kind < 4; kind++) {
            for (int seat = 0; seat < 2; seat++) {
                HEAVY[kind][seat] = build(kind, seat == 1);
            }
        }
        fixSigns();
    }

    private static float[][] shifted(float[][] table, float x, float y, float z) {
        float[][] out = new float[table.length][];
        for (int i = 0; i < table.length; i++) {
            out[i] = table[i].clone();
            out[i][1] += x;
            out[i][2] += y;
            out[i][3] += z;
        }
        return out;
    }

    private static float[][] mirrored(float[][] table) {
        float[][] out = new float[table.length][];
        for (int i = 0; i < table.length; i++) {
            out[i] = table[i].clone();
            out[i][1] = -out[i][1];
            out[i][4] = 180 - out[i][4];
            // a mirror turns the edge round as well: the same cut from the other side has its edge half a turn about the blade from the mirrored roll
            out[i][6] = 180 - out[i][6];
        }
        return out;
    }

    private static Key[] build(int kind, boolean seated) {
        // how the cut falls or climbs on the way: height gained or lost, and the lean of the blade
        float[] rise = {0.25F, -0.25F, 0, 0.2F};
        float[] lean = {10, -10, 0, 8};
        float[][] table = TABLES[(kind % 2) * 2 + (seated ? 1 : 0)];
        Key[] keys = new Key[table.length + 2];
        keys[0] = at(REST[seated ? 1 : 0][kind % 2], 0);
        for (int i = 0; i < table.length; i++) {
            float[] r = table[i];
            float u = (r[0] - table[0][0]) / (table[table.length - 1][0] - table[0][0]);
            float shift = rise[kind] * (1 - 2 * Math.min(1, u * 1.25F)), tilt = lean[kind] * (1 - 2 * Math.min(1, u * 1.25F));
            // the torso carries part of the swing
            // (in the cockpit the torso does not turn, so there it carries nothing: the table's yaw is the blade's)
            keys[i + 1] = cut(r[0], r[1], r[2] + shift, r[3], r[4] - (seated ? 0 : heavyTwist(r[0], kind + 1)), r[5] + tilt, r[6]);
        }
        keys[keys.length - 1] = at(REST[seated ? 1 : 0][(kind + 1) % 2], B_END);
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

    private static void fixSigns() {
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
        return at(t, seated, blade, guard, count, age, -1, 0);
    }

    /** A blow on the blade: it is knocked back and round, and rings out through the arms. */
    private static Key kicked(Key b, float parry, int side) {
        if (parry < 0 || parry > 0.9F) {
            return b;
        }
        float f = (float) (Math.exp(-6.5F * parry) * Math.cos(15 * parry));
        Quaternionf knock = new Quaternionf().rotationZ(side * 0.42F * f).rotateX(-0.20F * f);
        Vector3f hilt = new Vector3f(b.hilt).add(side * 0.10F * f, 0.05F * f, -0.28F * f);
        return new Key(0, hilt, knock.mul(b.turn, new Quaternionf()));
    }

    static Matrix4f at(float t, boolean seated, float blade, float guard, int count, float age, float parry, int side) {
        return at(t, seated, blade, guard, count, age, parry, side, 0, 0);
    }

    private static Key mix(Key a, Key b, float f) {
        Quaternionf q = new Quaternionf(a.turn).slerp(b.turn, f);
        return new Key(0, new Vector3f(a.hilt).lerp(b.hilt, f), q);
    }

    /** The keys of a cut that starts from wherever the sword was: the side it rested on, the guard in the middle, or something between. */
    private static Key[] startingFrom(Key[] keys, Key middle, float startRest) {
        if (startRest >= 0.999F) {
            return keys;
        }
        Key[] out = keys.clone();
        Key first = mix(middle, keys[0], Xo16Rig.ease(startRest));
        if (first.turn.dot(keys[1].turn) < 0) {
            first.turn.mul(-1);
        }
        out[0] = first;
        return out;
    }

    /**
     * {@code startRest}: how far the sword was still resting on the side of its last cut when this one began; {@code sideRest}: the same while
     * it is idle, 1 right after a cut, going back to 0 as the sword drifts to the middle after a pause or a block.
     */
    static Matrix4f at(float t, boolean seated, float blade, float guard, int count, float age, float parry, int side, float startRest, float sideRest) {
        if (blade <= 0.01F) {
            return at(t, seated);
        }
        // idle, cut and block are one motion: the pose is always the stance, the cut or the block, mixed by how far each is
        Key centre = STANCE[seated ? 1 : 0][Math.floorMod(count, 2)];
        // after a cut the sword is on the side that cut ended: the left after one from the right, and so on
        Key a = count > 0 && sideRest > 0.001F ? mix(centre, REST[seated ? 1 : 0][1 - Math.floorMod(count - 1, 2)], Xo16Rig.ease(sideRest)) : centre;
        Key b = kicked(BLOCK[seated ? 1 : 0], parry, side);
        float g = Xo16Rig.ease(guard);
        Vector3f breath = new Vector3f(0.025F * (float) Math.sin(age * 0.07F), 0.03F * (float) Math.sin(age * 0.05F + 1), 0.02F * (float) Math.sin(age * 0.06F + 2));
        Matrix4f base;
        if (t >= 0) {
            // the breathing fades out into the cut and back in at the end of it, so nothing steps
            float time = Math.min(t, B_END);
            float calm = Math.max(0, 1 - time / 0.10F) + Math.max(0, (time - (B_END - 0.22F)) / 0.22F);
            Matrix4f cut = along(startingFrom(heavy(count, seated), STANCE[seated ? 1 : 0][Math.floorMod(count - 1, 2)], startRest), time, GRIP);
            Matrix4f block = place(new Key(0, new Vector3f(b.hilt), new Quaternionf(b.turn)));
            base = g > 0.001F ? blend(cut, block, g) : cut;
            base.translateLocal(breath.mul(Math.min(1, calm)));
        } else {
            Key held = new Key(0, new Vector3f(a.hilt).lerp(b.hilt, g).add(breath.mul(1 - g)), new Quaternionf(a.turn).slerp(b.turn, g));
            base = place(held);
        }
        // The cutting edge of the model, as it is drawn, is its straight thin side on the +Z of the sword (the serrated back is -Z): all the keys
        // above give the direction the edge must face as +Z.
        return blend(new Matrix4f(STOW), base, Xo16Rig.ease(blade));
    }

    private static Matrix4f place(Key k) {
        return new Matrix4f().translationRotate(k.hilt, k.turn).translate(-GRIP.x, -GRIP.y, -GRIP.z);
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
        return along(keys, t, HILT);
    }

    private static Matrix4f along(Key[] keys, float t, Vector3f pivot) {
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
        return new Matrix4f().translationRotate(hilt, turn).translate(-pivot.x, -pivot.y, -pivot.z);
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
        return (Math.floorMod(count - 1, 2) == 0 ? 1 : -1) * (-TWIST_WIND * wind + TWIST_THROUGH * through);
    }

    static float heavyBow(float t) {
        return t < 0 ? 0 : 12 * Xo16Rig.ease((t - B_SWING) / 0.10F) * (1 - Xo16Rig.ease((t - B_HOLD) / (B_END - B_HOLD)));
    }
}
