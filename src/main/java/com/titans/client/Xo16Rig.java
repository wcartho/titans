package com.titans.client;

import com.titans.engine.anim.Pose;
import com.titans.engine.gltf.GltfModel;
import org.joml.Matrix4f;
import org.joml.Quaternionf;
import org.joml.Vector3f;

/**
 * The moving parts of the XO-16 and the choreography of its reload. No Minecraft classes, so RigPreview can run it.
 * Gun space: +Z along the barrel, +Y up, +X to the left.
 */
final class Xo16Rig implements TitanRig.ReloadHand {
    // The reload, in seconds. The server's sounds (TitanEntity.reloadSounds) follow the same beats.
    static final float UNLATCH = 0.30F;
    static final float RIP = 0.42F;
    static final float TOSS = 0.60F;
    static final float FETCHED = 0.84F;
    static final float ALIGNED = 1.30F;
    static final float SHOVE = 1.40F;
    static final float SEATED = 1.50F;
    static final float SLAP = 1.65F;
    static final float AT_HANDLE = 2.08F;
    static final float RACKED = 2.33F;
    static final float RELEASE = 2.45F;
    static final float DONE = 2.95F;
    /** Moments that jolt the gun and the pilot's seat, and how hard. */
    static final float[][] BEATS = {{UNLATCH, 0.45F}, {TOSS, 0.7F}, {SEATED, 1.25F}, {SLAP, 0.8F}, {RACKED, 0.5F}, {RELEASE, 1.35F}};

    private static final float RAD = (float) Math.PI / 180;
    static final Vector3f DRUM = new Vector3f(0.35F, -0.30F, 1.50F);
    private static final float BOLT_TRAVEL = 0.30F;

    final GltfModel model;
    private final Pose rest;
    private final Pose pose;
    private final Matrix4f[] globals;
    private static final int BELT = 6;
    /** The belt climbs out of the drum, goes over the sprocket and into the receiver: one place per round, 0 is inside. */
    private final Matrix4f[] beltPath = new Matrix4f[BELT + 1];
    private final Vector3f sprocketAxis;
    private final float notch;
    private final int[] belt = new int[BELT];
    /** From a round's own middle to its joint: the joints were not all modelled facing the same way. */
    private final Matrix4f[] beltJoint = new Matrix4f[BELT];
    private final int bolt, feedArm, sprocket, roller, lever, frontLever;
    private final int[] riders;
    Matrix4f[] joints;
    /** 0 for the pilot's own view, 1 for onlookers. */
    float external;
    private float reloadSeconds = -1;

    Xo16Rig(GltfModel model) {
        this.model = model;
        this.bolt = node("def_c_bolt");
        this.lever = node("def_c_handle_5");
        this.frontLever = node("def_c_handle_4");
        this.feedArm = node("def_c_wheel_inner");
        this.roller = node("def_c_wheel_outer");
        this.sprocket = node("def_c_base"); // tools/convert_xo16.py put the two discs on this joint
        this.rest = Pose.bind(model);
        this.pose = Pose.bind(model);
        this.globals = this.pose.globals(model, null);
        // the magazine, the belt that hangs in it and its grips move as one
        this.riders = new int[] {node("def_c_magazine"), node("def_c_magazine_grip_far"), node("def_c_magazine_grip_near_1"),
                node("def_c_magazine_grip_near_2"), node("def_c_belt_1"), node("def_c_belt_2"), node("def_c_belt_3"),
                node("def_c_belt_4"), node("def_c_belt_5"), node("def_c_belt_6")};
        this.sprocketAxis = this.globals[this.feedArm].getTranslation(new Vector3f());
        for (int k = 0; k < BELT; k++) {
            this.belt[k] = node("def_c_belt_" + (k + 1));
            int[] joints = model.skins.getFirst().joints;
            int j = 0;
            while (joints[j] != this.belt[k]) {
                j++;
            }
            Matrix4f modelled = model.skins.getFirst().inverseBind[j].invert(new Matrix4f());
            Vector3f middle = modelled.getTranslation(new Vector3f());
            this.beltJoint[k] = modelled.translateLocal(-middle.x, -middle.y, -middle.z);
            this.beltPath[k + 1] = new Matrix4f(this.globals[this.belt[k]]).mul(this.beltJoint[k].invert(new Matrix4f()));
        }
        this.notch = angle(this.beltPath[1]) - angle(this.beltPath[2]);
        this.beltPath[0] = this.aboutSprocket(this.notch).mul(this.beltPath[1]);
    }

    private float angle(Matrix4f round) {
        return (float) Math.atan2(round.m31() - this.sprocketAxis.y, round.m30() - this.sprocketAxis.x);
    }

    private Matrix4f aboutSprocket(float angle) {
        Vector3f o = this.sprocketAxis;
        return new Matrix4f().translate(o).rotateZ(angle).translate(-o.x, -o.y, -o.z);
    }

    /** Where a round sits at a fractional place along the belt. */
    private Matrix4f onBelt(float place) {
        int i = Math.clamp((int) place, 0, BELT - 1);
        float u = Math.clamp(place - i, 0.0F, 1.0F);
        if (i < 2) {
            return this.aboutSprocket(-this.notch * u).mul(this.beltPath[i]).lerp(this.beltPath[i + 1], u); // round the sprocket
        }
        Matrix4f a = this.beltPath[i], b = this.beltPath[i + 1];
        Quaternionf turn = a.getNormalizedRotation(new Quaternionf()).slerp(b.getNormalizedRotation(new Quaternionf()), u);
        return new Matrix4f().translationRotate(a.getTranslation(new Vector3f()).lerp(b.getTranslation(new Vector3f()), u), turn);
    }

    private int node(String name) {
        Integer i = this.model.nodeByName.get(name);
        if (i == null) {
            throw new IllegalArgumentException("XO-16 model is missing joint " + name);
        }
        return i;
    }

    Vector3f at(String name) {
        return this.globals[node(name)].getTranslation(new Vector3f());
    }

    /**
     * Poses the mechanisms. {@code reloadSeconds} < 0 means not reloading. {@code boltShot} is 1 as a round leaves.
     * {@code fed} counts the rounds the belt has moved, {@code lag} is how much of the last one it still has to go (1 to 0),
     * and {@code rounds} how many are left on it.
     */
    void animate(float fed, float lag, int rounds, float boltShot, boolean boltLocked, float reloadSeconds) {
        this.reloadSeconds = reloadSeconds;
        this.pose.copyFrom(this.rest);
        this.pose.globals(this.model, this.globals);
        boolean reloading = reloadSeconds >= 0;
        float pull = reloading ? chargePull(reloadSeconds) : 0;
        if (reloading && boltLocked && reloadSeconds < RACKED) {
            pull = Math.max(pull, 0.13F); // an empty gun keeps its bolt back until it is racked
        }
        if (reloading && reloadSeconds >= TOSS) {
            // the new belt waits at the mouth of the receiver until the handle draws its first round in
            rounds = BELT;
            lag = 1 - ease(span(reloadSeconds, AT_HANDLE + 0.05F, RACKED));
            fed -= lag;
        }
        this.turn(this.feedArm, new Vector3f(0, 0, 1), 0.14F * (float) Math.sin(Math.PI * Math.clamp(lag, 0.0F, 1.0F)));
        this.turn(this.roller, new Vector3f(0, 0, 1), -fed * this.notch);
        if (reloading) {
            // the yellow levers on the left flank are linked to the bolt
            this.slide(this.lever, new Vector3f(0, 0, -chargePull(reloadSeconds)));
            this.slide(this.frontLever, new Vector3f(0, 0, -chargePull(reloadSeconds)));
        }
        if (pull > 0) {
            this.slide(this.bolt, new Vector3f(0, 0, -pull));
        } else if (boltLocked) {
            this.slide(this.bolt, new Vector3f(0, 0, -0.13F));
        } else if (boltShot > 0) {
            float slide = 0.13F * (float) Math.sin(Math.min(1, boltShot) * Math.PI * 0.5) * Math.min(1, boltShot * 1.4F);
            this.slide(this.bolt, new Vector3f(0, 0, -slide));
        }
        this.pose.globals(this.model, this.globals);
        this.globals[this.sprocket].mulLocal(this.aboutSprocket(fed * this.notch));
        for (int k = 0; k < BELT; k++) {
            this.globals[this.belt[k]].set(this.onBelt(k + lag)).mul(this.beltJoint[k]);
            if (k > rounds || k == 0 && boltLocked && lag < 0.1F) {
                this.globals[this.belt[k]].scale(0);
            }
        }
        if (reloading) {
            Matrix4f moved = magazine(reloadSeconds);
            for (int node : this.riders) {
                if (moved == null) {
                    this.globals[node].scale(0);
                } else {
                    this.globals[node].mulLocal(moved);
                }
            }
        }
        this.joints = Pose.skinMatrices(this.model, 0, this.globals, null);
    }

    /** The drum goes where the hand really is, however far the arm could reach. {@code miss} is in gun space. */
    @Override
    public void carry(Vector3f miss) {
        float t = this.reloadSeconds;
        if (t < RIP || t > SEATED || t >= TOSS && t < FETCHED) {
            return;
        }
        Vector3f away = magazine(t).transformPosition(new Vector3f(DRUM)).sub(DRUM);
        Vector3f offset = new Vector3f(miss).mul(ease(away.length() / 0.35F));
        for (int node : this.riders) {
            this.globals[node].translateLocal(offset);
        }
        this.joints = Pose.skinMatrices(this.model, 0, this.globals, null);
    }

    /** Where the drum is, relative to its seat, as the hand lets go of it. */
    Matrix4f tossed() {
        return magazine(TOSS - 0.001F);
    }

    /** True for the joints that leave the gun with the drum. */
    boolean[] drumJoints() {
        int[] list = this.model.skins.getFirst().joints;
        boolean[] out = new boolean[list.length];
        for (int j = 0; j < out.length; j++) {
            for (int rider : this.riders) {
                out[j] |= list[j] == rider;
            }
        }
        return out;
    }

    /** Skinning of the gun at rest, for the drum on its own. */
    Matrix4f[] restJoints(boolean empty) {
        Matrix4f[] at = this.rest.globals(this.model, null);
        for (int k = 0; empty && k < BELT; k++) {
            at[this.belt[k]].scale(0);
        }
        return Pose.skinMatrices(this.model, 0, at, null);
    }

    // ================================================================================================== choreography

    static float ease(float x) {
        x = Math.clamp(x, 0.0F, 1.0F);
        return x * x * (3 - 2 * x);
    }

    private static float span(float t, float from, float to) {
        return Math.clamp((t - from) / (to - from), 0.0F, 1.0F);
    }

    /** How far the charging lever is pulled back (metres): a heavy pull, then the spring slams it home. */
    static float chargePull(float t) {
        if (t < AT_HANDLE) {
            return 0;
        }
        if (t < RELEASE) {
            float x = span(t, AT_HANDLE, RACKED);
            return BOLT_TRAVEL * (float) Math.pow(x, 1.6) * (1.6F - 0.6F * x);
        }
        float x = span(t, RELEASE, RELEASE + 0.06F);
        return BOLT_TRAVEL * (1 - x * x);
    }

    /** Motion of the magazine away from its seat; null while there is none in sight. */
    private Matrix4f magazine(float t) {
        if (t < TOSS) {
            // the latch lets go and it sags, then it is ripped out down and to the left
            float sag = ease(span(t, UNLATCH, UNLATCH + 0.08F));
            float rip = span(t, RIP, TOSS);
            rip = rip * rip * (2.2F - 1.2F * rip);
            return drumAt(0.02F * sag + 0.62F * rip, -0.07F * sag - 0.92F * rip, -0.10F * rip, -9 * sag + 12 * rip, 0, 4 * sag - 34 * rip);
        }
        if (t < FETCHED) {
            return null; // the old one is a thing of its own now: see TitanGunFx.Drum
        }
        if (t < SHOVE) {
            // the fresh one swings up from below, slows, and feels for the well
            float x = ease(span(t, FETCHED, ALIGNED));
            float hunt = (float) Math.sin((t - ALIGNED) * 42) * 0.018F * span(t, ALIGNED - 0.08F, ALIGNED) * (1 - span(t, SHOVE - 0.03F, SHOVE));
            float arc = (float) Math.sin(x * Math.PI) * 0.22F;
            // the pilot sees it rise from below; from outside it comes off the Titan's hip
            return drumAt(mix(mix(1.25F, 0.95F, this.external), 0.10F, x) + arc + hunt, mix(mix(-2.35F, -1.25F, this.external), -0.46F, x) + hunt * 0.5F,
                    mix(mix(-0.55F, -1.15F, this.external), -0.03F, x),
                    mix(26, -8, x), mix(-20, 0, x), mix(-38, 7, x));
        }
        // shoved home, then a hard slap settles it
        float x = span(t, SHOVE, SEATED);
        x = x * x;
        float settle = 0.035F * (float) Math.exp(-14 * Math.max(0, t - SEATED)) * (t > SEATED ? 1 : 0);
        float loose = t < SLAP ? 0.03F * span(t, SEATED, SEATED + 0.05F) : 0;
        return drumAt(0.10F * (1 - x), -0.46F * (1 - x) - settle - loose, -0.03F * (1 - x), -8 * (1 - x), 0, 7 * (1 - x));
    }

    private static float mix(float a, float b, float t) {
        return a + (b - a) * t;
    }

    private static Matrix4f drumAt(float x, float y, float z, float pitch, float yaw, float roll) {
        return new Matrix4f().translate(x, y, z).translate(DRUM)
                .rotate(new Quaternionf().rotationYXZ(yaw * RAD, pitch * RAD, roll * RAD)).translate(-DRUM.x, -DRUM.y, -DRUM.z);
    }

    /** What the reload does to the whole gun, on top of raising it: x, y, z metres, then pitch, yaw, roll degrees. */
    static float[] heave(float t) {
        float[] out = new float[6];
        if (t < 0) {
            return out;
        }
        float rip = ease(span(t, RIP, TOSS)) * (1 - ease(span(t, TOSS, TOSS + 0.16F)));
        float light = ease(span(t, TOSS, TOSS + 0.25F)) * (1 - ease(span(t, ALIGNED, SEATED)));
        float brace = ease(span(t, ALIGNED - 0.05F, SHOVE)) * (1 - span(t, SHOVE, SEATED));
        float seat = pulse(t - SEATED, 0.09F);
        float slap = pulse(t - SLAP, 0.06F);
        float pull = chargePull(t) / BOLT_TRAVEL;
        float slam = pulse(t - RELEASE, 0.07F);
        // swings its left flank and the lever into view for the pull
        float show = ease(span(t, SLAP + 0.06F, AT_HANDLE)) * (1 - ease(span(t, RELEASE + 0.1F, DONE)));
        out[0] = 0.05F * rip - 0.02F * show;
        out[1] = -0.10F * rip + 0.05F * light - 0.05F * brace + 0.13F * seat + 0.06F * slap - 0.02F * pull + 0.20F * show;
        out[2] = -0.12F * pull + 0.13F * slam + 0.65F * show;
        out[3] = 3.5F * rip - 2.5F * light + 2 * brace - 5 * seat - 2.5F * slap - 3 * pull + 4 * slam;
        out[4] = 2.5F * rip + 2 * pull - 1.5F * slam - 14 * show;
        out[5] = 7 * rip + 3 * light - 4 * seat - 6 * show;
        return out;
    }

    private static float pulse(float t, float width) {
        if (t <= 0) {
            return 0;
        }
        float x = t / width;
        return x * (float) Math.exp(1 - x);
    }

    // ---- the left hand. Fingers and back-of-hand directions in gun space.
    // The holds below were settled on the gun's real surface by RigPreview "fit": palms rest, every knuckle stops at contact.
    /** Palm up under the block ahead of the drum. */
    static final Grip SUPPORT = new Grip(new Vector3f(0.443F, -0.216F, 2.611F), new Quaternionf(0.0308F, -0.0692F, 0.9971F, 0.0014F),
            new float[] {40, 0, 50, 22, 88, 0, 32, 78, 0, 0, 6, 0}, new Vector3f(-0.22F, 0.92F, 0.34F));
    /** Palm under the drum, fingers wrapped up its far side. */
    static final Grip ON_DRUM = new Grip(new Vector3f(0.840F, -0.862F, 1.301F), new Quaternionf(0.0205F, -0.0088F, 0.9996F, 0.0161F),
            new float[] {2, 78, 0, 36, 18, 44, 40, 16, 42, 2, 0, 0}, Grip.FROM_BELOW);
    /** Hand over the receiver from the left, like racking a slide, the rear yellow lever under the palm. */
    static final Grip ON_LEVER = new Grip(new Vector3f(0.364F, -0.070F, -0.994F), new Quaternionf(0.6734F, 0.7358F, 0.0658F, -0.0275F),
            new float[] {60, 46, 50, 48, 66, 24, 42, 66, 24, 40, 50, 46}, new Vector3f(-0.30F, 0.86F, 0.42F));
    /** The same over the forward lever, which onlookers see. */
    static final Grip FRONT_LEVER = new Grip(new Vector3f(0.347F, 0.089F, 0.594F), new Quaternionf(0.7104F, 0.6998F, 0.0132F, 0.0738F),
            new float[] {80, 12, 38, 30, 76, 38, 26, 76, 40, 0, 50, 46}, Grip.FROM_BELOW);
    /** Cradling the drum from behind and below: as far forward as the Titan's own arm reaches. */
    static final Grip CRADLE = new Grip(new Vector3f(0.790F, -0.848F, 1.111F), new Quaternionf(0.1178F, -0.0108F, 0.9930F, 0.0013F),
            new float[] {4, 76, 0, 44, 12, 46, 58, 0, 46, 0, 16, 0}, Grip.FROM_BELOW);
    /** Open palm against the base of the drum. */
    private static final Grip SLAPPING = new Grip(new Vector3f(0.86F, -0.90F, 1.30F), new Quaternionf(0.0205F, -0.0088F, 0.9996F, 0.0161F),
            new float[] {2, 5, 4, 2, 5, 4, 3, 6, 4, 0, 0, 0}, Grip.FROM_BELOW);

    /** A hand hanging at ease, half open. */
    static final float[] RELAXED = {14, 18, 12, 18, 22, 14, 22, 26, 16, 6, 8, 6};

    static float[] blend(float[] a, float[] b, float t) {
        float[] out = new float[12];
        for (int i = 0; i < 12; i++) {
            out[i] = a[i] + (b[i] - a[i]) * t;
        }
        return out;
    }

    static final class Grip {
        /** Which way the forearm points as seen from the seat: up from below, unless the grip asks otherwise. */
        private static final Vector3f FROM_BELOW = new Vector3f(-0.42F, 0.80F, 0.42F);
        final Vector3f wrist;
        final Quaternionf hand;
        /** Knuckles when the hold is taken, degrees: index, middle, ring, thumb. */
        final float[] curls;
        final Vector3f forearm;

        Grip(Vector3f wrist, Quaternionf hand, float[] curls, Vector3f forearm) {
            this.wrist = wrist;
            this.hand = hand;
            this.curls = curls;
            this.forearm = forearm;
        }

        Grip moved(Matrix4f m) {
            return new Grip(m.transformPosition(new Vector3f(this.wrist)), m.getNormalizedRotation(new Quaternionf()).mul(this.hand), this.curls, this.forearm);
        }

        Grip shifted(float x, float y, float z) {
            return new Grip(new Vector3f(this.wrist).add(x, y, z), this.hand, this.curls, this.forearm);
        }

        Grip to(Grip o, float t) {
            return new Grip(new Vector3f(this.wrist).lerp(o.wrist, t), new Quaternionf(this.hand).slerp(o.hand, t), blend(this.curls, o.curls, t),
                    new Vector3f(this.forearm).lerp(o.forearm, t));
        }

        /** The same hold with the hand opened: 0 at ease, 1 closed on the gun. */
        Grip closed(float close) {
            return new Grip(this.wrist, this.hand, blend(OPEN, this.curls, close), this.forearm);
        }
    }

    /** Fingers spread to let go or to take hold. */
    private static final float[] OPEN = {4, 8, 6, 5, 8, 6, 6, 8, 6, 0, 2, 2};

    @Override
    public Grip leftHand(float t) {
        // the pilot racks the rear lever, in plain view; seen from outside it is the forward one, clear of the hull
        Grip lever = ON_LEVER.to(FRONT_LEVER, this.external);
        Grip rest = SUPPORT.to(CRADLE, this.external);
        if (t < UNLATCH) {
            float x = ease(t / (UNLATCH - 0.03F));
            return rest.to(ON_DRUM, x).shifted(0.25F * hump(x), -0.12F * hump(x), 0).closed(ease(span(t, 0.17F, UNLATCH)));
        }
        if (t < TOSS) {
            return ON_DRUM.moved(magazine(t));
        }
        Grip fetch = ON_DRUM.moved(magazine(FETCHED));
        if (t < FETCHED) {
            Grip thrown = ON_DRUM.moved(tossed());
            float x = span(t, TOSS, FETCHED);
            return thrown.to(fetch, ease(x)).shifted(0.35F * hump(x), -0.35F * hump(x), 0).closed(ease(span(x, 0.55F, 1)));
        }
        if (t < SEATED + 0.03F) {
            return ON_DRUM.moved(magazine(t));
        }
        if (t < SLAP + 0.05F) {
            // draws back and drives the heel of the hand into the base of the drum
            float back = span(t, SEATED + 0.03F, SLAP - 0.06F);
            float hit = span(t, SLAP - 0.06F, SLAP);
            float away = ease(back) * (1 - hit * hit);
            return ON_DRUM.to(SLAPPING, ease(back)).shifted(0.10F * away, -0.34F * away, 0);
        }
        if (t < AT_HANDLE) {
            float x = ease(span(t, SLAP + 0.05F, AT_HANDLE));
            return SLAPPING.to(lever, x).shifted(0.42F * hump(x), 0.10F * hump(x), -0.1F * hump(x))
                    .closed(ease(span(t, AT_HANDLE - 0.13F, AT_HANDLE)));
        }
        if (t < RELEASE) {
            return lever.shifted(0, 0, -chargePull(t));
        }
        // lets the lever fly and carries on back to the handguard
        Grip loose = lever.shifted(0, 0, -BOLT_TRAVEL).closed(0);
        float x = ease(span(t, RELEASE + 0.04F, DONE));
        return loose.to(rest, x).shifted(0.40F * hump(x) + 0.10F * ease(span(t, RELEASE, RELEASE + 0.1F)) * (1 - x), -0.10F * hump(x), 0)
                .closed(ease(span(t, DONE - 0.2F, DONE)));
    }

    private static float hump(float x) {
        return (float) Math.sin(Math.PI * Math.clamp(x, 0.0F, 1.0F));
    }

    /** Rotates a joint about its own origin, with the axis given in gun space. */
    private void turn(int node, Vector3f axis, float angle) {
        int parent = this.model.nodes.get(node).parent;
        Quaternionf parentRot = parent >= 0 ? this.globals[parent].getNormalizedRotation(new Quaternionf()) : new Quaternionf();
        Quaternionf delta = new Quaternionf().rotationAxis(angle, axis);
        this.pose.rotation[node].premul(new Quaternionf(parentRot).conjugate().mul(delta).mul(parentRot));
    }

    private void slide(int node, Vector3f gunSpaceOffset) {
        int parent = this.model.nodes.get(node).parent;
        Quaternionf parentRot = parent >= 0 ? this.globals[parent].getNormalizedRotation(new Quaternionf()) : new Quaternionf();
        this.pose.translation[node].add(new Quaternionf(parentRot).conjugate().transform(gunSpaceOffset, new Vector3f()));
    }
}
