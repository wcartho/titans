package com.titans.client;

import com.titans.engine.gltf.GltfLoader;
import com.titans.engine.gltf.GltfModel;
import org.joml.Vector3f;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class TitanRigTest {
    private static final float PI = (float) Math.PI;
    private static GltfModel model;
    private static TitanRig rig;

    @BeforeAll
    static void load() throws Exception {
        try (var asset = TitanRigTest.class.getResourceAsStream("/assets/titans/models/titan.glb")) {
            model = GltfLoader.load(asset.readAllBytes(), null);
        }
        rig = new TitanRig(model);
    }

    private static Vector3f joint(String name) {
        return rig.at(model.nodeByName.get(name));
    }

    private static TitanRig.Input moving(float x, float z, float run, float stride) {
        TitanRig.Input in = new TitanRig.Input();
        in.gaitAmount = 1;
        in.moveX = x;
        in.moveZ = z;
        in.run = run;
        in.stride = stride;
        in.hipYaw = 35 * x;
        return in;
    }

    private static final TitanRig.Input[] GAITS = {
            moving(0, 1, 0, 3.33F), moving(0, 1, 1, 3.77F), moving(0, -1, 0, 2.2F), moving(1, 0, 0, 1.86F), moving(-1, 0, 0, 1.86F)};

    @Test
    void plantedFeetDoNotSlide() {
        for (TitanRig.Input in : GAITS) {
            float duty = TitanRig.duty(in.run);
            float minX = 9, maxX = -9, minZ = 9, maxZ = -9;
            for (int i = 0; i <= 40; i++) {
                in.gait = 2 * PI * duty * i / 40 * 0.999F;
                rig.pose(in, null);
                Vector3f ball = joint("def_l_ball");
                float travelled = in.stride * in.gait / PI;
                float x = ball.x + in.moveX * travelled, z = ball.z + in.moveZ * travelled;
                minX = Math.min(minX, x); maxX = Math.max(maxX, x);
                minZ = Math.min(minZ, z); maxZ = Math.max(maxZ, z);
            }
            assertTrue(maxX - minX < 0.06F && maxZ - minZ < 0.06F,
                    "foot slides " + (maxX - minX) + ", " + (maxZ - minZ) + " moving " + in.moveX + "," + in.moveZ + " run " + in.run);
        }
    }

    @Test
    void kneesNeverFoldInwardAndAlwaysBendForward() {
        for (TitanRig.Input in : GAITS) {
            for (int i = 0; i < 48; i++) {
                in.gait = 2 * PI * i / 48;
                rig.pose(in, null);
                for (String side : new String[] {"l", "r"}) {
                    Vector3f hip = joint("def_" + side + "_thigh"), knee = joint("def_" + side + "_thighLow");
                    Vector3f hock = joint("def_" + side + "_knee");
                    // in the frame of the turned hips
                    float yaw = -in.hipYaw * PI / 180;
                    Vector3f shin = new Vector3f(hock).sub(hip).rotateY(yaw);
                    Vector3f thigh = new Vector3f(knee).sub(hip).rotateY(yaw);
                    float along = thigh.dot(shin) / shin.lengthSquared();
                    Vector3f bend = new Vector3f(thigh).fma(-along, shin);
                    float outward = side.equals("l") ? bend.x : -bend.x;
                    assertTrue(bend.z > 0.1F, "knee bends backward " + bend.z);
                    assertTrue(outward > -0.12F, "knee folds inward " + outward);
                }
            }
        }
    }

    @Test
    void bothHandsStayOnTheGun() {
        for (TitanRig.Input in : GAITS) {
            in.hasGun = true;
            in.ready = 1;
            in.sprint = in.run;
            for (int i = 0; i < 24; i++) {
                in.gait = 2 * PI * i / 24;
                rig.pose(in, null);
                Vector3f hand = rig.gunMatrix.transformPosition(new Vector3f(TitanRig.RIGHT_HAND_AT));
                assertTrue(hand.distance(joint("def_r_wrist")) < 0.08F, "right hand off the grip " + hand.distance(joint("def_r_wrist")));
                Vector3f support = rig.gunMatrix.transformPosition(new Vector3f(Xo16Rig.CRADLE.wrist));
                assertTrue(support.distance(joint("def_l_wrist")) < 0.05F, "left hand off the gun " + support.distance(joint("def_l_wrist")));
            }
            in.hasGun = false;
        }
    }

    @Test
    void fingersCloseTowardThePalm() {
        TitanRig.Input in = new TitanRig.Input();
        in.hasGun = true;
        in.ready = 1;
        in.external = 0;
        rig.pose(in, null);
        for (String side : new String[] {"l", "r"}) {
            Vector3f tip = rig.globals[model.nodeByName.get("def_" + side + "_wrist")].invert(new org.joml.Matrix4f())
                    .transformPosition(joint("def_" + side + "_finMidC"));
            assertTrue(side.equals("l") ? tip.y < -0.2F : tip.y > 0.2F, side + " fingers bend backward: " + tip.y);
        }
    }

    @Test
    void leftHandWorksEveryBeatOfTheReload() throws Exception {
        Xo16Rig gun;
        try (var asset = TitanRigTest.class.getResourceAsStream("/assets/titans/models/xo16.glb")) {
            gun = new Xo16Rig(GltfLoader.load(asset.readAllBytes(), null));
        }
        TitanRig.Input in = new TitanRig.Input();
        in.hasGun = true;
        in.ready = 1;
        in.reloadBlend = 1;
        in.external = 0;
        Vector3f before = null;
        String[] arm = {"def_l_shoulder", "def_l_elbow", "def_l_wrist", "def_r_shoulder", "def_r_elbow", "def_r_wrist"};
        var last = new org.joml.Quaternionf[arm.length];
        for (int i = 0; i <= 290; i++) {
            in.reloadSeconds = i / 100.0F;
            in.reloadBlend = Math.min(Xo16Rig.ease(in.reloadSeconds / 0.35F), Xo16Rig.ease((Xo16Rig.DONE + 0.05F - in.reloadSeconds) / 0.5F));
            gun.external = 0;
            gun.animate(0, 0, 40, 0, false, in.reloadSeconds);
            rig.pose(in, gun);
            Vector3f wrist = rig.gunMatrix.invert(new org.joml.Matrix4f()).transformPosition(joint("def_l_wrist"));
            assertTrue(wrist.distance(gun.leftHand(in.reloadSeconds).wrist) < 0.05F, "hand misses its hold at " + in.reloadSeconds);
            Vector3f forearm = joint("def_l_wrist").sub(joint("def_l_elbow")).normalize();
            Vector3f fingers = rig.globals[model.nodeByName.get("def_l_wrist")].transformDirection(new Vector3f(1, 0, 0)).normalize();
            assertTrue(Math.toDegrees(forearm.angle(fingers)) < 55, "wrist bent " + Math.toDegrees(forearm.angle(fingers)) + " at " + in.reloadSeconds);
            assertTrue(Math.abs(Math.toDegrees(rig.leftArm.twist)) < 130, "arm wrung round at " + in.reloadSeconds);
            for (int k = 0; k < arm.length; k++) {
                var turn = rig.globals[model.nodeByName.get(arm[k])].getNormalizedRotation(new org.joml.Quaternionf());
                if (last[k] != null) {
                    double step = Math.toDegrees(2 * Math.acos(Math.min(1, Math.abs(turn.dot(last[k])))));
                    assertTrue(step < 9, arm[k] + " snaps " + step + " degrees at " + in.reloadSeconds);
                }
                last[k] = turn;
            }
            if (before != null) {
                assertTrue(wrist.distance(before) < 0.30F, "hand jumps " + wrist.distance(before) + " at " + in.reloadSeconds);
            }
            before = wrist;
        }
    }

    /** Idle, the cut and the next idle are one motion: no step at either end, and no sudden jump anywhere inside. */
    @Test
    void swordIsOneMotion() {
        for (boolean seated : new boolean[] {false, true}) {
            for (int count = 1; count <= 9; count++) {
                float age = 37.5F * count;
                // one cut after another: the sword rests on the side the last cut ended on, and the next one starts from there
                float rest = count > 1 ? 1 : 0;
                org.joml.Matrix4f before = SwordMove.at(-1, seated, 1, 0, count - 1, age, -1, 0, 0, rest), start = SwordMove.at(0, seated, 1, 0, count, age, -1, 0, rest, 0);
                org.joml.Matrix4f idle = SwordMove.at(-1, seated, 1, 0, count, age, -1, 0, 0, 1), end = SwordMove.at(SwordMove.B_END, seated, 1, 0, count, age, -1, 0, rest, 0);
                assertStep("start of cut " + count, before, start);
                assertStep("end of cut " + count, end, idle);
                org.joml.Matrix4f last = start;
                for (float t = 0.005F; t <= SwordMove.B_END; t += 0.005F) {
                    org.joml.Matrix4f now = SwordMove.at(t, seated, 1, 0, count, age + t * 20, -1, 0, rest, 0);
                    float jump = now.getTranslation(new org.joml.Vector3f()).distance(last.getTranslation(new org.joml.Vector3f()));
                    org.junit.jupiter.api.Assertions.assertTrue(jump < (seated ? 0.8F : 0.35F), "hilt jumps " + jump + " m at t=" + t + " cut " + count + " seated=" + seated);
                    last = now;
                }
            }
        }
    }

    private static void assertStep(String what, org.joml.Matrix4f a, org.joml.Matrix4f b) {
        float moved = a.getTranslation(new org.joml.Vector3f()).distance(b.getTranslation(new org.joml.Vector3f()));
        float turned = (float) Math.toDegrees(2 * Math.acos(Math.min(1, Math.abs(a.getNormalizedRotation(new org.joml.Quaternionf()).dot(b.getNormalizedRotation(new org.joml.Quaternionf()))))));
        org.junit.jupiter.api.Assertions.assertTrue(moved < 0.06F && turned < 3, what + ": the blade steps " + moved + " m and " + turned + " degrees");
    }
}
