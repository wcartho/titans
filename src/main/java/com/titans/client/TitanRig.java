package com.titans.client;

import com.titans.engine.anim.Pose;
import com.titans.engine.gltf.GltfModel;
import com.titans.weapon.Xo16;
import org.joml.Matrix4f;
import org.joml.Quaternionf;
import org.joml.Vector3f;

/**
 * Poses the Titan's skeleton. No Minecraft classes: the offline previewer (src/test, RigPreview) runs this same code.
 *
 * <p>Model space: +Y up, +Z forward, +X to the Titan's left, metres. Legs are solved, not keyed. Each leg has three
 * segments like the authored BT rig: the thigh goes forward to the knee, the shin goes back to the hock, and the
 * metatarsal comes forward again to the ankle, which stands under the hip. A planted foot moves back exactly as fast as
 * the Titan moves forward, so it does not slide. Knees bend in the plane of the foot, never toward each other.
 */
final class TitanRig {
    private static final float PI = (float) Math.PI;
    private static final float TAU = 2 * PI;
    private static final float RAD = PI / 180;

    /** Everything a pose depends on. */
    static final class Input {
        /** Radians. The left foot lands on even multiples of PI, the right on odd ones. */
        float gait;
        float gaitAmount;
        /** Blocks covered per footstep right now. */
        float stride = 3.3F;
        /** 0 walking pace .. 1 sprinting. */
        float run;
        /** Travel direction in the frame of the legs, unit length when moving. */
        float moveX, moveZ;
        /** The pelvis turns toward the travel direction, degrees. */
        float hipYaw;
        float torsoTwist, aimPitch;
        float dash, dashX, dashZ;
        float air;
        /** Knees giving under a landing, metres. */
        float crouch;
        float age;
        float hatchOpen;
        boolean occupied;
        /** 1 when seen from outside, 0 from the cockpit (where the torso must stay where the cabin camera expects it). */
        float external = 1;
        // gun
        boolean hasGun;
        float ready, sprint, reloadBlend, reloadSeconds = -1, targetDistance = 45;
        float kick, climb, drift, lagYaw, lagPitch, rock, bob, land, flash;
        /** 0..1 how far the trigger is pressed. */
        float trigger;
        /** Seconds into the sword stroke, -1 when the sword is on its clamp. */
        float swordSeconds = -1;
        /** 0..1: sword mode, the blade out in the hand; 0..1: raised across the front to block. */
        float blade, guard;
        /** Cuts made so far in sword mode: which cut this is and which guard the blade is in. */
        int bladeKind;
        /** Seconds since the raised blade took a blow (-1 for none), and which side it came from, +1 left, -1 right. */
        float parry = -1;
        int parrySide;
        /** How far the sword is still resting on the side of its last cut: now, and when the present cut began. */
        float sideRest, startRest;
        /** 0..1: the missile pod raised over the shoulder, and its tubes open. */
        float podRaised, podOpen;
        /** 0..1: down on one knee; 0..1: power gone, folding to the ground. */
        float kneel, collapse;
        /** Knocked by a hit, degrees. */
        float flinchPitch, flinchRoll;
        /** 0..1: the left palm held out with the vortex in it. */
        float vortex;
        /** Attention on someone nearby, degrees from straight ahead. */
        float lookYaw, lookPitch;
        /** What the Titan is up to on its own ({@link IdleActs}), and for how long. */
        int act;
        float actSeconds;
    }

    /** Where the reload wants the left hand, in gun space. */
    interface ReloadHand {
        Xo16Rig.Grip leftHand(float seconds);

        /** How far short of its target the hand stayed, in gun space. */
        void carry(Vector3f miss);
    }

    private final class Leg {
        final float side;
        final int thigh, knee, hock, ankle, ball;
        final float thighLength, shinLength, metaLength;
        final Quaternionf thighRest, kneeRest, hockRest, ankleRest, ballRest;
        final Vector3f thighDir, shinDir, metaDir;
        /** Ankle and heel relative to the ball of the foot, standing flat. */
        final Vector3f ankleFromBall, heelFromBall;
        final float ballHeight;

        Leg(String s, float side) {
            this.side = side;
            this.thigh = node("def_" + s + "_thigh");
            this.knee = node("def_" + s + "_thighLow");
            this.hock = node("def_" + s + "_knee");
            this.ankle = node("def_" + s + "_ankle");
            this.ball = node("def_" + s + "_ball");
            Vector3f t = at(this.thigh), k = at(this.knee), h = at(this.hock), a = at(this.ankle), b = at(this.ball);
            this.thighLength = t.distance(k);
            this.shinLength = k.distance(h);
            this.metaLength = h.distance(a);
            this.thighDir = new Vector3f(k).sub(t).normalize();
            this.shinDir = new Vector3f(h).sub(k).normalize();
            this.metaDir = new Vector3f(a).sub(h).normalize();
            this.thighRest = rotationOf(this.thigh);
            this.kneeRest = rotationOf(this.knee);
            this.hockRest = rotationOf(this.hock);
            this.ankleRest = rotationOf(this.ankle);
            this.ballRest = rotationOf(this.ball);
            this.ankleFromBall = new Vector3f(a).sub(b);
            this.heelFromBall = at(node("def_" + s + "_heel")).sub(b);
            this.heelFromBall.y = 0;
            this.ballHeight = b.y;
        }
    }

    /** An arm as seen from the seat: solved exactly from the hand back, so it cannot flip or wander between frames. */
    final class Arm {
        final int shoulder, elbow, wrist;
        final float upperLength, foreLength;
        final Quaternionf shoulderRest, elbowRest;
        final Vector3f upperDir, foreDir, hinge, hingeInHand;

        Arm(int shoulder, int elbow, int wrist) {
            this.shoulder = shoulder;
            this.elbow = elbow;
            this.wrist = wrist;
            this.upperLength = at(elbow).distance(at(shoulder));
            this.foreLength = at(wrist).distance(at(elbow));
            this.upperDir = at(elbow).sub(at(shoulder)).normalize();
            this.foreDir = at(wrist).sub(at(elbow)).normalize();
            this.shoulderRest = rotationOf(shoulder);
            this.elbowRest = rotationOf(elbow);
            // the elbow folds the forearm forward
            this.hinge = new Vector3f(this.upperDir).cross(0, 0, 1).normalize();
            this.hingeInHand = rotationOf(wrist).conjugate().transform(new Vector3f(this.hinge));
        }

        /** Radians the last solve turned the hand about the forearm, away from its resting alignment. */
        float twist;
        float neutral;
        /** How much of the hand's turning the forearm takes up. */
        float share = 0.75F;

        void solve(Vector3f hand, Quaternionf handRotation, Vector3f forearm, Vector3f upperArm) {
            Vector3f f = new Vector3f(forearm).normalize();
            Vector3f u = new Vector3f(upperArm).normalize();
            // Turned about the forearm so that palm up and palm down lie evenly either side of rest: no hold comes near a flip.
            Vector3f axis = new Quaternionf().rotationAxis(this.neutral * RAD, f).transform(new Vector3f(u).cross(f).normalize());
            Vector3f from = new Vector3f(hand).fma(-this.foreLength, f).fma(-this.upperLength, u);
            globals[model.nodes.get(this.shoulder).parent].invert(new Matrix4f()).transformPosition(from, pose.translation[this.shoulder]);
            pose.globals(model, globals);
            this.set(this.shoulder, this.shoulderRest, this.upperDir, u, axis);
            // The forearm turns with the hand, as a real one does, and leaves the wrist only the last quarter.
            Vector3f want = handRotation.transform(new Vector3f(this.hingeInHand));
            want.fma(-want.dot(f), f);
            Vector3f have = new Vector3f(axis).fma(-axis.dot(f), f);
            this.twist = have.angleSigned(want, f);
            this.set(this.elbow, this.elbowRest, this.foreDir, f, new Quaternionf().rotationAxis(this.twist * this.share, f).transform(axis));
            setRotation(this.wrist, new Quaternionf(handRotation));
        }

        private void set(int node, Quaternionf rest, Vector3f from, Vector3f to, Vector3f axis) {
            setRotation(node, frame(to, axis).mul(frame(from, this.hinge).conjugate()).mul(rest));
        }
    }

    final Arm leftArm, rightArm;

    final GltfModel model;
    final Pose idlePose;
    final Pose pose;
    final Matrix4f[] globals;
    final Matrix4f gunMatrix = new Matrix4f();
    /** Places the sword, in the Titan's hand or on its clamp. */
    final Matrix4f swordMatrix = new Matrix4f();
    /** Centre of the vortex, ahead of the left palm, model space. */
    final Vector3f vortexAt = new Vector3f();
    final int spine;
    final Matrix4f spineRest = new Matrix4f();
    private final Matrix4f spineRestInverse = new Matrix4f();
    private final int pelvis, neck, upperHatch, lowerHatch;
    private final int leftShoulder, rightShoulder, leftElbow, rightElbow, leftWrist, rightWrist, leftClav, rightClav;
    private final Quaternionf pelvisRest;
    private final Vector3f pelvisAt;
    private final Leg left, right;
    private final boolean[] opticSubtree;
    private final int podArm, podHead, rightPod;
    private final int[] podCaps = new int[6];
    /** Rest orientation of the caps' parent (the pod), which their turns are given in. */
    private final Quaternionf[] idlePodTurn = new Quaternionf[6];
    private final Matrix4f upperHatchMotion = new Matrix4f();

    static final Vector3f UPPER_HINGE = new Vector3f(0, 7.3F, 0.85F);
    static final Vector3f LOWER_HINGE = new Vector3f(0, 5.5F, 1.0F);
    static final float UPPER_OPEN = 70;
    static final float LOWER_OPEN = 70;

    TitanRig(GltfModel model) {
        this.model = model;
        GltfModel.Animation idle = model.animationByName.get("idle");
        if (idle == null || model.skins.size() != 1) {
            throw new IllegalArgumentException("Titan model requires a single skin and the idle clip");
        }
        this.idlePose = Pose.bind(model);
        this.idlePose.sample(idle, 0, false);
        this.pose = Pose.bind(model).copyFrom(this.idlePose);
        this.globals = Pose.allocate(model.nodes.size());
        this.pose.globals(model, this.globals);
        this.pelvis = node("def_c_hip");
        this.spine = node("def_c_spineB");
        this.neck = node("def_c_neck1");
        this.upperHatch = node("def_c_hatchTop");
        this.lowerHatch = node("def_c_hatchBot");
        this.leftShoulder = node("def_l_shoulder");
        this.rightShoulder = node("def_r_shoulder");
        this.leftElbow = node("def_l_elbow");
        this.rightElbow = node("def_r_elbow");
        this.leftWrist = node("def_l_wrist");
        this.rightWrist = node("def_r_wrist");
        this.leftClav = node("def_l_clav");
        this.rightClav = node("def_r_clav");
        this.opticSubtree = Pose.subtreeMask(model, this.neck);
        this.spineRest.set(this.globals[this.spine]);
        this.spineRest.invert(this.spineRestInverse);
        this.podArm = node("def_l_missile_root");
        this.podHead = node("def_l_missile_leg4");
        this.rightPod = node("def_r_missile_box");
        for (int i = 0; i < 6; i++) {
            this.podCaps[i] = node("def_l_" + (i < 3 ? "up" : "down") + "_missile_door" + (char) ('A' + i % 3) + "1");
            this.idlePodTurn[i] = rotationOf(this.model.nodes.get(this.podCaps[i]).parent);
        }
        this.pelvisRest = rotationOf(this.pelvis);
        this.pelvisAt = at(this.pelvis);
        this.left = new Leg("l", 1);
        this.right = new Leg("r", -1);
        this.leftArm = new Arm(this.leftShoulder, this.leftElbow, this.leftWrist);
        this.leftArm.neutral = -80;
        this.rightArm = new Arm(this.rightShoulder, this.rightElbow, this.rightWrist);
    }

    private int node(String name) {
        Integer index = this.model.nodeByName.get(name);
        if (index == null) {
            throw new IllegalArgumentException("Missing Titan joint " + name);
        }
        return index;
    }

    Vector3f at(int node) {
        return this.globals[node].getTranslation(new Vector3f());
    }

    private Quaternionf rotationOf(int node) {
        return this.globals[node].getNormalizedRotation(new Quaternionf());
    }

    private static float mix(float a, float b, float t) {
        return a + (b - a) * t;
    }

    private static float ease(float x) {
        x = Math.clamp(x, 0.0F, 1.0F);
        return x * x * (3 - 2 * x);
    }

    // ================================================================================================== whole body

    private IdleActs.Pose doing = new IdleActs.Pose();

    void pose(Input in, ReloadHand reloadHand) {
        this.doing = in.external > 0 ? IdleActs.at(in.act, in.actSeconds) : new IdleActs.Pose();
        this.pose.copyFrom(this.idlePose);
        this.body(in);
        this.hatch(in);
        this.pod(in);
        this.swordMatrix.set(this.torso()).mul(SwordMove.at(in.swordSeconds, in.external < 0.01F, in.blade, in.guard, in.bladeKind, in.age, in.parry, in.parrySide, in.startRest, in.sideRest));
        if (in.hasGun) {
            this.holdGun(in, reloadHand);
        }
    }

    private void body(Input in) {
        float ext = in.external;
        float amount = in.gaitAmount;
        float idle = (1 - amount) * (1 - in.hatchOpen);
        float cycle = in.age * (TAU / 94.0F);
        float settle = (float) Math.sin(cycle) * idle * (in.occupied ? 0.42F : 0.8F);
        float sway = (float) Math.sin(cycle * 0.61F) * idle * 0.55F;
        float sin = (float) Math.sin(in.gait);
        float cos = (float) Math.cos(in.gait);
        float pace = amount * mix(0.75F, 1.0F, in.run);

        // ---- pelvis: drops into the hunch, falls onto each footstep, shifts over the planted foot
        float beat = (float) Math.cos(2 * (in.gait - 0.42F));
        float drop = mix(0.20F, mix(0.27F, 0.42F, in.run), amount) + 0.030F * settle + in.crouch + 1.42F * in.kneel + 1.75F * in.collapse;
        float bounce = -beat * mix(0.065F, 0.15F, in.run) * amount;
        float weight = (float) Math.sin(cycle * 0.5F) * idle * 0.045F;
        Vector3f hips = new Vector3f(this.pelvisAt);
        hips.x += mix(0.010F, 0.105F, ext) * sin * amount + // the displays ride on the hull: the pilot feels a sway, never sees it jump
                 (weight + this.doing.lean + 0.10F * in.kneel) * ext;
        hips.y += (bounce - drop) * ext;
        hips.z += (-0.10F + 0.05F * in.moveZ * amount - 0.10F * in.kneel - 0.35F * in.collapse) * ext;
        float forward = in.moveZ * amount;
        float sideways = in.moveX * amount;
        Quaternionf pelvisTurn = new Quaternionf().rotationYXZ(
                (in.hipYaw - 6.5F * cos * pace * in.moveZ) * RAD * ext,
                (4 + 7 * in.run * forward) * RAD * ext,
                (3.0F * sin * pace + 1.4F * weight / 0.045F) * RAD * ext);
        this.place(this.pelvis, hips, new Quaternionf(pelvisTurn).mul(this.pelvisRest));
        this.pose.globals(this.model, this.globals);

        // ---- torso: aims on its own, leans into the motion and counters the hips
        float pitch = 8 + settle + in.aimPitch * 0.18F + mix(12, 24 * in.dashZ, ext) * in.dash + 4 * in.hatchOpen - in.rock * 0.22F;
        pitch += ext * (6 + forward * mix(2.5F, 8.5F, in.run) + 1.5F * beat * pace + 9 * in.crouch - 5 * in.air);
        float yaw = in.torsoTwist + ext * (5.0F * cos * pace * in.moveZ
                + (float) Math.sin(cycle * 0.27F) * idle * (in.occupied ? 2.2F : 6.5F));
        // with the gun up the torso blades to the right, which brings the left shoulder forward to it
        boolean heavy = in.blade > 0.5F;
        yaw += (heavy ? SwordMove.heavyTwist(in.swordSeconds, in.bladeKind) : SwordMove.twist(in.swordSeconds)) * ext;
        pitch += (heavy ? SwordMove.heavyBow(in.swordSeconds) : SwordMove.bow(in.swordSeconds)) * ext;
        pitch += 5 * ease(in.guard) * ext;
        yaw -= ext * (1 - Math.max(SwordMove.aside(in.swordSeconds), ease(in.blade))) * 20 * ease(in.ready) * (1 - 0.45F * in.sprint);
        yaw += ext * (this.doing.yaw + in.lookYaw);
        pitch += ext * (this.doing.pitch + in.lookPitch * 0.35F + in.flinchPitch + 7 * in.kneel + 34 * in.collapse);
        float roll = sway + ext * (this.doing.roll + in.flinchRoll + 9 * in.collapse-1.8F * sin * pace - 4.0F * sideways - 17 * in.dash * in.dashX);
        Quaternionf torsoTurn = new Quaternionf().rotationYXZ(yaw * RAD, pitch * RAD, roll * RAD);
        this.rotateBy(this.spine, torsoTurn.mul(pelvisTurn.conjugate(new Quaternionf())));

        // ---- the optic pauses at the ends of its sweep and stays level while the hull rocks
        float scan = Math.clamp(1.45F * (float) Math.sin(cycle * 0.45F), -1.0F, 1.0F);
        this.rotateBy(this.neck, turn(scan * idle * (in.occupied ? 0.4F : 2.1F) + ext * (this.doing.eyeYaw + in.lookYaw * 0.15F), -4.5F - settle * 0.5F - ext * (1.2F * beat * pace - this.doing.eyePitch - in.lookPitch * 0.4F - 16 * in.collapse), -sway * 0.65F));

        // ---- arms at rest: shoulders settle after the torso shifts
        float lag = (float) Math.sin(cycle - 0.78F) * idle;
        float clearance = 8 * in.hatchOpen;
        this.rotateBy(this.leftShoulder, turn(0, -2 + lag * 0.85F, -5 + clearance));
        this.rotateBy(this.rightShoulder, turn(0, -2 - lag * 0.66F, 5 - clearance));
        this.rotateBy(this.leftElbow, turn(0, -12 + lag + 8 * in.hatchOpen, 0));
        this.rotateBy(this.rightElbow, turn(0, -11 - lag + 7 * in.hatchOpen, 0));
        this.pose.globals(this.model, this.globals);

        if (ext > 0) {
            this.leg(this.left, in);
            this.leg(this.right, in);
            this.pose.globals(this.model, this.globals);
        }
    }

    // ================================================================================================== legs

    /** Fraction of the cycle a foot stays planted. */
    static float duty(float run) {
        return mix(0.60F, 0.47F, run);
    }

    private void leg(Leg leg, Input in) {
        float amount = in.gaitAmount;
        float stepping = ease(amount * 2.2F);
        float moving = Math.min(1, (float) Math.hypot(in.moveX, in.moveZ));
        float p = in.gait / TAU + (leg.side > 0 ? 0 : 0.5F);
        p -= (float) Math.floor(p);
        float duty = duty(in.run);
        float reach = in.stride * duty * stepping * moving;

        float along, lift, pitch;
        float liftHeight = mix(0.62F, 1.05F, in.run);
        if (p < duty) {
            float u = p / duty;
            along = 1 - 2 * u;
            lift = 0;
            // heel strikes, the foot rolls flat, then the heel peels off behind
            pitch = -13 * (1 - ease(u / 0.22F)) + mix(30, 40, in.run) * ease((u - 0.58F) / 0.42F);
        } else {
            float s = (p - duty) / (1 - duty);
            // Leaves and lands with the speed of the ground, so there is no snap at either end.
            float m = -2 * (1 - duty) / duty * 0.85F;
            float s2 = s * s, s3 = s2 * s;
            along = -(2 * s3 - 3 * s2 + 1) + (s3 - 2 * s2 + s) * m + (-2 * s3 + 3 * s2) + (s3 - s2) * m;
            lift = liftHeight * (float) Math.pow(Math.sin(PI * Math.pow(s, 0.85)), 1.35);
            pitch = mix(mix(30, 40, in.run) + 14 * (float) Math.sin(PI * Math.min(1, s * 1.6F)), -13, ease((s - 0.25F) / 0.7F));
        }
        // walking backwards reaches with the toe and rolls to the heel; sideways steps stay flat
        float roll = in.moveZ >= 0 ? in.moveZ : 0.45F * in.moveZ;
        if (roll < 0 && p < duty) {
            pitch = -mix(18, 0, ease(p / duty / 0.25F)) * 1.2F + 10 * ease((p / duty - 0.7F) / 0.3F);
        }
        pitch *= roll * stepping * moving;
        lift *= stepping * (moving > 0.05F ? mix(0.75F, 1, Math.abs(in.moveZ)) : 0.6F);

        // Standing: feet outside the hips, left leading, toes turned out, as in the authored BT pose.
        float still = 1 - stepping;
        float width = mix(mix(1.02F, 0.86F, in.run), 1.22F, Math.max(still, 0.75F * Math.abs(in.moveX)));
        float toeOut = leg.side * mix(5, 15, still) + in.hipYaw;
        Vector3f stance = new Vector3f(leg.side * width, 0, leg.side * 0.30F * still + 0.36F);
        stance.rotateY(in.hipYaw * RAD);
        stance.add(in.moveX * along * reach, 0, in.moveZ * along * reach);
        // on one knee: the left foot forward and flat, the right behind on its toes
        float down = Math.max(in.kneel, 0.85F * in.collapse);
        stance.z += down * (leg.side > 0 ? 0.62F : -1.05F);
        stance.x += down * leg.side * 0.12F;
        pitch += leg.side < 0 ? 38 * down : 0;

        // airborne: legs hang, knees soft, toes down
        float air = in.air;
        lift = mix(lift, 0.55F + 0.18F * leg.side, air);
        pitch = mix(pitch, 24, air);
        stance.z = mix(stance.z, 0.10F + 0.35F * leg.side, air);

        // the dash: thrusters take the weight and the feet skim
        stance.z += in.dash * (0.55F * leg.side - 0.45F * in.dashZ);
        stance.x -= 0.45F * in.dash * in.dashX;
        lift += 0.30F * in.dash * (0.6F + 0.4F * leg.side);
        pitch += 18 * in.dash * in.dashZ;

        Quaternionf footYaw = new Quaternionf().rotationY(toeOut * RAD);
        Quaternionf footTurn = new Quaternionf(footYaw).rotateX(pitch * RAD);
        // pivot on the ball when the heel is up, on the heel when the toe is up
        Vector3f ball = new Vector3f(stance.x, leg.ballHeight + lift, stance.z);
        Vector3f ankle;
        if (pitch >= 0) {
            ankle = footTurn.transform(new Vector3f(leg.ankleFromBall)).add(ball);
        } else {
            Vector3f heel = footYaw.transform(new Vector3f(leg.heelFromBall)).add(ball);
            Vector3f fromHeel = new Vector3f(leg.ankleFromBall).sub(leg.heelFromBall);
            ankle = footTurn.transform(fromHeel).add(heel);
        }

        // ---- solve: metatarsal first, then knee
        Vector3f hip = this.at(leg.thigh);
        float planeYaw = (in.hipYaw * 0.5F + toeOut * 0.5F + leg.side * 5) * RAD;
        Vector3f ahead = new Vector3f((float) Math.sin(planeYaw), 0, (float) Math.cos(planeYaw));
        float tilt = (22 + 0.55F * Math.max(0, pitch) + 0.15F * Math.min(0, pitch)) * RAD;
        Vector3f metaUp = new Vector3f(ahead).mul(-(float) Math.sin(tilt)).add(0, (float) Math.cos(tilt), 0);
        // the lower leg follows the hip sideways
        metaUp.x += Math.clamp((hip.x - ankle.x) * 0.20F, -0.25F, 0.25F);
        metaUp.normalize();
        Vector3f straight = new Vector3f(hip).sub(ankle).normalize();
        float longest = (leg.thighLength + leg.shinLength) * 0.985F;
        Vector3f hock = new Vector3f();
        for (int i = 0; i <= 12; i++) {
            Vector3f dir = new Vector3f(metaUp).lerp(straight, i / 12.0F).normalize();
            hock.set(ankle).fma(leg.metaLength, dir);
            if (hock.distance(hip) <= longest) {
                break;
            }
        }
        Vector3f line = new Vector3f(hock).sub(hip);
        float d = Math.clamp(line.length(), Math.abs(leg.thighLength - leg.shinLength) + 0.05F, longest);
        line.normalize();
        float cosine = (leg.thighLength * leg.thighLength + d * d - leg.shinLength * leg.shinLength) / (2 * leg.thighLength * d);
        float bend = (float) Math.acos(Math.clamp(cosine, -1.0F, 1.0F));
        Vector3f pole = new Vector3f(ahead).fma(-ahead.dot(line), line).normalize();
        Vector3f thighDir = new Vector3f(line).mul((float) Math.cos(bend)).fma((float) Math.sin(bend), pole);
        Vector3f knee = new Vector3f(hip).fma(leg.thighLength, thighDir);
        Vector3f hinge = new Vector3f(ahead.z, 0, -ahead.x);

        this.aim(leg.thigh, leg.thighRest, leg.thighDir, thighDir, hinge);
        this.aim(leg.knee, leg.kneeRest, leg.shinDir, new Vector3f(hock).sub(knee).normalize(), hinge);
        this.aim(leg.hock, leg.hockRest, leg.metaDir, new Vector3f(ankle).sub(hock).normalize(), hinge);
        this.setRotation(leg.ankle, new Quaternionf(footTurn).mul(leg.ankleRest));
        // toes stay flat on the ground while the heel lifts
        float toe = p < duty ? 1 : 0.35F;
        this.setRotation(leg.ball, new Quaternionf(footYaw).rotateX(pitch * (pitch > 0 ? 1 - toe * (1 - air) : 1) * RAD).mul(leg.ballRest));
    }

    /** Points a bone along {@code to}, keeping its hinge axis on {@code hinge}: it never twists about its own length. */
    private void aim(int node, Quaternionf rest, Vector3f from, Vector3f to, Vector3f hinge) {
        Quaternionf a = frame(from, new Vector3f(1, 0, 0));
        Quaternionf b = frame(to, hinge);
        this.setRotation(node, b.mul(a.conjugate()).mul(rest));
    }

    private static Quaternionf frame(Vector3f along, Vector3f hinge) {
        Vector3f x = new Vector3f(hinge).fma(-hinge.dot(along), along).normalize();
        Vector3f z = new Vector3f(x).cross(along);
        return new Quaternionf().setFromNormalized(new org.joml.Matrix3f(x, along, z));
    }

    /** Sets a joint's model-space rotation and refreshes only that joint. Parents must be posed first. */
    private void setRotation(int node, Quaternionf rotation) {
        int parent = this.model.nodes.get(node).parent;
        Quaternionf p = this.globals[parent].getNormalizedRotation(new Quaternionf());
        this.pose.rotation[node].set(p.conjugate().mul(rotation)).normalize();
        this.pose.globals(this.model, this.globals);
    }

    private void place(int node, Vector3f position, Quaternionf rotation) {
        int parent = this.model.nodes.get(node).parent;
        Matrix4f inverse = this.globals[parent].invert(new Matrix4f());
        inverse.transformPosition(position, this.pose.translation[node]);
        this.setRotation(node, rotation);
    }

    // ================================================================================================== missile pod

    private static final Vector3f ARM_ROOT = new Vector3f(0.35F, 7.25F, -1.32F);
    private static final Vector3f POD_PIVOT = new Vector3f(1.29F, 7.31F, -1.38F);

    /**
     * The left missile arm swings its pod up over the shoulder and levels it, then the caps of the tubes fold back. The
     * right arm carries the sword on the clamp where a second pod would sit.
     */
    private void pod(Input in) {
        this.pose.scale[this.rightPod].set(0, 0, 0);
        float up = in.podRaised;
        if (up > 0) {
            float lift = 52 * ease(up / 0.75F);
            float level = 82 * ease((up - 0.25F) / 0.75F);
            Matrix4f torso = this.torso();
            Vector3f root = torso.transformPosition(new Vector3f(ARM_ROOT));
            Vector3f pivot = torso.transformPosition(new Vector3f(POD_PIVOT));
            Quaternionf frame = torso.getNormalizedRotation(new Quaternionf());
            Quaternionf raise = new Quaternionf(frame).rotateZ(lift * RAD).mul(new Quaternionf(frame).conjugate());
            this.pivotAbout(this.podArm, root, raise);
            this.pose.globals(this.model, this.globals);
            raise.transform(pivot.sub(root)).add(root);
            // the pod itself stays upright while the arm lifts, then tips forward
            Quaternionf tip = new Quaternionf(frame).rotateX(level * RAD).rotateZ(-lift * RAD).mul(new Quaternionf(frame).conjugate());
            this.pivotAbout(this.podHead, pivot, tip);
            this.pose.globals(this.model, this.globals);
        }
        if (in.podOpen > 0) {
            for (int i = 0; i < 6; i++) {
                // front caps fold forward, rear caps back
                this.pose.rotation[this.podCaps[i]].set(this.idlePose.rotation[this.podCaps[i]]);
                Quaternionf turn = this.idlePodTurn[i].conjugate(new Quaternionf())
                        .rotateX((i < 3 ? 115 : -115) * ease(in.podOpen * 1.4F - i % 3 * 0.2F) * RAD).mul(this.idlePodTurn[i]);
                this.pose.rotation[this.podCaps[i]].premul(turn);
            }
        }
        this.pose.globals(this.model, this.globals);
    }

    private void pivotAbout(int node, Vector3f at, Quaternionf turn) {
        Matrix4f turned = new Matrix4f().translate(at).rotate(turn).translate(-at.x, -at.y, -at.z).mul(this.globals[node]);
        Matrix4f local = this.globals[this.model.nodes.get(node).parent].invert(new Matrix4f()).mul(turned);
        local.getTranslation(this.pose.translation[node]);
        local.getNormalizedRotation(this.pose.rotation[node]);
    }

    // ================================================================================================== hatch

    private void hatch(Input in) {
        if (in.hatchOpen <= 0) {
            return;
        }
        this.upperHatchMotion.set(this.globals[this.upperHatch]).invert();
        this.rotateAbout(this.upperHatch, UPPER_HINGE, -UPPER_OPEN * in.hatchOpen);
        this.rotateAbout(this.lowerHatch, LOWER_HINGE, LOWER_OPEN * in.hatchOpen);
        this.pose.globals(this.model, this.globals);
        // The Source optic assembly is a sibling of the hatch. finish() carries it with the opening panel.
        this.upperHatchMotion.mulLocal(this.globals[this.upperHatch]);
    }

    /** Skinning matrices of the current pose. */
    Matrix4f[] skin(Input in) {
        if (in.hatchOpen > 0) {
            for (int node : this.model.topoOrder) {
                if (this.opticSubtree[node]) {
                    this.globals[node].mulLocal(this.upperHatchMotion);
                }
            }
        }
        return Pose.skinMatrices(this.model, 0, this.globals, null);
    }

    /** Rotates a joint about the X axis through a hinge point given in model space, carried by the spine. */
    private void rotateAbout(int node, Vector3f hinge, float degrees) {
        Vector3f at = this.torso().transformPosition(hinge, new Vector3f());
        Matrix4f turned = new Matrix4f().translate(at).rotateX(degrees * RAD)
                .translate(-at.x, -at.y, -at.z).mul(this.globals[node]);
        Matrix4f local = this.globals[this.model.nodes.get(node).parent].invert(new Matrix4f()).mul(turned);
        local.getTranslation(this.pose.translation[node]);
        local.getNormalizedRotation(this.pose.rotation[node]);
    }

    // ================================================================================================== arms and gun

    /** Motion of the torso away from its rest pose. */
    private Matrix4f torso() {
        return new Matrix4f(this.globals[this.spine]).mul(this.spineRestInverse);
    }

    /**
     * Holds the gun. From the cockpit it rides at the pilot's lower right. From outside it is carried in both hands: the
     * torso blades a little to bring the left shoulder forward, the barrel still lies on the aim. Running carries it
     * low across the chest, a reload cants it toward the left hand.
     */
    private void holdGun(Input in, ReloadHand reloadHand) {
        float ext = in.external;
        float ready = in.ready;
        float eased = ease(ready);
        float run = in.sprint * ready;
        float reload = in.reloadBlend * ready;
        float sin = (float) Math.sin(in.gait);
        Matrix4f torso = this.torso();

        // the left shoulder comes forward to reach the gun
        float brace = ext * eased * (1 - reload);
        this.leanShoulder(this.leftClav, -14 * reload - 20 * brace);
        this.shrug(this.leftClav, this.doing.leftShrug);
        this.shrug(this.rightClav, -this.doing.rightShrug);
        this.leanShoulder(this.rightClav, 8 * reload - 8 * brace);

        Vector3f low = new Vector3f(-2.45F, 4.10F, 1.05F).lerp(new Vector3f(-2.15F, 3.72F, 0.72F), ext);
        Vector3f up = new Vector3f(-1.85F, 5.20F, 1.55F).lerp(new Vector3f(-0.88F, 4.96F, 0.54F), ext);
        Vector3f carry = new Vector3f(-1.60F, 4.85F, 1.65F).lerp(new Vector3f(-1.04F, 4.76F, 0.66F), ext);
        Vector3f grip = low.lerp(up, eased, new Vector3f());
        grip.lerp(carry, run * mix(0.85F, 1, ext));
        grip.lerp(new Vector3f(-1.35F, 4.95F, 1.15F), this.doing.gunUp);
        // a reload lifts the gun into view: from the seat ahead of the pilot, from outside against the chest
        grip.lerp(new Vector3f(-1.12F, 5.52F, 2.05F).lerp(new Vector3f(-0.95F, 4.72F, 0.45F), ext), reload);
        // for the sword the left hand keeps the gun, low at that hip
        float aside = Math.max(SwordMove.aside(in.swordSeconds), ease(in.blade)) * ready;
        grip.lerp(new Vector3f(0.35F, 3.35F, 0.95F).lerp(new Vector3f(0.10F, 4.82F, -0.05F), ext), aside);
        float[] heave = Xo16Rig.heave(in.reloadSeconds);
        grip.add(heave[0], heave[1], heave[2]);
        float stride = (float) Math.sin(in.gait * 2.0F) * mix(run, in.gaitAmount * mix(0.5F, 1, run), ext);
        grip.add(0.05F * sin * in.gaitAmount * ext, in.bob * mix(0.4F, 0.6F, ext) + in.land * 0.35F + mix(0.028F, 0.07F, ext) * stride, mix(0.012F, 0.03F, ext) * -stride);
        Vector3f anchor = torso.transformPosition(grip, new Vector3f());

        // The barrel converges on whatever the crosshair is on.
        float distance = Math.max(in.targetDistance, 8.0F);
        float convergeYaw = (float) Math.toDegrees(Math.atan2(-grip.x, distance)) * ready;
        float convergePitch = (float) Math.toDegrees(Math.atan2(6.45F - grip.y, distance)) * ready;
        float yawDeg = in.torsoTwist + in.lagYaw + in.drift + convergeYaw * (1 - reload) * (1 - run)
                + mix(16, 34, ext) * run + mix(13, 24, ext) * reload + heave[4] + ext * (1 - eased) * 4 + this.doing.gunYaw;
        float pitchDeg = mix(mix(16.0F, 30.0F, ext), in.aimPitch, ready) - in.climb + in.lagPitch - in.rock * 0.35F - convergePitch
                + mix(15, 17, ext) * run + mix(-9, 4, ext) * reload + heave[3] + mix(0.5F, 1.5F, ext) * stride + mix(26, 15, ext) * aside - 34 * this.doing.gunUp + 22 * in.collapse;
        float rollDeg = this.doing.gunRoll + mix(30, 26, ext) * reload + heave[5] + mix(9, 14, ext) * run + mix(0.6F, 2.0F, ext) * sin * mix(run, in.gaitAmount, ext);
        this.gunMatrix.identity().translate(anchor)
                .rotate(new Quaternionf().rotationYXZ(yawDeg * RAD, pitchDeg * RAD, rollDeg * RAD))
                .translate(0, 0, -in.kick).translate(-Xo16.GRIP_X, -Xo16.GRIP_Y, -Xo16.GRIP_Z);

        this.pose.globals(this.model, this.globals);

        if (ext > 0 && in.reloadSeconds < 0) {
            // The support hand must truly reach: draw the gun in by whatever the arm lacks.
            Vector3f from = this.at(this.leftShoulder);
            Vector3f lack = this.gunMatrix.transformPosition(new Vector3f(Xo16Rig.CRADLE.wrist)).sub(from);
            float longest = this.leftArm.upperLength + this.leftArm.foreLength - 0.03F;
            float over = Math.max(0, lack.length() - longest) * eased * ext;
            this.gunMatrix.translateLocal(lack.normalize().mul(-over));
        }

        // ---- right hand: fixed to the grip, whatever way the gun is carried the wrist does the turning
        Vector3f rightWrist = this.gunMatrix.transformPosition(new Vector3f(RIGHT_HAND_AT));
        boolean seated = ext < 0.01F;
        Quaternionf gunTurn = this.gunMatrix.getNormalizedRotation(new Quaternionf());
        Quaternionf rightTurn = new Quaternionf(gunTurn).mul(RIGHT_HAND);
        float onHilt = Math.max(SwordMove.hand(in.swordSeconds), ease(in.blade));
        float swap = SwordMove.swap(in.swordSeconds, in.bladeKind);
        float flip = 0;
        Vector3f rightForearm = torso.transformDirection(new Vector3f(0.30F, 0.42F, 0.86F));
        Vector3f rightUpper = torso.transformDirection(new Vector3f(0.05F, -0.35F, 0.94F));
        Vector3f rightPole = torso.transformPosition(new Vector3f(-2.9F, 3.6F, -2.4F));
        if (onHilt > 0) {
            Vector3f hilt = this.swordMatrix.transformPosition(new Vector3f(hiltHandAt(swap, flip)));
            float arc = (float) Math.sin(Math.PI * onHilt);
            rightWrist.lerp(hilt, onHilt).add(torso.transformDirection(new Vector3f(-1.0F * arc, 0.25F * arc, 1.27F * arc)));
            rightTurn.slerp(this.swordMatrix.getNormalizedRotation(new Quaternionf()).mul(hiltHand(flip)), onHilt);
            Vector3f[] droop = this.droop(rightWrist, this.at(this.rightShoulder), this.rightArm.foreLength, torso);
            float sag = ease(in.blade) * DROOP;
            rightPole.lerp(torso.transformPosition(new Vector3f(-5.7F, 4.5F, 4.5F)), onHilt);
            Vector3f from = torso.transformPosition(new Vector3f(-1.75F, 5.35F, -0.55F).lerp(new Vector3f(-1.9F, 4.4F, 0.9F), 1 - ext));
            rightForearm.lerp(new Vector3f(rightWrist).sub(from).normalize(), onHilt);
            rightForearm.lerp(droop[0], sag);
        }
        this.rightArm.neutral = swordNeutralRight * ease(in.blade);
        this.leftArm.neutral = -80 + swordNeutralLeft * ease(in.blade);
        if (seated) {
            this.rightArm.share = 0.75F * (1 - ease(onHilt * 2));
            this.rightArm.solve(rightWrist, rightTurn, rightForearm, rightUpper);
        } else {
            this.reach(this.rightShoulder, this.rightElbow, this.rightWrist, rightWrist);
            this.swivel(this.rightShoulder, this.rightElbow, this.rightWrist, rightPole);
            this.setRotation(this.rightWrist, new Quaternionf(rightTurn));
        }
        if (in.blade > 0.01F || in.swordSeconds >= SwordMove.GRAB && in.swordSeconds <= SwordMove.STOWED) {
            // the sword is wherever the hand really is
            Matrix4f held = new Matrix4f().translationRotate(hiltHandAt(swap, flip), hiltHand(flip)).invert();
            float firm = in.blade > 0.01F ? ease(in.blade)
                    : Math.min(ease((in.swordSeconds - SwordMove.GRAB) / 0.05F), ease((SwordMove.STOWED - in.swordSeconds) / 0.12F));
            Matrix4f inHand = new Matrix4f().translationRotate(this.at(this.rightWrist), this.rotationOf(this.rightWrist)).mul(held);
            this.swordMatrix.lerp(inHand, firm);
        }

        // ---- left hand: hangs and counter-swings, supports the gun, or works the reload
        Vector3f hang = this.at(this.leftWrist);
        float swing = (float) Math.sin(in.gait - PI / 2) * in.gaitAmount * mix(0.55F, 1.0F, in.run) * Math.signum(in.moveZ + 0.01F);
        hang.lerp(torso.transformPosition(new Vector3f(2.22F + 0.20F * in.hatchOpen, 3.62F + 0.16F * Math.abs(swing),
                mix(0.38F, -0.10F, in.hatchOpen) + 0.85F * swing)), ext);
        // from outside the arm cannot reach the handguard, so the hand cradles the drum
        Xo16Rig.Grip hold = Xo16Rig.SUPPORT.to(Xo16Rig.CRADLE, ext);
        if (in.reloadSeconds >= 0 && reloadHand != null) {
            hold = reloadHand.leftHand(in.reloadSeconds);
        }
        // the vortex: arm out, palm to the enemy, fingers spread
        float ward = in.vortex * eased;
        Vector3f wardAt = torso.transformPosition(new Vector3f(1.15F, 5.75F, 2.95F).lerp(new Vector3f(1.80F, 5.95F, 2.20F), ext));
        Quaternionf wardTurn = torso.getNormalizedRotation(new Quaternionf()).mul(WARD);
        Vector3f hand = hang.lerp(this.gunMatrix.transformPosition(new Vector3f(hold.wrist)), eased);
        float busy = this.doing.handWeight;
        if (busy > 0) {
            hand.lerp(torso.transformPosition(new Vector3f(this.doing.hand)), busy);
        }
        // sword mode: both hands on the hilt
        float two = ease(in.blade) * (1 - ease(in.vortex));
        Vector3f hiltLeft = this.swordMatrix.transformPosition(new Vector3f(hiltLeftAt(swap, flip)));
        Quaternionf hiltLeftTurn = this.swordMatrix.getNormalizedRotation(new Quaternionf()).mul(hiltLeft(flip));
        if (two > 0) {
            hand.lerp(hiltLeft, two);
        }
        if (ward > 0) {
            hand.lerp(wardAt, ward);
        }
        if (seated) {
            // the forearm comes from where the grip asks, leaning toward the line of the hand so the wrist stays easy
            Quaternionf handTurn = new Quaternionf(gunTurn).mul(hold.hand);
            Vector3f fingers = handTurn.transform(new Vector3f(1, 0, 0));
            Vector3f forearm = torso.transformDirection(new Vector3f(hold.forearm)).normalize().lerp(fingers, 0.45F);
            Vector3f held = this.gunMatrix.transformPosition(new Vector3f(hold.wrist));
            Vector3f upper = torso.transformDirection(new Vector3f(-0.22F, 0.30F, 0.93F));
            if (two > 0) {
                held.lerp(hiltLeft, two);
                handTurn.slerp(hiltLeftTurn, two);
                forearm.lerp(new Vector3f(held).sub(this.at(this.leftShoulder)).normalize(), two);
                Vector3f[] droop = this.droop(held, this.at(this.leftShoulder), this.leftArm.foreLength, torso);
                forearm.lerp(droop[0], two * DROOP);
            }
            if (ward > 0) {
                held.lerp(wardAt, ward);
                handTurn.slerp(wardTurn, ward);
                forearm.lerp(torso.transformDirection(new Vector3f(-0.30F, 0.62F, 0.72F)), ward);
            }
            this.leftArm.solve(held, handTurn, forearm, upper);
        } else {
            this.reach(this.leftShoulder, this.leftElbow, this.leftWrist, hand);
            this.swivel(this.leftShoulder, this.leftElbow, this.leftWrist, torso.transformPosition(new Vector3f(3.0F, 3.4F, -1.8F)));
            // a wrist only bends so far: past that the hand follows the forearm
            Quaternionf turned = new Quaternionf(gunTurn).mul(hold.hand);
            Vector3f line = this.at(this.leftWrist).sub(this.at(this.leftElbow)).normalize();
            Vector3f fingers = turned.transform(new Vector3f(1, 0, 0));
            float bend = line.angle(fingers);
            float limit = 50 * RAD;
            if (bend > limit) {
                turned.premul(new Quaternionf().slerp(new Quaternionf().rotationTo(fingers, line), (bend - limit) / bend));
            }
            if (two > 0) {
                turned.slerp(hiltLeftTurn, two);
            }
            this.setRotation(this.leftWrist, this.rotationOf(this.leftWrist).slerp(turned, Math.max(eased, two)));
            if (ward > 0) {
                this.setRotation(this.leftWrist, this.rotationOf(this.leftWrist).slerp(wardTurn, ward));
            }
            if (busy > 0) {
                Quaternionf shown = torso.getNormalizedRotation(new Quaternionf()).mul(this.doing.turn);
                this.setRotation(this.leftWrist, this.rotationOf(this.leftWrist).slerp(shown, busy));
            }
        }
        if (in.reloadSeconds >= 0 && reloadHand != null) {
            Vector3f miss = this.at(this.leftWrist).sub(this.gunMatrix.transformPosition(new Vector3f(hold.wrist)));
            reloadHand.carry(this.gunMatrix.getNormalizedRotation(new Quaternionf()).conjugate().transform(miss));
        }

        // Fingers rest on the surface they hold (fitted to the gun's mesh, see RigPreview.fit). Recoil makes them squeeze.
        float squeeze = Math.clamp(in.kick * 28.0F + in.flash * 6.0F, 0.0F, 14.0F) / 14.0F;
        float[] right = RIGHT_FINGERS.clone();
        // the trigger finger lies along the guard until there is something to shoot
        float pull = Math.max(in.trigger, squeeze);
        for (int k = 0; k < 3; k++) {
            right[k] = mix(TRIGGER_READY[k], RIGHT_FINGERS[k], pull);
        }
        float pass = 0.5F * (float) Math.sin(Math.PI * swap);
        this.fingers("r", Xo16Rig.blend(right, Xo16Rig.blend(HILT_FINGERS, Xo16Rig.RELAXED, pass), onHilt));
        this.fingers("l", Xo16Rig.blend(Xo16Rig.blend(Xo16Rig.blend(Xo16Rig.blend(Xo16Rig.RELAXED, hold.curls, eased), this.doing.fingers, busy), SPREAD, ward), Xo16Rig.blend(HILT_LEFT_FINGERS, Xo16Rig.RELAXED, pass), two));
        this.vortexAt.set(this.at(this.leftWrist)).add(torso.transformDirection(new Vector3f(-0.08F, 0.62F, 0.95F)));
        this.pose.globals(this.model, this.globals);
    }


    /** The hands' placement on the gun, in gun space, taken from the aimed pose where they fit. */
    /**
     * Two hands on the hilt of a heavy blade, fitted to its shape (RigPreview.fit "twohand"): wrist, hand turn, knuckles. The right hand
     * sits under the guard and the left at the pommel end. Several fits are kept so they can be compared in the preview.
     */
    private record SwordHand(Vector3f at, Quaternionf turn, float[] curls) {
        SwordHand(float x, float y, float z, float qx, float qy, float qz, float qw, float... curls) {
            this(new Vector3f(x, y, z), new Quaternionf(qx, qy, qz, qw).normalize(), curls);
        }
    }

    private static final SwordHand[] RIGHTS = {
            // forearms run straight at the handle from the pilot's side; the fists close round it
            new SwordHand(-0.022F, 0.488F, -0.584F, -0.4042F, -0.6292F, -0.5429F, 0.3820F, 28, 88, 76, 80, 60, 0, 80, 70, 0, 18, 0, 46),
            new SwordHand(0.036F, 0.483F, -0.568F, 0.5942F, -0.4418F, 0.3733F, 0.5590F, 40, 100, 76, 80, 70, 0, 80, 68, 0, 18, 0, 46)};
    private static final SwordHand[] LEFTS = {
            new SwordHand(-0.015F, 0.189F, -0.584F, 0.3888F, -0.5758F, 0.5892F, 0.4123F, 64, 82, 56, 80, 70, 66, 80, 62, 66, 18, 0, 46),
            new SwordHand(0.008F, 0.199F, -0.581F, -0.6091F, -0.4295F, -0.3612F, 0.5604F, 34, 100, 34, 80, 70, 66, 80, 70, 42, 18, 0, 46)};
    private static final int GRIP = Integer.getInteger("titans.grip", 0);
    /** The handle is almost round, so a fist closes on it from any side: how far each is turned about it, degrees. */
    /** How far the arms' resting twist is turned in sword mode, so the forearms stay clear of their limits through a cut. */
    static float swordNeutralRight = Float.parseFloat(System.getProperty("titans.nR", "110")), swordNeutralLeft = Float.parseFloat(System.getProperty("titans.nL", "120"));
    static float rollRight = Float.parseFloat(System.getProperty("titans.rollR", "80")), rollLeft = Float.parseFloat(System.getProperty("titans.rollL", "320"));
    static final Vector3f HILT_HAND_AT0 = RIGHTS[GRIP].at;
    static final Quaternionf HILT_HAND0 = RIGHTS[GRIP].turn;
    static final float[] HILT_FINGERS = RIGHTS[GRIP].curls;
    static final Vector3f HILT_LEFT_AT0 = LEFTS[GRIP].at;
    static final Quaternionf HILT_LEFT0 = LEFTS[GRIP].turn;
    static final float[] HILT_LEFT_FINGERS = LEFTS[GRIP].curls;

    private static Vector3f rolled(Vector3f at, float degrees) {
        return new Quaternionf().rotationY(degrees * RAD).transform(new Vector3f(at));
    }

    private static Quaternionf rolled(Quaternionf turn, float degrees) {
        return new Quaternionf().rotationY(degrees * RAD).mul(turn);
    }

    /** How far the elbows hang below the shoulders with the sword in both hands: out of the pilot's view and a heavy stance. */
    static float DROOP = Float.parseFloat(System.getProperty("titans.droop", "1"));
    static float DROP = Float.parseFloat(System.getProperty("titans.drop", "0.4"));

    /** The forearm turned up so the elbow hangs low, in the torso frame. */
    private Vector3f[] droop(Vector3f held, Vector3f shoulder, float forearmLength, Matrix4f torso) {
        Vector3f line = new Vector3f(held).sub(shoulder).normalize();
        Vector3f f = new Vector3f(line).add(torso.transformDirection(new Vector3f(0, DROP, 0))).normalize();
        return new Vector3f[] {f, null};
    }

    /** The hands pass each other on the grip when the next cut comes from the other side; {@code swap} 0 has the right on top. */
    private static Vector3f slid(Vector3f at, float y, float swap) {
        float lift = 1 + 0.35F * (float) Math.sin(Math.PI * swap);
        return new Vector3f(at.x * lift, y, at.z * lift);
    }

    static Vector3f hiltHandAt(float swap, float flip) {
        return slid(rolled(HILT_HAND_AT0, rollRight - 180 * flip), HILT_HAND_AT0.y + (HILT_LEFT_AT0.y - HILT_HAND_AT0.y) * swap, swap);
    }

    static Vector3f hiltLeftAt(float swap, float flip) {
        return slid(rolled(HILT_LEFT_AT0, rollLeft - 180 * flip), HILT_LEFT_AT0.y + (HILT_HAND_AT0.y - HILT_LEFT_AT0.y) * swap, swap);
    }

    static Quaternionf hiltHand(float flip) { return rolled(HILT_HAND0, rollRight - 180 * flip); }
    static Quaternionf hiltLeft(float flip) { return rolled(HILT_LEFT0, rollLeft - 180 * flip); }

    /** Sword mode, for the preview tools. */
    static Vector3f hiltHandAt(float swap) { return hiltHandAt(swap, 0); }
    static Vector3f hiltLeftAt(float swap) { return hiltLeftAt(swap, 0); }

    static Vector3f hiltHandAt() { return rolled(HILT_HAND_AT0, rollRight); }
    static Quaternionf hiltHand() { return rolled(HILT_HAND0, rollRight); }
    static Vector3f hiltLeftAt() { return rolled(HILT_LEFT_AT0, rollLeft); }
    static Quaternionf hiltLeft() { return rolled(HILT_LEFT0, rollLeft); }
    static final Vector3f RIGHT_HAND_AT = new Vector3f(-0.399F, 0.217F, -0.430F);
    static final Quaternionf RIGHT_HAND = new Quaternionf(-0.3703F, -0.4060F, -0.4908F, 0.6762F).normalize();

    static final float[] RIGHT_FINGERS = {6, 54, 30, 6, 78, 0, 40, 82, 0, 28, 10, 0};
    /** Palm out: fingers up, back of the hand to the pilot. */
    private static final Quaternionf WARD = new Quaternionf().setFromNormalized(new org.joml.Matrix3f(
            new Vector3f(-0.12F, 0.94F, 0.32F).normalize(), new Vector3f(0.05F, 0.33F, -0.94F).normalize(),
            new Vector3f(-0.12F, 0.94F, 0.32F).normalize().cross(new Vector3f(0.05F, 0.33F, -0.94F).normalize()))).normalize();
    private static final float[] SPREAD = {4, 6, 4, 2, 4, 3, 5, 8, 5, 0, 0, 0};
    static final float[] TRIGGER_READY = {8, 14, 8};

    private static Quaternionf turn(float yaw, float pitch, float roll) {
        return new Quaternionf().rotationYXZ(yaw * RAD, pitch * RAD, roll * RAD);
    }

    /** Applies a model-space rotation about a joint's own origin. */
    private void rotateBy(int node, Quaternionf q) {
        Quaternionf parent = this.globals[this.model.nodes.get(node).parent].getNormalizedRotation(new Quaternionf());
        this.pose.rotation[node].premul(new Quaternionf(parent).conjugate().mul(q).mul(parent));
    }

    /** Two-bone reach: bends the elbow and swings the shoulder until the wrist is on the target (as far as the arm allows). */
    private void reach(int shoulder, int elbow, int wrist, Vector3f target) {
        for (int pass = 0; pass < 3; pass++) {
            Vector3f s = this.at(shoulder);
            Vector3f e = this.at(elbow);
            Vector3f w = this.at(wrist);
            float a = e.distance(s);
            float b = w.distance(e);
            float d = Math.clamp(target.distance(s), Math.abs(a - b) + 0.02F, a + b - 0.02F);
            Vector3f toS = new Vector3f(s).sub(e);
            Vector3f toW = new Vector3f(w).sub(e);
            float current = toS.angle(toW);
            float wanted = (float) Math.acos(Math.clamp((a * a + b * b - d * d) / (2 * a * b), -1.0F, 1.0F));
            Vector3f axis = new Vector3f(toS).cross(toW);
            if (axis.lengthSquared() > 1.0E-8F) {
                this.rotateBy(elbow, new Quaternionf().rotationAxis(wanted - current, axis.normalize()));
                this.pose.globals(this.model, this.globals);
            }
            s = this.at(shoulder);
            w = this.at(wrist);
            Vector3f from = new Vector3f(w).sub(s);
            Vector3f to = new Vector3f(target).sub(s);
            if (from.lengthSquared() > 1.0E-8F && to.lengthSquared() > 1.0E-8F) {
                this.rotateBy(shoulder, new Quaternionf().rotationTo(from.normalize(), to.normalize()));
                this.pose.globals(this.model, this.globals);
            }
        }
    }

    /** Turns the elbow toward a pole point without moving the hand: the arm swivels about the shoulder-wrist line. */
    private void swivel(int shoulder, int elbow, int wrist, Vector3f pole) {
        Vector3f s = this.at(shoulder);
        Vector3f axis = this.at(wrist).sub(s);
        if (axis.lengthSquared() < 1.0E-6F) {
            return;
        }
        axis.normalize();
        Vector3f e = this.at(elbow).sub(s);
        Vector3f p = new Vector3f(pole).sub(s);
        e.fma(-e.dot(axis), axis);
        p.fma(-p.dot(axis), axis);
        if (e.lengthSquared() < 1.0E-6F || p.lengthSquared() < 1.0E-6F) {
            return;
        }
        this.rotateBy(shoulder, new Quaternionf().rotationAxis(e.angleSigned(p, axis), axis));
        this.pose.globals(this.model, this.globals);
    }

    /** Lifts a shoulder, degrees. */
    private void shrug(int clav, float degrees) {
        if (Math.abs(degrees) > 0.01F) {
            this.rotateBy(clav, new Quaternionf().rotationZ(degrees * RAD));
            this.pose.globals(this.model, this.globals);
        }
    }

    /** Swings a collarbone about the vertical axis: negative takes the shoulder forward on the left side. */
    private void leanShoulder(int clav, float degrees) {
        if (Math.abs(degrees) > 0.01F) {
            this.rotateBy(clav, new Quaternionf().rotationY(degrees * RAD));
            this.pose.globals(this.model, this.globals);
        }
    }

    private static final String[] FINGERS = {"Index", "Mid", "Ring", "Thumb"};

    /**
     * Sets a hand's knuckles: index, middle, ring, thumb, three joints each, degrees of closing. The rig's fingers flex
     * toward the palm with negative turns, its thumb with positive.
     */
    void fingers(String side, float[] close) {
        for (int f = 0; f < 4; f++) {
            for (int k = 0; k < 3; k++) {
                Integer node = this.model.nodeByName.get("def_" + side + "_fin" + FINGERS[f] + (char) ('A' + k));
                if (node != null) {
                    this.pose.rotation[node].rotateZ((f == 3 ? 1 : -1) * close[f * 3 + k] * RAD);
                }
            }
        }
    }
}
