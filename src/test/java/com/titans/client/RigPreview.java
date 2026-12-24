package com.titans.client;

import com.titans.engine.anim.Pose;
import com.titans.engine.gltf.GltfLoader;
import com.titans.engine.gltf.GltfModel;
import java.awt.image.BufferedImage;
import java.io.ByteArrayInputStream;
import java.io.File;
import java.nio.file.Files;
import java.nio.file.Path;
import javax.imageio.ImageIO;
import org.joml.Matrix4f;
import org.joml.Vector3f;

/** Draws contact sheets of {@link TitanRig} poses without the game. Usage: RigPreview models-dir out-dir [scene...] */
public final class RigPreview {
    static int W = 420, H = 460;
    static final int SS = 2;
    static boolean seat;
    static GltfModel titan, gun, sword;
    static int[][] st, ss;
    static Matrix4f[] swordJoints;
    static int[][] tt, gt;
    static int[][] ts, gs;

    public static void main(String[] a) throws Exception {
        titan = GltfLoader.load(Files.readAllBytes(Path.of(a[0], "titan.glb")), null);
        gun = GltfLoader.load(Files.readAllBytes(Path.of(a[0], "xo16.glb")), null);
        tt = new int[titan.images.size()][]; ts = new int[tt.length][2]; tex(titan, tt, ts);
        gt = new int[gun.images.size()][]; gs = new int[gt.length][2]; tex(gun, gt, gs);
        sword = GltfLoader.load(Files.readAllBytes(Path.of(a[0], "sword.glb")), null);
        st = new int[1][]; ss = new int[1][2]; tex(sword, st, ss);
        swordJoints = Pose.skinMatrices(sword, 0, Pose.bind(sword).globals(sword, null), null);
        TitanRig rig = new TitanRig(titan);
        gunRig = new Xo16Rig(gun);
        for (String n : new String[] {"def_c_bolt", "def_c_handle_3", "def_c_handle_4", "def_c_handle_5", "def_c_magazine"}) {
            if (a[2].equals("capture")) System.out.println(n + gunRig.at(n));
        }
        if (a[2].equals("reach")) {
            for (String n : new String[] {"idle", "sprint", "walk"}) {
                seat = false;
                TitanRig.Input in = scene(n, 0.3F);
                rig.pose(in, null);
                Matrix4f inv = rig.gunMatrix.invert(new Matrix4f());
                Vector3f w = inv.transformPosition(rig.at(titan.nodeByName.get("def_l_wrist"))), e = inv.transformPosition(rig.at(titan.nodeByName.get("def_l_elbow")));
                Vector3f sh = inv.transformPosition(rig.at(titan.nodeByName.get("def_l_shoulder")));
                System.out.println(n + " wrist " + w + " wanted " + Xo16Rig.CRADLE.wrist + " forearm " + new Vector3f(w).sub(e).normalize() + " shoulder " + sh + " wrist-shoulder " + w.distance(sh));
            }
            return;
        }
        if (a[2].equals("capture")) {
            TitanRig.Input in = scene("idle", 0);
            in.external = 1;
            rig.pose(in, null);
            Matrix4f inv = rig.gunMatrix.invert(new Matrix4f());
            for (String w : new String[] {"def_r_wrist", "def_l_wrist"}) {
                Matrix4f m = new Matrix4f(inv).mul(rig.globals[titan.nodeByName.get(w)]);
                System.out.println(w + " " + m.getTranslation(new Vector3f()) + " " + m.getNormalizedRotation(new org.joml.Quaternionf()));
            }
            return;
        }
        if (a[2].equals("plan")) {
            plan(new File(a[1], "plan.png"));
            return;
        }
        if (a[2].equals("fit")) {
            fit(rig);
            return;
        }
        if (a[2].equals("speed")) {
            for (int round = 0; round < 4; round++) {
                long t = System.nanoTime();
                float sum = 0;
                for (int i = 0; i < 2000; i++) {
                    seat = false;
                    TitanRig.Input in = scene("walk", i / 200F);
                    rig.pose(in, gunRig);
                    sum += rig.skin(in)[5].m30();
                }
                System.out.printf("pose %.3f ms (%f)%n", (System.nanoTime() - t) / 2000 / 1e6, sum);
            }
            return;
        }
        if (a[2].equals("armreach")) {
            for (boolean seated : new boolean[] {true, false}) {
                seat = seated;
                TitanRig.Input in = scene("idle", 0);
                in.external = seated ? 0 : 1;
                in.blade = 1;
                gunRig.external = in.external;
                gunRig.animate(0, 0, 40, 0, false, -1);
                rig.pose(in, gunRig);
                Matrix4f torso = new Matrix4f(rig.globals[rig.spine]).mul(rig.spineRest.invert(new Matrix4f())), inv = new Matrix4f(torso).invert();
                for (String n : new String[] {"l", "r"}) {
                    Vector3f sh = inv.transformPosition(rig.at(titan.nodeByName.get("def_" + n + "_shoulder")), new Vector3f());
                    System.out.printf("%s %s shoulder in torso frame %.2f %.2f %.2f, arm %.2f + %.2f%n", seated ? "seat" : "out ", n, sh.x, sh.y, sh.z,
                            (n.equals("l") ? rig.leftArm : rig.rightArm).upperLength, (n.equals("l") ? rig.leftArm : rig.rightArm).foreLength);
                }
            }
            return;
        }
        if (a[2].equals("screencheck")) {
            seat = true;
            for (int kind = 0; kind < 2; kind++) {
                for (float sr : new float[] {1, 0}) {
                    StringBuilder text = new StringBuilder();
                    for (float t : new float[] {0F, 0.08F, 0.16F, 0.20F, 0.24F, 0.28F, 0.32F, 0.36F, 0.44F, 0.78F}) {
                        TitanRig.Input in = scene("idle", 0);
                        in.external = 0; in.blade = 1; in.swordSeconds = t; in.bladeKind = kind + 1; in.age = 50; in.startRest = sr;
                        gunRig.external = 0;
                        gunRig.animate(0, 0, 40, 0, false, -1);
                        rig.pose(in, gunRig);
                        float[] h = ndc(rig.swordMatrix.transformPosition(new Vector3f(0, 0.4F, 0))), e = ndc(rig.swordMatrix.transformPosition(new Vector3f(0, 5.2F, 0)));
                        text.append(String.format(java.util.Locale.ROOT, " t%.2f h(%+.1f,%+.1f) tip(%+.1f,%+.1f)", t, h[0], h[1], e[0], e[1]));
                    }
                    System.out.println((kind == 0 ? "R->L" : "L->R") + " startRest " + sr + ":" + text);
                }
            }
            return;
        }
        if (a[2].equals("meshside")) {
            // local +Z of the sword turned to the screen's left: where do the teeth show?
            swordOverride = new Matrix4f().translate(0, 4.6F, 3.0F).rotateY((float) Math.PI / 2);
            seat = true;
            W = 960; H = 540;
            System.out.println("local +Z points to world +X, which is the LEFT of the pilot's screen");
            sheet(rig, "idle", 0, new File(a[1], "meshside.png"));
            return;
        }
        if (a[2].equals("sidecheck")) {
            seat = true;
            for (int count = 1; count <= 2; count++) {
                for (float t : new float[] {0.20F, 0.24F, 0.28F}) {
                    TitanRig.Input in = scene("idle", 0);
                    in.external = 0; in.blade = 1; in.swordSeconds = t; in.bladeKind = count; in.age = 50; in.startRest = 1;
                    gunRig.external = 0;
                    gunRig.animate(0, 0, 40, 0, false, -1);
                    rig.pose(in, gunRig);
                    float[] sharp = ndc(rig.swordMatrix.transformPosition(new Vector3f(0, 2.6F, 0.3F))), back = ndc(rig.swordMatrix.transformPosition(new Vector3f(0, 2.6F, -0.3F)));
                    float[] tipA = ndc(rig.swordMatrix.transformPosition(new Vector3f(0, 5.0F, 0))), tipB = ndc(rig.swordMatrix.transformPosition(new Vector3f(0, 4.8F, 0)));
                    System.out.printf("count %d t %.2f: thin edge at screen x %+.2f, serrated back at %+.2f (thin edge is on the %s)%n", count, t, sharp[0], back[0], sharp[0] > back[0] ? "RIGHT" : "LEFT");
                }
            }
            return;
        }
        if (a[2].equals("edgetrace")) {
            int count = Integer.getInteger("count", 2);
            for (float t = 0.10F; t <= 0.40F; t += 0.02F) {
                Matrix4f m0 = SwordMove.at(t - 0.005F, true, 1, 0, count, 50, -1, 0, 1, 0), m1 = SwordMove.at(t + 0.005F, true, 1, 0, count, 50, -1, 0, 1, 0);
                Vector3f v = m1.transformPosition(new Vector3f(0, 3.5F, 0)).sub(m0.transformPosition(new Vector3f(0, 3.5F, 0)));
                Vector3f sharp = m1.transformDirection(new Vector3f(0, 0, 1)), flat = m1.transformDirection(new Vector3f(1, 0, 0));
                float[] h = ndc(m1.transformPosition(new Vector3f(0, 0.4F, 0)));
                System.out.printf("t %.2f speed %5.0f m/s  tipdir (%+.2f,%+.2f,%+.2f)  sharp (%+.2f,%+.2f,%+.2f) cos %+.2f  flat.cos %+.2f  hilt x %+.1f%n", t, v.length() / 0.01F, v.x / v.length(), v.y / v.length(), v.z / v.length(), sharp.x, sharp.y, sharp.z, sharp.dot(v.normalize()), flat.dot(v.normalize()), h[0]);
            }
            return;
        }
        if (a[2].equals("edgecheck")) {
            for (boolean seated : new boolean[] {true, false}) {
                for (int kind = 0; kind < 4; kind++) {
                    float worst = 1, tipSpeed = 0;
                    for (float t = SwordMove.B_SWING + 0.02F; t <= SwordMove.B_SWUNG + 0.02F; t += 0.005F) {
                        Matrix4f m0 = SwordMove.at(t - 0.005F, seated, 1, 0, kind + 1, 50), m1 = SwordMove.at(t + 0.005F, seated, 1, 0, kind + 1, 50);
                        Vector3f v = m1.transformPosition(new Vector3f(0, 3.5F, 0)).sub(m0.transformPosition(new Vector3f(0, 3.5F, 0)));
                        float speed = v.length() / 0.01F;
                        tipSpeed = Math.max(tipSpeed, speed);
                        if (speed > 12) worst = Math.min(worst, m1.transformDirection(new Vector3f(0, 0, 1)).dot(v.normalize()));
                    }
                    System.out.printf("%s kind %d: cutting edge leads, worst cos %.2f, fastest %.0f m/s%n", seated ? "seat" : "out ", kind, worst, tipSpeed);
                }
            }
            return;
        }
        if (a[2].equals("cutcost")) {
            for (int dir = 0; dir < 2; dir++) for (boolean seated : new boolean[] {false, true}) {
                seat = seated;
                java.util.Arrays.fill(CAT, 0);
                System.out.printf("dir %d seat %b cost %.0f%n", dir, seated, cutCost(rig, dir, seated));
                if (seated) { StringBuilder b = new StringBuilder("   by term:"); for (int i = 0; i < CAT.length; i++) b.append(String.format(" %s %.0f", CATN[i], CAT[i])); System.out.println(b); }
            }
            return;
        }
        if (a[2].equals("tunerest")) {
            tuneRest(rig);
            return;
        }
        if (a[2].equals("tunestance")) {
            tuneStance(rig);
            return;
        }
        if (a[2].equals("tuneblock")) {
            tuneBlock(rig);
            return;
        }
        if (a[2].equals("tunecut")) {
            tuneCuts(rig);
            return;
        }
        if (a[2].equals("neutralscan")) {
            seat = true;
            float bestL = 1e9F, bestR = 1e9F, nl = 0, nr = 0;
            for (int n = 120; n <= 120; n += 10) {
                
                float worstL = 0, worstR = 0, rateL = 0, rateR = 0;
                for (int kind = 0; kind < 4; kind++) {
                    org.joml.Quaternionf[] prev = new org.joml.Quaternionf[2];
                    for (float t = -0.02F; t <= 0.78F; t += 0.01F) {
                        TitanRig.Input in = scene("idle", 0);
                        in.external = 0; in.blade = 1; in.swordSeconds = t < 0 ? -1 : t; in.bladeKind = kind + 1; in.age = 50;
                        gunRig.external = 0; gunRig.animate(0, 0, 40, 0, false, -1);
                        rig.pose(in, gunRig);
                        worstL = Math.max(worstL, Math.abs((float) Math.toDegrees(rig.leftArm.twist)));
                        worstR = Math.max(worstR, Math.abs((float) Math.toDegrees(rig.rightArm.twist)));
                        int[] el = {titan.nodeByName.get("def_l_elbow"), titan.nodeByName.get("def_r_elbow")};
                        for (int j = 0; j < 2; j++) {
                            org.joml.Quaternionf q = rig.globals[el[j]].getNormalizedRotation(new org.joml.Quaternionf());
                            if (prev[j] != null) { float r = (float) Math.toDegrees(2 * Math.acos(Math.min(1, Math.abs(q.dot(prev[j]))))); if (j == 0 && kind == 0 && t > 0.09F && t < 0.24F) System.out.printf("     k0 t=%.2f elbowL %.0f twistL %.0f bend-ish%n", t, r, Math.toDegrees(rig.leftArm.twist));
                            if (j == 0) { if (r > rateL) { rateL = r; System.out.printf("   left elbow peak kind %d t=%.2f%n", kind, t); } } else rateR = Math.max(rateR, r); }
                            prev[j] = q;
                        }
                    }
                }
                System.out.printf("neutral %4d: worst twist L %3.0f R %3.0f, fastest elbow L %3.0f R %3.0f%n", n, worstL, worstR, rateL, rateR);
            }
            return;
        }
        if (a[2].equals("rollscan")) {
            for (int hand = 0; hand < 2; hand++) {
                float best = 1e9F, bestRoll = 0;
                for (int roll = 0; roll < 360; roll += 10) {
                    if (hand == 1) TitanRig.rollRight = roll; else TitanRig.rollLeft = roll;
                    float worst = 0;
                    for (boolean seated : new boolean[] {true, false}) {
                        seat = seated;
                        for (int[] pose : new int[][] {{0, 0, -1}, {1, 0, -1}, {0, 1, -1}, {1, 0, 10}, {1, 0, 20}, {1, 0, 30}, {1, 0, 45}, {2, 0, 10}, {2, 0, 20}, {2, 0, 30}, {2, 0, 45}}) {
                            TitanRig.Input in = scene("idle", 0);
                            in.external = seated ? 0 : 1; in.blade = 1; in.guard = pose[1]; in.swordSeconds = pose[2] < 0 ? -1 : pose[2] / 100F; in.bladeKind = pose[0]; in.age = 50;
                            gunRig.external = in.external;
                            gunRig.animate(0, 0, 40, 0, false, -1);
                            rig.pose(in, gunRig);
                            String n = hand == 1 ? "r" : "l";
                            int wrist = titan.nodeByName.get("def_" + n + "_wrist"), elbow = titan.nodeByName.get("def_" + n + "_elbow");
                            Vector3f fore = rig.at(wrist).sub(rig.at(elbow)).normalize();
                            Vector3f hd = rig.globals[wrist].getNormalizedRotation(new org.joml.Quaternionf()).transform(new Vector3f(1, 0, 0));
                            float bend = (float) Math.toDegrees(Math.acos(Math.clamp(fore.dot(hd), -1F, 1F)));
                            Vector3f target = rig.swordMatrix.transformPosition(new Vector3f(hand == 1 ? TitanRig.hiltHandAt() : TitanRig.hiltLeftAt()));
                            float miss = rig.at(wrist).distance(target);
                            worst = Math.max(worst, bend + miss * 200);
                        }
                    }
                    if (worst < best) { best = worst; bestRoll = roll; }
                }
                System.out.printf("%s hand: best roll %.0f deg, worst bend there %.0f%n", hand == 1 ? "right" : "left", bestRoll, best);
            }
            return;
        }
        if (a[2].equals("bladecheck")) {
            bladeCheck(rig);
            return;
        }
        if (a[2].equals("measure")) {
            seat = !(a.length > 3);
            measure(rig);
            return;
        }
        for (int i = 2; i < a.length; i++) {
            String[] q = a[i].split(":");
            gunView = null;
            if (q[0].startsWith("at@")) { // at@ex,ey,ez,lx,ly,lz,fov@scene@from@to@name: a camera in torso-rest model space
                String[] g = a[i].split("@");
                String[] c = g[1].split(",");
                worldView = new float[7];
                for (int k = 0; k < 7; k++) worldView[k] = Float.parseFloat(c[k]);
                W = 640; H = 460; seat = false;
                from = Float.parseFloat(g[3]); to = Float.parseFloat(g[4]);
                sheet(rig, g[2], 0, new File(a[1], g[5] + ".png"));
                worldView = null;
                continue;
            }
            if (q[0].startsWith("gun@")) { // gun@ex,ey,ez,lx,ly,lz,fov@t0@t1 (seconds of the reload; -1 = not reloading)
                String[] g = a[i].split("@");
                String[] c = g[1].split(",");
                gunView = new float[7];
                for (int k = 0; k < 7; k++) gunView[k] = Float.parseFloat(c[k]);
                W = 640; H = 460; seat = true;
                from = Float.parseFloat(g[2]); to = Float.parseFloat(g[3]);
                sheet(rig, from < 0 ? "idle" : "reload", 0, new File(a[1], g[4] + ".png"));
                continue;
            }
            seat = q[0].startsWith("seat");
            if (seat) { W = 960; H = Integer.getInteger("sh", 600); q[0] = q[0].substring(4); }
            float f0 = 0.15F, t0 = 2.6F;
            if ((q[0].startsWith("reload") || q[0].startsWith("sword") || q[0].startsWith("blade")) && q.length > 2 && seat) { from = Float.parseFloat(q[1]); to = Float.parseFloat(q[2]); q = new String[] {q[0]}; f0 = from; t0 = to; }
            if (!seat && q[0].equals("sword")) { f0 = 0.05F; t0 = 0.75F; }
            if (q[0].startsWith("blade")) { f0 = 0.0F; t0 = 0.78F; }
            from = f0; to = t0;
            if (!seat) { W = 420; H = 460; }
            fov = q.length > 2 ? Float.parseFloat(q[2]) : 37;
            lookY = q.length > 3 ? Float.parseFloat(q[3]) : 3.95F;
            sheet(rig, q[0], q.length > 1 ? Float.parseFloat(q[1]) : 90, new File(a[1], a[i].replace(':', '_') + ".png"));
        }
    }

    /** The gun alone, square on from left, right and below, with a 10 cm grid in gun space. */
    static void plan(File out) throws Exception {
        W = 1000; H = 420; gunView = null; seat = false;
        gunRig.animate(0, 0, 40, 0, false, -1);
        BufferedImage img = new BufferedImage(W, H * 3, BufferedImage.TYPE_INT_RGB);
        for (int v = 0; v < 3; v++) {
            depth = new float[W * SS * H * SS]; color = new int[W * SS * H * SS];
            java.util.Arrays.fill(depth, Float.POSITIVE_INFINITY); java.util.Arrays.fill(color, 0x9FB6D0);
            // orthographic look: a very long lens. x of the picture is z of the gun: -1.3 .. 3.5
            float cz = 1.1F, half = 1.0F;
            Vector3f eye = v == 0 ? new Vector3f(60, 0.05F, cz) : v == 1 ? new Vector3f(-60, 0.05F, cz) : new Vector3f(0, -60, cz);
            Vector3f at = v == 2 ? new Vector3f(0, 0, cz) : new Vector3f(0, 0.05F, cz);
            Matrix4f cam = new Matrix4f().perspective((float) (2 * Math.atan(half / 60)), (float) W / H, 40, 80).lookAt(eye, at, v == 2 ? new Vector3f(1, 0, 0) : new Vector3f(0, 1, 0));
            mesh(cam, gun, gunRig.joints, new Matrix4f(), gt, gs);
            int[] px = new int[W * H];
            for (int y = 0; y < H; y++) for (int x = 0; x < W; x++) px[y * W + x] = color[y * SS * W * SS + x * SS];
            img.getRaster().setDataElements(0, v * H, W, H, px);
            java.awt.Graphics2D g = img.createGraphics();
            g.setFont(new java.awt.Font("SansSerif", 0, 11));
            for (int i = -14; i <= 36; i++) {
                float z = i / 10F, sx = W / 2F + (v == 0 ? -1 : v == 1 ? 1 : 1) * (z - cz) / half * H / 2F * (v == 2 ? -1 : 1);
                if (v == 2) sx = W / 2F - (z - cz) / half * H / 2F;
                g.setColor(i % 5 == 0 ? new java.awt.Color(255, 60, 60, 170) : new java.awt.Color(255, 255, 255, 45));
                g.drawLine((int) sx, v * H, (int) sx, v * H + H);
                if (i % 5 == 0) { g.setColor(java.awt.Color.RED); g.drawString("z" + z, (int) sx + 2, v * H + 12); }
            }
            for (int i = -10; i <= 10; i++) {
                float y = i / 10F, c = v == 2 ? 0 : 0.05F, sy = v * H + H / 2F - (y - c) / half * H / 2F;
                g.setColor(i % 5 == 0 ? new java.awt.Color(255, 60, 60, 170) : new java.awt.Color(255, 255, 255, 45));
                g.drawLine(0, (int) sy, W, (int) sy);
                if (i % 5 == 0) { g.setColor(java.awt.Color.RED); g.drawString((v == 2 ? "x" : "y") + y, 2, (int) sy - 2); }
            }
        }
        ImageIO.write(img, "png", out);
    }

    static final String[] FINGER = {"Index", "Mid", "Ring", "Thumb"};
    static final float FLESH = 0.075F;

    static float[] triangles; // gun surface at rest, gun space

    static float surface(Vector3f p) {
        if (triangles == null) {
            gunRig.animate(0, 0, 40, 0, false, -1);
            GltfModel gun = swordField ? sword : RigPreview.gun;
            Matrix4f[] joints = swordField ? swordJoints : gunRig.joints;
            java.util.ArrayList<float[]> parts = new java.util.ArrayList<>();
            int n = 0;
            for (int root : gun.rootNodes) {
                int mesh = gun.nodes.get(root).mesh;
                if (mesh < 0) continue;
                for (GltfModel.Primitive g : gun.meshes.get(mesh).primitives) {
                    float[] t = new float[g.indices.length * 3];
                    for (int i = 0; i < g.indices.length; i++) {
                        Vector3f v = Pose.skinPosition(g, g.indices[i], joints, new Vector3f());
                        t[i * 3] = v.x; t[i * 3 + 1] = v.y; t[i * 3 + 2] = v.z;
                    }
                    parts.add(t);
                    n += t.length;
                }
            }
            triangles = new float[n];
            int at = 0;
            for (float[] t : parts) { System.arraycopy(t, 0, triangles, at, t.length); at += t.length; }
        }
        float best = 9;
        for (int i = 0; i < triangles.length; i += 9) {
            float[] t = triangles;
            float lx = Math.min(t[i], Math.min(t[i + 3], t[i + 6])) - best, hx = Math.max(t[i], Math.max(t[i + 3], t[i + 6])) + best;
            if (p.x < lx || p.x > hx) continue;
            float lz = Math.min(t[i + 2], Math.min(t[i + 5], t[i + 8])) - best, hz = Math.max(t[i + 2], Math.max(t[i + 5], t[i + 8])) + best;
            if (p.z < lz || p.z > hz) continue;
            Vector3f q = new Vector3f();
            org.joml.Intersectionf.findClosestPointOnTriangle(t[i], t[i + 1], t[i + 2], t[i + 3], t[i + 4], t[i + 5], t[i + 6], t[i + 7], t[i + 8], p.x, p.y, p.z, q);
            best = Math.min(best, q.distance(p));
        }
        return best;
    }

    // ---- signed distance to the gun on a grid; negative inside
    static final float CELL = 0.025F;
    static final float[] LOW = {-0.75F, -1.15F, -1.6F};
    static final int[] N = {82, 92, 200};
    static float[] field;
    static boolean swordField;

    static void buildField() throws Exception {
        java.nio.file.Path cache = Path.of(System.getProperty("java.io.tmpdir"), swordField ? "sword.sdf" : "xo16.sdf");
        int total = N[0] * N[1] * N[2];
        field = new float[total];
        if (Files.exists(cache) && Files.size(cache) == total * 4L) {
            java.nio.ByteBuffer.wrap(Files.readAllBytes(cache)).asFloatBuffer().get(field);
            return;
        }
        surface(new Vector3f());
        java.util.stream.IntStream.range(0, total).parallel().forEach(i -> field[i] = surface(new Vector3f(
                LOW[0] + (i % N[0]) * CELL, LOW[1] + (i / N[0] % N[1]) * CELL, LOW[2] + (i / N[0] / N[1]) * CELL)));
        // whatever cannot be reached from outside without crossing the surface is inside
        boolean[] open = new boolean[total];
        java.util.ArrayDeque<Integer> queue = new java.util.ArrayDeque<>();
        queue.add(0); open[0] = true;
        int[] step = {1, -1, N[0], -N[0], N[0] * N[1], -N[0] * N[1]};
        while (!queue.isEmpty()) {
            int c = queue.poll(), x = c % N[0];
            for (int d = 0; d < 6; d++) {
                int n = c + step[d];
                if (n < 0 || n >= total || open[n] || d == 0 && x == N[0] - 1 || d == 1 && x == 0 || field[n] < CELL * 0.72F) continue;
                open[n] = true;
                queue.add(n);
            }
        }
        // cells hugging the surface from outside belong outside
        for (int c = 0; c < total; c++) {
            if (open[c]) continue;
            boolean edge = false;
            if (field[c] < CELL * 0.72F) for (int st : step) edge |= c + st >= 0 && c + st < total && open[c + st];
            if (!edge) field[c] = -field[c];
        }
        java.nio.ByteBuffer b = java.nio.ByteBuffer.allocate(total * 4);
        b.asFloatBuffer().put(field);
        Files.write(cache, b.array());
    }

    static float sdf(Vector3f p) {
        float x = (p.x - LOW[0]) / CELL, y = (p.y - LOW[1]) / CELL, z = (p.z - LOW[2]) / CELL;
        int i = (int) x, j = (int) y, k = (int) z;
        if (x < 0 || y < 0 || z < 0 || i >= N[0] - 1 || j >= N[1] - 1 || k >= N[2] - 1) return 1;
        x -= i; y -= j; z -= k;
        int c = i + N[0] * (j + N[1] * k), ny = N[0], nz = N[0] * N[1];
        float a = (field[c] * (1 - x) + field[c + 1] * x) * (1 - y) + (field[c + ny] * (1 - x) + field[c + ny + 1] * x) * y;
        float b = (field[c + nz] * (1 - x) + field[c + nz + 1] * x) * (1 - y) + (field[c + nz + ny] * (1 - x) + field[c + nz + ny + 1] * x) * y;
        return a * (1 - z) + b * z;
    }

    static Matrix4f local(String node, float degrees) {
        int n = titan.nodeByName.get(node);
        TitanRig r = fitting;
        return new Matrix4f().translationRotateScale(r.idlePose.translation[n],
                new org.joml.Quaternionf(r.idlePose.rotation[n]).rotateZ((float) Math.toRadians(degrees)), r.idlePose.scale[n]);
    }

    static TitanRig fitting;
    static Matrix4f[][] knuckle = new Matrix4f[2][15];

    /** Joints of one finger and its tip, in gun space. */
    static void finger(Matrix4f hand, int side, int f, float[] curl, int at, Vector3f[] p) {
        Matrix4f m = new Matrix4f(hand);
        if (f == 2) m.mul(knuckle[side][12]);
        for (int j = 0; j < 3; j++) {
            m.mul(knuckle[side][f * 3 + j]).rotateZ((float) Math.toRadians((f == 3 ? 1 : -1) * curl[at + j]));
            m.getTranslation(p[j]);
        }
        m.transformPosition(p[3].set(0.19F, 0, 0));
    }

    static float gap(Matrix4f hand, int side, int f, int from, float[] curl, int at, Vector3f[] p, Vector3f q) {
        finger(hand, side, f, curl, at, p);
        float best = 9;
        for (int j = from; j < 3; j++) for (float t = 0.2F; t <= 1; t += 0.2F) best = Math.min(best, sdf(p[j].lerp(p[j + 1], t, q)));
        return best;
    }

    static final float[] MOST = {80, 100, 75}, MOST_THUMB = {50, 50, 45};

    /** Closes the fingers until each knuckle is stopped by the gun. Returns how good a hold it is (higher is better). */
    static float close(Matrix4f hand, int side, float[] curls, Vector3f trigger) {
        Vector3f[] p = {new Vector3f(), new Vector3f(), new Vector3f(), new Vector3f()};
        Vector3f q = new Vector3f();
        float score = 0;
        float back = side == 0 ? -1 : 1; // the palm looks along -Y on the left hand, +Y on the right
        // palm: rests on the surface, a palm's thickness away, never sunk in
        float rest = 0;
        for (float x = 0.12F; x <= 0.73F; x += 0.12F) for (float z = -0.24F; z <= 0.25F; z += 0.12F) {
            float d = sdf(hand.transformPosition(q.set(x, 0, z)));
            if (d < 0.11F) score -= (0.11F - d) * 30;
            rest += Math.max(0, 1 - Math.abs(d - 0.13F) / 0.10F);
        }
        score += rest * 0.25F;
        for (float x = -0.35F; x <= 0; x += 0.1F) { // cuff and wrist stay clear
            float d = sdf(hand.transformPosition(q.set(x, 0, 0)));
            if (d < 0.24F) score -= (0.24F - d) * 12;
        }
        for (int f = 0; f < 4; f++) {
            int at = f * 3;
            curls[at] = curls[at + 1] = curls[at + 2] = 0;
            float start = gap(hand, side, f, 0, curls, at, p, q);
            if (start < FLESH) score -= (FLESH - start) * 40;
            if (f == 0 && trigger != null) {
                float best = -99;
                float[] c = new float[3], keep = new float[3];
                for (c[0] = 0; c[0] <= 60; c[0] += 6) for (c[1] = 0; c[1] <= 90; c[1] += 6) for (c[2] = 0; c[2] <= 50; c[2] += 10) {
                    float g = gap(hand, side, 0, 0, c, 0, p, q);
                    float v = -p[3].distance(trigger) * 8 - Math.max(0, FLESH * 0.8F - g) * 30;
                    if (v > best) { best = v; System.arraycopy(c, 0, keep, 0, 3); }
                }
                System.arraycopy(keep, 0, curls, 0, 3);
                score += best;
                continue;
            }
            int touching = 0;
            for (int k = 0; k < 3; k++) {
                float max = f == 3 ? MOST_THUMB[k] : MOST[k];
                while (curls[at + k] < max && gap(hand, side, f, k, curls, at, p, q) > FLESH) curls[at + k] += 2;
            }
            for (int k = 0; k < 3; k++) {
                float g = 9;
                finger(hand, side, f, curls, at, p);
                for (float t = 0.2F; t <= 1; t += 0.2F) g = Math.min(g, sdf(p[k].lerp(p[k + 1], t, q)));
                if (g < FLESH + 0.04F) touching++;
                if (g < FLESH - 0.03F) score -= 1.2F;
            }
            score += touching * (f == 3 ? 0.4F : 0.8F);
            float sum = curls[at] + curls[at + 1] + curls[at + 2];
            if (f < 3) score += Math.min(sum, 130) / 130; // a wrap holds better than a flat touch
            if (curls[at + 1] < 8 && curls[at + 2] > 50) score -= 0.6F; // no hooked last joint on a straight finger
        }
        // neighbouring fingers close alike
        for (int k = 0; k < 3; k++) score -= Math.abs(curls[3 + k] - curls[6 + k]) * 0.008F;
        return score;
    }

    /** Settles a hand near a starting guess and prints it ready to paste. fingers and out-of-the-back are gun-space directions. */
    static void settle(String name, int side, Vector3f wrist, Vector3f fingers, Vector3f back, float roam, float tilt, Vector3f trigger) {
        org.joml.Quaternionf guess = frameOf(fingers, back, side);
        java.util.Random random = new java.util.Random(7);
        int chains = 12;
        Object[] best = java.util.stream.IntStream.range(0, chains).parallel().mapToObj(c -> {
            java.util.Random r = new java.util.Random(100 + c);
            Vector3f w = new Vector3f(wrist);
            org.joml.Quaternionf q = new org.joml.Quaternionf(guess);
            float[] curls = new float[12];
            float score = close(new Matrix4f().translationRotate(w, q), side, curls, trigger) ;
            float[] keep = curls.clone();
            for (int i = 0; i < 1500; i++) {
                float s = (float) Math.pow(1 - i / 1500.0, 1.5) + 0.03F;
                Vector3f w2 = new Vector3f(w).add((float) r.nextGaussian() * roam * 0.35F * s, (float) r.nextGaussian() * roam * 0.35F * s, (float) r.nextGaussian() * roam * 0.35F * s);
                org.joml.Quaternionf q2 = new org.joml.Quaternionf().rotationXYZ((float) r.nextGaussian() * tilt * 0.3F * s, (float) r.nextGaussian() * tilt * 0.3F * s, (float) r.nextGaussian() * tilt * 0.3F * s).mul(q);
                float turned = 2 * (float) Math.acos(Math.min(1, Math.abs(q2.dot(guess))));
                float v = close(new Matrix4f().translationRotate(w2, q2), side, curls, trigger)
                        - Math.max(0, w2.distance(wrist) - roam) * 40 - w2.distance(wrist) * 1.0F - Math.max(0, turned - tilt) * 40 - turned * 1.0F;
                if (v > score) { score = v; w = w2; q = q2; keep = curls.clone(); }
            }
            return new Object[] {score, w, q, keep};
        }).max(java.util.Comparator.comparing(o -> (Float) o[0])).get();
        Vector3f w = (Vector3f) best[1];
        org.joml.Quaternionf q = (org.joml.Quaternionf) best[2];
        float[] k = (float[]) best[3];
        StringBuilder text = new StringBuilder(String.format("%s score %.2f: new Vector3f(%.3fF, %.3fF, %.3fF), new Quaternionf(%.4fF, %.4fF, %.4fF, %.4fF), {", name, (Float) best[0], w.x, w.y, w.z, q.x, q.y, q.z, q.w));
        for (float c : k) text.append(String.format("%.0f, ", c));
        text.append("} gaps");
        Vector3f[] p = {new Vector3f(), new Vector3f(), new Vector3f(), new Vector3f()};
        for (int f = 0; f < 4; f++) text.append(String.format(" %.3f", gap(new Matrix4f().translationRotate(w, q), side, f, 0, k, f * 3, p, new Vector3f())));
        System.out.println(text);
    }

    static org.joml.Quaternionf frameOf(Vector3f fingers, Vector3f back, int side) {
        Vector3f x = new Vector3f(fingers).normalize();
        Vector3f y = new Vector3f(back).mul(side == 0 ? 1 : -1);
        y.fma(-y.dot(x), x).normalize();
        return new org.joml.Quaternionf().setFromNormalized(new org.joml.Matrix3f(x, y, new Vector3f(x).cross(y)));
    }

    static String only = System.getProperty("only");

    static void fit(TitanRig rig) throws Exception {
        fitting = rig;
        for (int side = 0; side < 2; side++) {
            String n = "def_" + (side == 0 ? "l" : "r") + "_fin";
            for (int f = 0; f < 4; f++) for (int j = 0; j < 3; j++) knuckle[side][f * 3 + j] = local(n + FINGER[f] + (char) ('A' + j), 0);
            knuckle[side][12] = local(n + "RingCarpal", 0);
        }
        if ("twohand".equals(only)) {
            swordField = true;
            buildField();
            float[][] guesses = { // fingers xyz, back xyz
                    {0, 0, 1, -1, 0, 0}, {0, 0, -1, -1, 0, 0}, {0, 0, 1, 1, 0, 0}, {0, 0, -1, 1, 0, 0},
                    {1, 0, 0, 0, 0, 1}, {1, 0, 0, 0, 0, -1}, {-1, 0, 0, 0, 0, 1}, {-1, 0, 0, 0, 0, -1}};
            for (int side = 1; side >= 0; side--) {
                float y = side == 1 ? 0.50F : 0.17F;
                for (int g = 0; g < guesses.length; g++) {
                    float[] c = guesses[g];
                    Vector3f at = new Vector3f(0, y, -0.03F).sub(c[0] * 0.5F, 0, c[2] * 0.5F);
                    settle((side == 1 ? "RIGHT" : "LEFT") + g, side, at, new Vector3f(c[0], c[1], c[2]), new Vector3f(c[3], c[4], c[5]), 0.06F, 0.5F, null);
                }
            }
            return;
        }
        if ("hilt".equals(only)) {
            swordField = true;
            buildField();
            settle("HILT", 1, new Vector3f(-0.22F, -0.52F, -0.52F), new Vector3f(0, 0, 1), new Vector3f(-1, 0, 0), 0.25F, 0.4F, null);
            return;
        }
        long t = System.nanoTime();
        buildField();
        System.out.printf("field %.1fs, inside receiver %.2f, open air %.2f%n", (System.nanoTime() - t) / 1e9, sdf(new Vector3f(0, 0.4F, 0)), sdf(new Vector3f(0, -0.1F, 0.6F)));
        if (only != null) {
            settle("CRADLE", 0, new Vector3f(0.95F, -0.74F, 1.02F), new Vector3f(-0.93F, -0.12F, 0.30F), new Vector3f(-0.12F, -0.98F, -0.05F), 0.22F, 0.45F, null);
            return;
        }
        settle("RIGHT", 1, new Vector3f(-0.32F, 0.02F, -0.44F), new Vector3f(0.05F, -0.38F, 0.92F), new Vector3f(-1, 0, 0), 0.22F, 0.5F, new Vector3f(-0.02F, -0.03F, 0.53F));
        settle("SUPPORT", 0, new Vector3f(0.62F, -0.24F, 2.55F), new Vector3f(-1, 0.05F, 0.05F), new Vector3f(0, -1, 0), 0.25F, 0.5F, null);
        settle("ON_DRUM", 0, new Vector3f(0.98F, -0.86F, 1.50F), new Vector3f(-0.96F, 0.02F, 0.20F), new Vector3f(0.10F, -0.98F, 0.1F), 0.25F, 0.5F, null);
        settle("ON_LEVER", 0, new Vector3f(0.36F, -0.08F, -0.78F), new Vector3f(-0.05F, 0.98F, 0.12F), new Vector3f(1, 0.05F, 0), 0.25F, 0.5F, null);
        settle("CRADLE", 0, new Vector3f(0.95F, -0.74F, 1.02F), new Vector3f(-0.93F, -0.12F, 0.30F), new Vector3f(-0.12F, -0.98F, -0.05F), 0.22F, 0.45F, null);
        settle("FRONT_LEVER", 0, new Vector3f(0.40F, 0.05F, 0.80F), new Vector3f(-0.05F, 0.98F, 0.12F), new Vector3f(1, 0.05F, 0), 0.25F, 0.5F, null);
    }

    /** Cost of one table of cuts: wrists bent too far, hands off the hilt, the blade not where the stroke wants it. */
    static float cutCost(TitanRig rig, int dir, boolean seated) {
        // one cut after another from the side it rests on, and the first one from the middle
        return cutCost(rig, dir, seated, 1) + 0.5F * cutCost(rig, dir, seated, 0);
    }

    // ---- the pilot's screen: the cabin camera of the preview, 70 degrees high, 16:9
    static final float TAN_Y = (float) Math.tan(Math.toRadians(35)), TAN_X = TAN_Y * 16F / 9F;

    /** Normalised screen position of a model-space point seen from the pilot's seat: x right, y up, the screen is -1..1. */
    static float[] ndc(Vector3f p) {
        float zc = Math.max(0.05F, p.z - 0.18F);
        return new float[] {-p.x / (zc * TAN_X), (p.y - 6.72F) / (zc * TAN_Y)};
    }

    static final double[] CAT = new double[8];
    static final String[] CATN = {"drift", "rate", "edge", "offscreen", "length+lead", "edgeScreen", "monotone", "bend/twist/hand"};

    static float cutCost(TitanRig rig, int dir, boolean seated, float startRest) {
        float cost = 0;
        String[] joints = {"def_l_elbow", "def_l_wrist", "def_r_elbow", "def_r_wrist", "def_l_shoulder", "def_r_shoulder"};
        float dt = 0.015F;
        // the screen moves left for a cut from the right (dir 0) and right for one from the left
        float travel = dir == 0 ? -1 : 1;
        for (int kind = dir; kind < 4; kind += 2) {
            org.joml.Quaternionf[] prev = new org.joml.Quaternionf[joints.length];
            float[] lastTip = null;
            for (float t = 0; t <= 0.78F; t += dt) {
                TitanRig.Input in = scene("idle", 0);
                in.external = seated ? 0 : 1; in.blade = 1; in.swordSeconds = t; in.bladeKind = kind + 1; in.age = 50; in.startRest = startRest;
                gunRig.external = in.external;
                gunRig.animate(0, 0, 40, 0, false, -1);
                rig.pose(in, gunRig);
                Matrix4f torso = new Matrix4f(rig.globals[rig.spine]).mul(rig.spineRest.invert(new Matrix4f()));
                Matrix4f key = new Matrix4f(torso).mul(SwordMove.at(t, seated, 1, 0, kind + 1, 50, -1, 0, startRest, 0));
                float drift = key.getTranslation(new Vector3f()).distance(rig.swordMatrix.getTranslation(new Vector3f()));
                float comfort = 1;
                if (seated) {
                    float vis = 0;
                    for (String wn : new String[] {"def_l_wrist", "def_r_wrist"}) {
                        float[] wp = ndc(rig.at(titan.nodeByName.get(wn)));
                        vis = Math.max(vis, Math.clamp(1 - (Math.max(Math.abs(wp[0]), Math.abs(wp[1])) - 1.0F) / 0.6F, 0F, 1F));
                    }
                    comfort = 0.04F + 0.96F * vis; // out of the pilot's sight the arms may do what the cut needs
                }
                cost += Math.pow(drift * 300, 2); CAT[0] += Math.pow(drift * 300, 2);
                for (int j = 0; j < joints.length; j++) {
                    org.joml.Quaternionf q = rig.globals[titan.nodeByName.get(joints[j])].getNormalizedRotation(new org.joml.Quaternionf());
                    if (prev[j] != null) {
                        float rate = (float) Math.toDegrees(2 * Math.acos(Math.min(1, Math.abs(q.dot(prev[j]))))) * 0.01F / dt;
                        cost += comfort * 2 * Math.pow(Math.max(0, rate - RATE), 2); CAT[1] += comfort * 2 * Math.pow(Math.max(0, rate - RATE), 2);
                    }
                    prev[j] = q;
                }
                // the edge must lead: through the cut the flat of the blade is never the face that moves forward, and it is the real cutting
                // edge, the straight thin side (-Z of the sword), that goes first. Weighted by how fast the blade is moving.
                if (t >= SwordMove.B_SWING + 0.02F && t <= SwordMove.B_SWUNG + 0.02F) {
                    for (float u = t; u < t + dt - 1e-4F; u += 0.0075F) {
                        Matrix4f a = SwordMove.at(u - 0.005F, seated, 1, 0, kind + 1, 50, -1, 0, startRest, 0), b = SwordMove.at(u + 0.005F, seated, 1, 0, kind + 1, 50, -1, 0, startRest, 0);
                        Vector3f v = b.transformPosition(new Vector3f(0, 3.5F, 0)).sub(a.transformPosition(new Vector3f(0, 3.5F, 0)));
                        float speed = v.length() / 0.01F, w = Math.clamp((speed - 6) / 20F, 0F, 1F);
                        if (w > 0) {
                            Vector3f lead = v.normalize();
                            double ec = w * (900 * Math.pow(b.transformDirection(new Vector3f(1, 0, 0)).dot(lead), 2)
                                    + 1500 * Math.pow(Math.max(0, 0.85F - b.transformDirection(new Vector3f(0, 0, 1)).dot(lead)), 2));
                            cost += ec; CAT[2] += ec;
                        }
                    }
                }
                if (seated) {
                    // what the pilot sees: the cut starts off the screen on one side, crosses it with the tip ahead of the hands and the edge
                    // forward, and ends off the screen on the other side
                    Vector3f hilt = rig.swordMatrix.transformPosition(new Vector3f(0, 0.4F, 0)), tip = rig.swordMatrix.transformPosition(new Vector3f(0, 5.2F, 0));
                    float[] h = ndc(hilt), e = ndc(tip);
                    if (t >= SwordMove.B_SWING - 0.02F && t <= SwordMove.B_SWING + 0.01F) {
                        cost += 900 * Math.pow(Math.max(0, 1.15F - (-travel) * h[0]), 2); CAT[3] += 900 * Math.pow(Math.max(0, 1.15F - (-travel) * h[0]), 2);
                    }
                    if (t >= SwordMove.B_SWUNG + 0.02F && t <= SwordMove.B_SWUNG + 0.08F) {
                        cost += 900 * Math.pow(Math.max(0, 1.15F - travel * h[0]), 2); CAT[3] += 900 * Math.pow(Math.max(0, 1.15F - travel * h[0]), 2);
                    }
                    if (t >= SwordMove.B_STRIKE - 0.03F && t <= SwordMove.B_STRIKE + 0.04F) {
                        float len = (float) Math.hypot((e[0] - h[0]) * 16 / 9F, e[1] - h[1]);
                        cost += 700 * Math.pow(Math.max(0, 0.9F - len), 2);
                        cost += 700 * Math.pow(Math.max(0, 0.25F - travel * (e[0] - h[0])), 2);
                        CAT[4] += 700 * Math.pow(Math.max(0, 0.9F - len), 2) + 700 * Math.pow(Math.max(0, 0.25F - travel * (e[0] - h[0])), 2);
                        Vector3f edge = rig.swordMatrix.transformDirection(new Vector3f(0, 0, 1));
                        float[] mid = ndc(rig.swordMatrix.transformPosition(new Vector3f(0, 2.6F, 0)));
                        float[] along = ndc(rig.swordMatrix.transformPosition(new Vector3f(0, 2.6F, 0).fma(0.5F, new Vector3f(edge))));
                        float edgeScreen = (along[0] - mid[0]) * 16 / 9F;
                        cost += 400 * Math.pow(Math.max(0, 0.04F - travel * edgeScreen) * 10, 2); CAT[5] += 400 * Math.pow(Math.max(0, 0.04F - travel * edgeScreen) * 10, 2);
                    }
                    if (lastTip != null && t >= SwordMove.B_SWING + 0.02F && t <= SwordMove.B_SWUNG) {
                        cost += 500 * Math.pow(Math.max(0, -travel * (e[0] - lastTip[0])) * 3, 2); CAT[6] += 500 * Math.pow(Math.max(0, -travel * (e[0] - lastTip[0])) * 3, 2);
                    }
                    lastTip = e;
                }
                for (int side = 0; side < 2; side++) {
                    String n = side == 0 ? "l" : "r";
                    int wrist = titan.nodeByName.get("def_" + n + "_wrist"), elbow = titan.nodeByName.get("def_" + n + "_elbow");
                    Vector3f target = rig.swordMatrix.transformPosition(new Vector3f(side == 0 ? TitanRig.hiltLeftAt(SwordMove.swap(in.swordSeconds, in.bladeKind)) : TitanRig.hiltHandAt(SwordMove.swap(in.swordSeconds, in.bladeKind))));
                    cost += Math.pow(rig.at(wrist).distance(target) * 300, 2);
                    Vector3f fore = rig.at(wrist).sub(rig.at(elbow)).normalize();
                    Vector3f hand = rig.globals[wrist].getNormalizedRotation(new org.joml.Quaternionf()).transform(new Vector3f(1, 0, 0));
                    float bend = (float) Math.toDegrees(Math.acos(Math.clamp(fore.dot(hand), -1F, 1F)));
                    cost += comfort * 1.5 * Math.pow(Math.max(0, bend - BEND), 2); CAT[7] += comfort * 1.5 * Math.pow(Math.max(0, bend - BEND), 2);
                    float twist = Math.abs((float) Math.toDegrees((side == 0 ? rig.leftArm : rig.rightArm).twist));
                    if (seated) cost += comfort * Math.pow(Math.max(0, twist - 130), 2);
                }
            }
        }
        return cost;
    }

    static final int ITERS = Integer.getInteger("iters", 7000);
    static final float RATE = Float.parseFloat(System.getProperty("rate", "30")), BEND = Float.parseFloat(System.getProperty("bend", "70"));

    /** Total of the cut costs of the designed tables and the guards, for the two grip rolls. */
    static float gripCost(TitanRig rig) {
        float cost = 0;
        for (boolean seated : new boolean[] {true, false}) {
            seat = seated;
            for (int dir = 0; dir < 2; dir++) cost += cutCost(rig, dir, seated);
            for (int[] pose : new int[][] {{0, 0}, {1, 0}, {0, 1}}) {
                TitanRig.Input in = scene("idle", 0);
                in.external = seated ? 0 : 1; in.blade = 1; in.guard = pose[1]; in.swordSeconds = -1; in.bladeKind = pose[0]; in.age = 50;
                gunRig.external = in.external;
                gunRig.animate(0, 0, 40, 0, false, -1);
                rig.pose(in, gunRig);
                for (int side = 0; side < 2; side++) {
                    String n = side == 0 ? "l" : "r";
                    int wrist = titan.nodeByName.get("def_" + n + "_wrist"), elbow = titan.nodeByName.get("def_" + n + "_elbow");
                    Vector3f fore = rig.at(wrist).sub(rig.at(elbow)).normalize();
                    Vector3f hand = rig.globals[wrist].getNormalizedRotation(new org.joml.Quaternionf()).transform(new Vector3f(1, 0, 0));
                    float bend = (float) Math.toDegrees(Math.acos(Math.clamp(fore.dot(hand), -1F, 1F)));
                    cost += 6 * Math.pow(Math.max(0, bend - 40), 2);
                }
            }
        }
        return cost;
    }

    static void tuneCuts(TitanRig rig) {
        for (int round = 0; round < (Boolean.getBoolean("gripscan") ? 3 : 0); round++) {
            for (int hand = 0; hand < 2; hand++) {
                float best = Float.MAX_VALUE, bestRoll = 0;
                for (int roll = 0; roll < 360; roll += 10) {
                    if (hand == 1) TitanRig.rollRight = roll; else TitanRig.rollLeft = roll;
                    float cost = gripCost(rig);
                    if (cost < best) { best = cost; bestRoll = roll; }
                }
                if (hand == 1) TitanRig.rollRight = bestRoll; else TitanRig.rollLeft = bestRoll;
                System.out.printf("grip round %d: %s hand roll %.0f, cost %.0f%n", round, hand == 1 ? "right" : "left", bestRoll, best);
            }
        }
        java.util.Random random = new java.util.Random(Long.getLong("seed", 11));
        for (int index = 0; index < 4; index++) {
            if (Integer.getInteger("table", -1) >= 0 && index != Integer.getInteger("table", -1)) continue;
            boolean seated = index % 2 == 1;
            int dir = index / 2;
            // table index: (kind % 2) * 2 + seat, so direction 0 is tables 0, 1 and direction 1 is tables 2, 3
            int table = dir * 2 + (seated ? 1 : 0);
            seat = seated;
            seatedTable = seated;
            float[][] base = new float[SwordMove.TABLES[table].length][];
            for (int i = 0; i < base.length; i++) base[i] = SwordMove.TABLES[table][i].clone();
            float[][] best = new float[base.length][];
            for (int i = 0; i < base.length; i++) best[i] = base[i].clone();
            float[] scale = {0, 0.06F, 0.06F, 0.08F, 8, 5, 15};
            SwordMove.TABLES[table] = best;
            SwordMove.rebuild();
            float start = cutCost(rig, dir, seated), bestCost = start + reg(best, base);
            for (int iter = 0; iter < ITERS; iter++) {
                float[][] cand = new float[best.length][];
                for (int i = 0; i < best.length; i++) cand[i] = best[i].clone();
                int changes = 1 + random.nextInt(3);
                float temp = 1 - iter / (float) ITERS;
                for (int c = 0; c < changes; c++) {
                    int row = random.nextInt(cand.length), col = 1 + random.nextInt(6);
                    cand[row][col] += (float) random.nextGaussian() * scale[col] * (0.3F + temp);
                }
                SwordMove.TABLES[table] = cand;
                SwordMove.rebuild();
                float cost = cutCost(rig, dir, seated) + reg(cand, base);
                if (cost < bestCost) { bestCost = cost; best = cand; }
            }
            SwordMove.TABLES[table] = best;
            SwordMove.rebuild();
            System.out.printf("table %d (%s, %s): cost %.0f -> %.0f%n", table, dir == 0 ? "right to left" : "left to right", seated ? "seat" : "out", start, bestCost);
            StringBuilder text = new StringBuilder();
            for (float[] r : best) {
                text.append(String.format(java.util.Locale.ROOT, "{%.2fF, %.2fF, %.2fF, %.2fF, %.0fF, %.0fF, %.0fF}, ", r[0], r[1], r[2], r[3], r[4], r[5], r[6]));
            }
            System.out.println("TABLE" + table + " " + text);
        }
    }

    static float blockCost(TitanRig rig, boolean seated) {
        float cost = 0;
        seat = seated;
        for (int count = 0; count < 2; count++) {
            TitanRig.Input in = scene("idle", 0);
            in.external = seated ? 0 : 1; in.blade = 1; in.guard = 1; in.swordSeconds = -1; in.bladeKind = count; in.age = 50;
            gunRig.external = in.external;
            gunRig.animate(0, 0, 40, 0, false, -1);
            rig.pose(in, gunRig);
            Matrix4f torso = new Matrix4f(rig.globals[rig.spine]).mul(rig.spineRest.invert(new Matrix4f()));
            // the broad face of the blade, its x axis, must meet the blow: it points along the torso's forward
            Vector3f face = rig.swordMatrix.transformDirection(new Vector3f(1, 0, 0));
            Vector3f ahead = torso.transformDirection(new Vector3f(0, 0, 1));
            cost += 4000 * Math.pow(1 - Math.abs(face.dot(ahead)), 2);
            Vector3f blade = rig.swordMatrix.transformDirection(new Vector3f(0, 1, 0));
            Vector3f up = torso.transformDirection(new Vector3f(0, 1, 0));
            cost += 3000 * Math.pow(Math.max(0, 0.82F - blade.dot(up)), 2);
            for (int side = 0; side < 2; side++) {
                String n = side == 0 ? "l" : "r";
                int wrist = titan.nodeByName.get("def_" + n + "_wrist"), elbow = titan.nodeByName.get("def_" + n + "_elbow");
                float swap = SwordMove.swap(-1, count);
                Vector3f target = rig.swordMatrix.transformPosition(new Vector3f(side == 0 ? TitanRig.hiltLeftAt(swap) : TitanRig.hiltHandAt(swap)));
                cost += Math.pow(rig.at(wrist).distance(target) * 300, 2);
                Vector3f fore = rig.at(wrist).sub(rig.at(elbow)).normalize();
                Vector3f hand = rig.globals[wrist].getNormalizedRotation(new org.joml.Quaternionf()).transform(new Vector3f(1, 0, 0));
                float bend = (float) Math.toDegrees(Math.acos(Math.clamp(fore.dot(hand), -1F, 1F)));
                cost += 2 * Math.pow(Math.max(0, bend - 55), 2);
                float twist = Math.abs((float) Math.toDegrees((side == 0 ? rig.leftArm : rig.rightArm).twist));
                cost += Math.pow(Math.max(0, twist - 130), 2);
            }
        }
        return cost;
    }

    static float stanceCost(TitanRig rig, boolean seated, int side) {
        seat = seated;
        TitanRig.Input in = scene("idle", 0);
        in.external = seated ? 0 : 1; in.blade = 1; in.guard = 0; in.swordSeconds = -1; in.bladeKind = side; in.age = 50;
        gunRig.external = in.external;
        gunRig.animate(0, 0, 40, 0, false, -1);
        rig.pose(in, gunRig);
        float cost = 0;
        Matrix4f torso = new Matrix4f(rig.globals[rig.spine]).mul(rig.spineRest.invert(new Matrix4f()));
        Vector3f blade = rig.swordMatrix.transformDirection(new Vector3f(0, 1, 0)).normalize();
        Vector3f up = torso.transformDirection(new Vector3f(0, 1, 0)), ahead = torso.transformDirection(new Vector3f(0, 0, 1));
        float elev = (float) Math.toDegrees(Math.asin(Math.clamp(blade.dot(up), -1F, 1F)));
        cost += 4 * Math.pow(Math.max(0, Math.max(26 - elev, elev - 50)), 2);
        cost += 3000 * Math.pow(Math.max(0, 0.62F - blade.dot(ahead)), 2);
        Vector3f edge = rig.swordMatrix.transformDirection(new Vector3f(0, 0, 1)).normalize();
        cost += 1500 * Math.pow(Math.max(0, edge.dot(up) + 0.4F), 2);
        for (int hand = 0; hand < 2; hand++) {
            String n = hand == 0 ? "l" : "r";
            int wrist = titan.nodeByName.get("def_" + n + "_wrist"), elbow = titan.nodeByName.get("def_" + n + "_elbow");
            float swap = SwordMove.swap(-1, side);
            Vector3f target = rig.swordMatrix.transformPosition(new Vector3f(hand == 0 ? TitanRig.hiltLeftAt(swap) : TitanRig.hiltHandAt(swap)));
            cost += Math.pow(rig.at(wrist).distance(target) * 300, 2);
            Vector3f fore = rig.at(wrist).sub(rig.at(elbow)).normalize();
            Vector3f hd = rig.globals[wrist].getNormalizedRotation(new org.joml.Quaternionf()).transform(new Vector3f(1, 0, 0));
            float bend = (float) Math.toDegrees(Math.acos(Math.clamp(fore.dot(hd), -1F, 1F)));
            cost += 3 * Math.pow(Math.max(0, bend - 35), 2);
            float twist = Math.abs((float) Math.toDegrees((hand == 0 ? rig.leftArm : rig.rightArm).twist));
            cost += Math.pow(Math.max(0, twist - 90), 2);
        }
        return cost;
    }

    /** The sword left on the side of its last cut: from the cockpit off the screen, from outside held low and out to the side. */
    static float restCost(TitanRig rig, boolean seated, int side) {
        seat = seated;
        TitanRig.Input in = scene("idle", 0);
        // the end side after count cuts is the left after an odd count and the right after an even one
        int count = side == 1 ? 1 : 2;
        in.external = seated ? 0 : 1; in.blade = 1; in.guard = 0; in.swordSeconds = -1; in.bladeKind = count; in.age = 50; in.sideRest = 1;
        gunRig.external = in.external;
        gunRig.animate(0, 0, 40, 0, false, -1);
        rig.pose(in, gunRig);
        float cost = 0, out = side == 0 ? -1 : 1; // world side of the Titan's right is -x
        Vector3f hilt = rig.swordMatrix.transformPosition(new Vector3f(0, 0.4F, 0)), tip = rig.swordMatrix.transformPosition(new Vector3f(0, 5.2F, 0));
        Vector3f blade = new Vector3f(tip).sub(hilt).normalize();
        float elev = (float) Math.toDegrees(Math.asin(Math.clamp(blade.y, -1F, 1F)));
        if (seated) {
            float[] h = ndc(hilt), e = ndc(tip);
            // screen x is the Titan's -x: its right is the right of the screen
            float screenSide = side == 0 ? 1 : -1;
            cost += 900 * Math.pow(Math.max(0, 1.2F - screenSide * h[0]), 2);
            cost += 600 * Math.pow(Math.max(0, 1.15F - screenSide * e[0]), 2);
            cost += 3 * Math.pow(Math.max(0, Math.max(10 - elev, elev - 50)), 2);
        } else {
            cost += 3000 * Math.pow(Math.max(0, 0.85F - out * blade.x), 2);
            cost += 2000 * Math.pow(Math.max(0, blade.z - 0.25F), 2);
            cost += 3 * Math.pow(Math.max(0, Math.max(-12 - elev, elev - 22)), 2);
            cost += 1500 * Math.pow(Math.max(0, Math.abs(hilt.x) - 0.65F) / 0.1F, 2);
            cost += 1500 * Math.pow(Math.max(0, 0.8F - hilt.z) / 0.1F, 2);
        }
        for (int hand = 0; hand < 2; hand++) {
            String n = hand == 0 ? "l" : "r";
            int wrist = titan.nodeByName.get("def_" + n + "_wrist"), elbow = titan.nodeByName.get("def_" + n + "_elbow");
            float swap = SwordMove.swap(-1, count);
            Vector3f target = rig.swordMatrix.transformPosition(new Vector3f(hand == 0 ? TitanRig.hiltLeftAt(swap) : TitanRig.hiltHandAt(swap)));
            cost += Math.pow(rig.at(wrist).distance(target) * 300, 2);
            Vector3f fore = rig.at(wrist).sub(rig.at(elbow)).normalize();
            Vector3f hd = rig.globals[wrist].getNormalizedRotation(new org.joml.Quaternionf()).transform(new Vector3f(1, 0, 0));
            float bend = (float) Math.toDegrees(Math.acos(Math.clamp(fore.dot(hd), -1F, 1F)));
            cost += 3 * Math.pow(Math.max(0, bend - 50), 2);
            float twist = Math.abs((float) Math.toDegrees((hand == 0 ? rig.leftArm : rig.rightArm).twist));
            cost += Math.pow(Math.max(0, twist - 100), 2);
        }
        return cost;
    }

    static void tuneRest(TitanRig rig) {
        java.util.Random random = new java.util.Random(13);
        float[] scale = {0.08F, 0.06F, 0.08F, 8, 6, 12};
        for (int seatIndex = 0; seatIndex < 2; seatIndex++) {
            for (int side = 0; side < 2; side++) {
                float[] best = SwordMove.RESTP[seatIndex][side].clone(), home = best.clone();
                SwordMove.RESTP[seatIndex][side] = best;
                SwordMove.rebuildRest();
                SwordMove.rebuild();
                float start = restCost(rig, seatIndex == 1, side), bestCost = start;
                for (int iter = 0; iter < 5000; iter++) {
                    float[] cand = best.clone();
                    int changes = 1 + random.nextInt(3);
                    for (int c = 0; c < changes; c++) {
                        int col = random.nextInt(6);
                        cand[col] += (float) random.nextGaussian() * scale[col] * (0.3F + 1 - iter / 5000F);
                    }
                    SwordMove.RESTP[seatIndex][side] = cand;
                    SwordMove.rebuildRest();
                    SwordMove.rebuild();
                    float cost = restCost(rig, seatIndex == 1, side);
                    for (int c = 0; c < 3; c++) cost += 3000 * Math.pow(Math.max(0, Math.abs(cand[c] - home[c]) - 0.6F) / 0.1F, 2);
                    cost += 3000 * Math.pow(Math.max(0, cand[1] - 5.9F) / 0.05F, 2);
                    cost += 6 * Math.pow(Math.max(0, Math.abs(cand[5]) - 100) / 10, 2);
                    if (cost < bestCost) { bestCost = cost; best = cand; }
                }
                SwordMove.RESTP[seatIndex][side] = best;
                SwordMove.rebuildRest();
                SwordMove.rebuild();
                System.out.printf("rest %s %d: cost %.0f -> %.0f%n", seatIndex == 1 ? "seat" : "out", side, start, bestCost);
                System.out.println("REST" + seatIndex + side + String.format(java.util.Locale.ROOT, " {%.2fF, %.2fF, %.2fF, %.0fF, %.0fF, %.0fF}", best[0], best[1], best[2], best[3], best[4], best[5]));
            }
        }
    }

    static void tuneStance(TitanRig rig) {
        java.util.Random random = new java.util.Random(9);
        float[] scale = {0.06F, 0.06F, 0.08F, 0.06F, 0.06F, 0.06F, 12};
        for (int seatIndex = 0; seatIndex < 2; seatIndex++) {
            for (int side = 0; side < 2; side++) {
                float[] best = SwordMove.STANCEP[seatIndex][side].clone();
                float[] home = best.clone();
                SwordMove.STANCEP[seatIndex][side] = best;
                SwordMove.rebuildStance();
                float start = stanceCost(rig, seatIndex == 1, side), bestCost = start;
                for (int iter = 0; iter < 6000; iter++) {
                    float[] cand = best.clone();
                    int changes = 1 + random.nextInt(3);
                    for (int c = 0; c < changes; c++) {
                        int col = random.nextInt(7);
                        cand[col] += (float) random.nextGaussian() * scale[col] * (0.3F + 1 - iter / 6000F);
                    }
                    SwordMove.STANCEP[seatIndex][side] = cand;
                    SwordMove.rebuildStance();
                    float cost = stanceCost(rig, seatIndex == 1, side);
                    for (int c = 0; c < 3; c++) cost += 3000 * Math.pow(Math.max(0, Math.abs(cand[c] - home[c]) - 0.3F) / 0.1F, 2);
                    cost += 3000 * Math.pow(Math.max(0, cand[1] - 5.75F) / 0.05F, 2);
                    if (cost < bestCost) { bestCost = cost; best = cand; }
                }
                SwordMove.STANCEP[seatIndex][side] = best;
                SwordMove.rebuildStance();
                System.out.printf("stance %s %d: cost %.0f -> %.0f%n", seatIndex == 1 ? "seat" : "out", side, start, bestCost);
                System.out.println("STANCE" + seatIndex + side + String.format(java.util.Locale.ROOT, " {%.2fF, %.2fF, %.2fF, %.2fF, %.2fF, %.2fF, %.0fF}", best[0], best[1], best[2], best[3], best[4], best[5], best[6]));
            }
        }
    }

    static void tuneBlock(TitanRig rig) {
        java.util.Random random = new java.util.Random(5);
        float[] scale = {0.06F, 0.08F, 0.08F, 0.08F, 0.05F, 0.08F, 12};
        for (int index = 0; index < 2; index++) {
            boolean seated = index == 1;
            float[] best = SwordMove.BLOCKP[index].clone();
            SwordMove.BLOCKP[index] = best;
            SwordMove.rebuildBlock();
            float[] home = best.clone();
            float start = blockCost(rig, seated), bestCost = start;
            for (int iter = 0; iter < 9000; iter++) {
                float[] cand = best.clone();
                int changes = 1 + random.nextInt(3);
                for (int c = 0; c < changes; c++) {
                    int col = random.nextInt(7);
                    cand[col] += (float) random.nextGaussian() * scale[col] * (0.3F + 1 - iter / 9000F);
                }
                SwordMove.BLOCKP[index] = cand;
                SwordMove.rebuildBlock();
                float cost = blockCost(rig, seated);
                for (int c = 0; c < 3; c++) cost += 3000 * Math.pow(Math.max(0, Math.abs(cand[c] - home[c]) - Float.parseFloat(System.getProperty("tol", "0.22"))) / 0.1F, 2);
                cost += 3000 * Math.pow(Math.max(0, cand[1] - Float.parseFloat(System.getProperty("ymax", "5.95"))) / 0.05F, 2);
                cost += 3000 * Math.pow(Math.max(0, cand[6] + 25) / 10F, 2);
                Vector3f d0 = new Vector3f(home[3], home[4], home[5]).normalize(), d1 = new Vector3f(cand[3], cand[4], cand[5]).normalize();
                cost += 6000 * Math.pow(Math.max(0, Float.parseFloat(System.getProperty("dot", "0.93")) - d0.dot(d1)), 2);
                if (cost < bestCost) { bestCost = cost; best = cand; }
            }
            SwordMove.BLOCKP[index] = best;
            SwordMove.rebuildBlock();
            System.out.printf("block %s: cost %.0f -> %.0f%n", seated ? "seat" : "out", start, bestCost);
            System.out.println("BLOCK" + index + String.format(java.util.Locale.ROOT, " {%.2fF, %.2fF, %.2fF, %.2fF, %.2fF, %.2fF, %.0fF}", best[0], best[1], best[2], best[3], best[4], best[5], best[6]));
        }
    }

    /** Keeps the tuned cut close to the one that was designed, and the roll from jumping about. */
    static final float REGA = Float.parseFloat(System.getProperty("rega", "8")), REGP = Float.parseFloat(System.getProperty("regp", "0.08"));

    static boolean seatedTable;

    static float reg(float[][] t, float[][] base) {
        float c = 0;
        for (int i = 0; i < t.length; i++) {
            // from the cockpit the blade must be seen sweeping across: it stays well raised through the pass, not pointing at the horizon
            c += 12 * (Math.pow((t[i][4] - base[i][4]) / REGA, 2) + Math.pow((t[i][5] - base[i][5]) / REGA, 2) + Math.pow((t[i][1] - base[i][1]) / REGP, 2)
                    + Math.pow((t[i][2] - base[i][2]) / REGP, 2) + Math.pow((t[i][3] - base[i][3]) / REGP, 2));
            c += 40 * Math.pow(Math.max(0, 5.30 - t[i][2]) / 0.05, 2);
            if (i > 0) c += 6 * Math.pow(Math.max(0, Math.abs(t[i][6] - t[i - 1][6]) - 40) / 15, 2);
            c += 25 * Math.pow(Math.max(0, Math.abs(t[i][6]) - 130) / 15, 2);
        }
        return c;
    }

    /** Sword mode, offline: does the blade stay where the stroke wants it, do both hands stay on the hilt, do the wrists bend or twist too far. */
    static void bladeCheck(TitanRig rig) {
        for (boolean seated : new boolean[] {true, false}) {
            seat = seated;
            Object[][] poses = {{"stance0", 0, 0F, -1F, -1F}, {"stance1", 1, 0F, -1F, -1F}, {"block0", 0, 1F, -1F, -1F}, {"block1", 1, 1F, -1F, -1F},
                    {"cut0", 1, 0F, 0F, 0.78F}, {"cut1", 2, 0F, 0F, 0.78F}, {"cut2", 3, 0F, 0F, 0.78F}, {"cut3", 4, 0F, 0F, 0.78F},
                    {"cut0+block", 1, 1F, 0F, 0.78F}};
            for (Object[] pose : poses) {
                org.joml.Quaternionf[] prev = new org.joml.Quaternionf[6];
                float worstRate = 0; String worstJoint = "";
                float worstDrift = 0, worstTurn = 0, worstL = 0, worstR = 0, bendL = 0, bendR = 0, twistL = 0, twistR = 0, at = 0;
                for (float t = (float) pose[3]; t <= (float) pose[4] + 1e-4F; t += 0.01F) {
                    TitanRig.Input in = scene("idle", 0);
                    in.external = seated ? 0 : 1;
                    in.blade = 1;
                    in.guard = (float) pose[2];
                    in.swordSeconds = t < 0 ? -1 : t;
                    in.bladeKind = (int) pose[1];
                    in.age = 50;
                    gunRig.external = in.external;
                    gunRig.animate(0, 0, 40, 0, false, -1);
                    rig.pose(in, gunRig);
                    Matrix4f torso = new Matrix4f(rig.globals[rig.spine]).mul(rig.spineRest.invert(new Matrix4f()));
                    Matrix4f key = new Matrix4f(torso).mul(SwordMove.at(in.swordSeconds, seated, 1, in.guard, in.bladeKind, in.age));
                    float drift = key.getTranslation(new Vector3f()).distance(rig.swordMatrix.getTranslation(new Vector3f()));
                    float turn = (float) Math.toDegrees(2 * Math.acos(Math.min(1, Math.abs(key.getNormalizedRotation(new org.joml.Quaternionf()).dot(rig.swordMatrix.getNormalizedRotation(new org.joml.Quaternionf()))))));
                    float errL = 0, errR = 0, bl = 0, br = 0;
                    for (int side = 0; side < 2; side++) {
                        String n = side == 0 ? "l" : "r";
                        int wrist = titan.nodeByName.get("def_" + n + "_wrist"), elbow = titan.nodeByName.get("def_" + n + "_elbow");
                        Vector3f target = rig.swordMatrix.transformPosition(new Vector3f(side == 0 ? TitanRig.hiltLeftAt(SwordMove.swap(in.swordSeconds, in.bladeKind)) : TitanRig.hiltHandAt(SwordMove.swap(in.swordSeconds, in.bladeKind))));
                        float err = rig.at(wrist).distance(target);
                        Vector3f fore = rig.at(wrist).sub(rig.at(elbow)).normalize();
                        Vector3f hand = rig.globals[wrist].getNormalizedRotation(new org.joml.Quaternionf()).transform(new Vector3f(1, 0, 0));
                        float bend = (float) Math.toDegrees(Math.acos(Math.clamp(fore.dot(hand), -1F, 1F)));
                        if (side == 0) { errL = err; bl = bend; } else { errR = err; br = bend; }
                    }
                    if (Boolean.getBoolean("trace") && (int) pose[1] == 1 && (float) pose[2] == 0 && (float) pose[3] == 0) {
                        Vector3f bladeDir = rig.swordMatrix.transformDirection(new Vector3f(0, 1, 0));
                        System.out.printf("   %s t=%.2f bend L %3.0f R %3.0f  hand off L %.2f  blade yaw %4.0f  drift %.2f%n", seated ? "seat" : "out", t, bl, br, errL,
                                Math.toDegrees(Math.atan2(bladeDir.z, -bladeDir.x)), drift);
                    }
                    String[] joints = {"def_l_shoulder", "def_l_elbow", "def_l_wrist", "def_r_shoulder", "def_r_elbow", "def_r_wrist"};
                    for (int j = 0; j < 6; j++) {
                        org.joml.Quaternionf q = rig.globals[titan.nodeByName.get(joints[j])].getNormalizedRotation(new org.joml.Quaternionf());
                        if (prev[j] != null) {
                            float rate = (float) Math.toDegrees(2 * Math.acos(Math.min(1, Math.abs(q.dot(prev[j])))));
                            if (rate > worstRate) { worstRate = rate; worstJoint = joints[j].substring(4); }
                        }
                        prev[j] = q;
                    }
                    if (drift > worstDrift) { worstDrift = drift; at = t; }
                    worstTurn = Math.max(worstTurn, turn);
                    worstL = Math.max(worstL, errL); worstR = Math.max(worstR, errR);
                    bendL = Math.max(bendL, bl); bendR = Math.max(bendR, br);
                    twistL = Math.max(twistL, Math.abs((float) Math.toDegrees(rig.leftArm.twist)));
                    twistR = Math.max(twistR, Math.abs((float) Math.toDegrees(rig.rightArm.twist)));
                }
                System.out.printf("%-6s %-11s blade off %.2f m %3.0f deg (at %.2f) | left hand off %.2f m, right %.2f m | wrist bend L %3.0f R %3.0f | forearm twist L %3.0f R %3.0f | fastest joint %s %.0f deg per 10 ms%n",
                        seated ? "seat" : "out", pose[0], worstDrift, worstTurn, at, worstL, worstR, bendL, bendR, twistL, twistR, worstJoint, worstRate);
            }
        }
    }

    /** Smoothness and comfort of the arms through a reload seen from the seat: turn rates, wrist bend, forearm twist. */
    static void measure(TitanRig rig) {
        String[] names = {"def_l_shoulder", "def_l_elbow", "def_l_wrist", "def_r_shoulder", "def_r_elbow", "def_r_wrist"};
        org.joml.Quaternionf[] last = new org.joml.Quaternionf[names.length];
        for (float t = 0; t < 3; t += 0.01F) {
            TitanRig.Input in = scene("idle", 0);
            if (Boolean.getBoolean("stroke")) {
                in.swordSeconds = t;
            } else {
                in.reloadSeconds = t;
                in.reloadBlend = TitanRigEase(t);
            }
            gunRig.external = in.external;
            gunRig.animate(0, 0, 40, 0, false, in.reloadSeconds);
            rig.pose(in, gunRig);
            StringBuilder line = new StringBuilder(String.format("%.2f", t));
            float worst = 0;
            for (int i = 0; i < names.length; i++) {
                int n = titan.nodeByName.get(names[i]);
                org.joml.Quaternionf q = rig.globals[n].getNormalizedRotation(new org.joml.Quaternionf());
                float rate = last[i] == null ? 0 : (float) Math.toDegrees(2 * Math.acos(Math.min(1, Math.abs(q.dot(last[i])))));
                last[i] = q;
                worst = Math.max(worst, rate);
                line.append(String.format(" %5.1f", rate));
            }
            Vector3f e = rig.at(titan.nodeByName.get("def_l_elbow")), w = rig.at(titan.nodeByName.get("def_l_wrist"));
            Vector3f f = new Vector3f(w).sub(e).normalize(), h = last[2].transform(new Vector3f(1, 0, 0));
            Vector3f fr = rig.at(titan.nodeByName.get("def_r_wrist")).sub(rig.at(titan.nodeByName.get("def_r_elbow"))).normalize();
            Vector3f hr = last[5].transform(new Vector3f(1, 0, 0));
            line.append(String.format("  | bend %4.0f  twist %4.0f  right twist %4.0f  right bend %4.0f", Math.toDegrees(Math.acos(Math.clamp(f.dot(h), -1F, 1F))), Math.toDegrees(rig.leftArm.twist), Math.toDegrees(rig.rightArm.twist), Math.toDegrees(Math.acos(Math.clamp(fr.dot(hr), -1F, 1F)))));
            if (worst > 7 || Math.round(t * 100) % 10 == 0) System.out.println(line + (worst > 7 ? "  <<<" : ""));
        }
    }

    static void tex(GltfModel m, int[][] out, int[][] size) throws Exception {
        for (int i = 0; i < out.length; i++) {
            BufferedImage b = ImageIO.read(new ByteArrayInputStream(m.images.get(i).data));
            size[i][0] = b.getWidth(); size[i][1] = b.getHeight();
            out[i] = b.getRGB(0, 0, b.getWidth(), b.getHeight(), null, 0, b.getWidth());
        }
    }

    static TitanRig.Input scene(String name, float f) {
        TitanRig.Input in = new TitanRig.Input();
        in.hasGun = true;
        in.occupied = true;
        if (seat) { in.external = 0; }
        in.ready = 1;
        in.age = f * 188;
        float g = f * 2 * (float) Math.PI;
        if (name.startsWith("low")) { in.ready = 0; in.occupied = false; name = name.substring(3); }
        switch (name) {
            case "walk" -> { in.gait = g; in.gaitAmount = 1; in.moveZ = 1; in.stride = 2.6F * 1.28F; }
            case "sprint" -> { in.gait = g; in.gaitAmount = 1; in.moveZ = 1; in.run = 1; in.sprint = 1; in.stride = 2.6F * 1.45F; }
            case "back" -> { in.gait = g; in.gaitAmount = 1; in.moveZ = -1; in.stride = 2.2F; }
            case "left" -> { in.gait = g; in.gaitAmount = 1; in.hipYaw = 35; in.moveX = 1; in.stride = 1.75F; }
            case "right" -> { in.gait = g; in.gaitAmount = 1; in.hipYaw = -35; in.moveX = -1; in.stride = 1.75F; }
            case "turn" -> { in.gait = g; in.gaitAmount = 0.6F; }
            case "dash" -> { in.dash = f; in.dashZ = 1; }
            case "dashside" -> { in.dash = f; in.dashX = 1; }
            case "air" -> in.air = f;
            case "land" -> in.crouch = 0.9F * (float) Math.sin(Math.PI * f);
            case "reload" -> { in.reloadSeconds = from + (to - from) * f; in.reloadBlend = TitanRigEase(in.reloadSeconds); }
            case "sword" -> in.swordSeconds = from + (to - from) * f;
            case "blade" -> { in.blade = 1; in.bladeKind = Integer.getInteger("kind", 1); in.swordSeconds = from + (to - from) * f; }
            case "guard" -> { in.blade = 1; in.guard = f; in.bladeKind = Integer.getInteger("kind", 1); }
            case "draw" -> in.blade = f;
            case "pod" -> { in.podRaised = Math.min(1, f * 1.6F); in.podOpen = Math.clamp(f * 2.4F - 1.3F, 0F, 1F); }
            case "kneel" -> { in.kneel = f; in.occupied = false; }
            case "collapse" -> { in.collapse = f; in.ready = 1 - f; }
            case "act" -> { in.act = Integer.getInteger("act", 4); in.actSeconds = f * IdleActs.length(in.act); in.occupied = false; }
            case "vortex" -> in.vortex = f;
            case "fire" -> { in.trigger = 1; in.kick = 0.05F * f; }
            case "aim" -> in.aimPitch = -40 + 80 * f;
            case "twist" -> in.torsoTwist = -55 + 110 * f;
            default -> { }
        }
        return in;
    }

    static void sheet(TitanRig rig, String name, float view, File out) throws Exception {
        int n = Integer.getInteger("n", 8), cols = 4;
        BufferedImage img = new BufferedImage(W * cols, H * ((n + cols - 1) / cols), BufferedImage.TYPE_INT_RGB);
        for (int k = 0; k < n; k++) {
            TitanRig.Input in = scene(name, k / (float) (n - (name.matches("dash.*|air|land|aim|twist|reload|sword|blade|guard|draw|pod|vortex|kneel|collapse|act") ? 1 : 0)));
            gunRig.external = in.external;
            float lag = Boolean.getBoolean("feed") ? 1 - k / 8F : 0;
            gunRig.animate(1 - lag, lag, Integer.getInteger("rounds", 40), 0, false, in.reloadSeconds);
            rig.pose(in, gunRig);
            Matrix4f[] joints = rig.skin(in);
            img.getRaster().setDataElements((k % cols) * W, (k / cols) * H, W, H, frame(rig, joints, in, view));
        }
        ImageIO.write(img, "png", out);
        System.out.println(out);
    }

    static Matrix4f swordOverride;
    static float fov, lookY;
    static float from = 0, to = 3;
    static Xo16Rig gunRig;
    static float TitanRigEase(float t) {
        return Math.min(Xo16Rig.ease(t / 0.35F), Xo16Rig.ease((Xo16Rig.DONE + 0.05F - t) / 0.5F));
    }
    static float[] depth;
    static int[] color;

    static int[] frame(TitanRig rig, Matrix4f[] joints, TitanRig.Input in, float view) {
        int w = W * SS, h = H * SS;
        depth = new float[w * h]; color = new int[w * h];
        java.util.Arrays.fill(depth, Float.POSITIVE_INFINITY);
        java.util.Arrays.fill(color, 0x9FB6D0);
        // perspective camera at chest height, view 0 = from the front, 90 = from the Titan's left
        double v = Math.toRadians(view);
        Vector3f eye = new Vector3f((float) Math.sin(v) * 15, 4.6F, (float) Math.cos(v) * 15);
        Matrix4f cam = new Matrix4f().perspective((float) Math.toRadians(fov), (float) W / H, 0.1F, 100)
                .lookAt(eye, new Vector3f((float) (Math.sin(v) * 0), lookY, (fov < 30 ? 1.2F : 0.5F) * (float) Math.abs(Math.sin(v))), new Vector3f(0, 1, 0));
        if (seat) {
            cam = new Matrix4f().perspective((float) Math.toRadians(70), (float) W / H, 0.05F, 100)
                    .lookAt(new Vector3f(0, 6.72F, 0.18F), new Vector3f(0, 6.72F, 5), new Vector3f(0, 1, 0));
        }
        if (worldView != null) {
            float[] g = worldView;
            cam = new Matrix4f().perspective((float) Math.toRadians(g[6]), (float) W / H, 0.05F, 100)
                    .lookAt(g[0], g[1], g[2], g[3], g[4], g[5], 0, 1, 0);
        }
        if (gunView != null) {
            float[] g = gunView; // eye x,y,z, look x,y,z in gun space, fov
            cam = new Matrix4f().perspective((float) Math.toRadians(g[6]), (float) W / H, 0.05F, 100)
                    .lookAt(rig.gunMatrix.transformPosition(new Vector3f(g[0], g[1], g[2])), rig.gunMatrix.transformPosition(new Vector3f(g[3], g[4], g[5])),
                            rig.gunMatrix.transformDirection(new Vector3f(0, 1, 0)));
            armsOnly = true;
        }
        // ground grid moving with the gait, so sliding feet show
        for (int gx = -5; gx < 5; gx++) {
            for (int gz = -5; gz < 5; gz++) {
                int c = ((gx + gz) & 1) == 0 ? 0x8A8A8A : 0x7A7A7A;
                float slide = in.gait / (float) Math.PI * in.stride;
                float ox = -mod(slide * in.moveX, 2), oz = -mod(slide * in.moveZ, 2);
                Vector3f p0 = new Vector3f(gx + ox, 0, gz + oz), p1 = new Vector3f(gx + 1 + ox, 0, gz + oz);
                Vector3f p2 = new Vector3f(gx + 1 + ox, 0, gz + 1 + oz), p3 = new Vector3f(gx + ox, 0, gz + 1 + oz);
                tri(cam, p0, p1, p2, null, null, 0, null, c, 1);
                tri(cam, p0, p2, p3, null, null, 0, null, c, 1);
            }
        }
        armsOnly = seat || gunView != null;
        mesh(cam, titan, joints, new Matrix4f(), tt, ts);
        armsOnly = false;
        if (in.hasGun) {
            if (!Boolean.getBoolean("nogun")) mesh(cam, gun, gunRig.joints, rig.gunMatrix, gt, gs);
            mesh(cam, sword, swordJoints, swordOverride != null ? swordOverride : rig.swordMatrix, st, ss);
        }
        int[] out = new int[W * H];
        for (int y = 0; y < H; y++) for (int x = 0; x < W; x++) {
            int r = 0, g = 0, b = 0;
            for (int j = 0; j < SS; j++) for (int i = 0; i < SS; i++) {
                int c = color[(y * SS + j) * w + x * SS + i];
                r += c >> 16 & 255; g += c >> 8 & 255; b += c & 255;
            }
            int s = SS * SS;
            out[y * W + x] = r / s << 16 | g / s << 8 | b / s;
        }
        return out;
    }

    static boolean armsOnly;
    static float[] gunView, worldView;
    static boolean[] armNode;
    static boolean arm(GltfModel m, GltfModel.Primitive p, int v) {
        if (armNode == null) {
            boolean[] l = Pose.subtreeMask(m, m.nodeByName.get("def_l_shoulder")), r = Pose.subtreeMask(m, m.nodeByName.get("def_r_shoulder"));
            armNode = new boolean[l.length];
            for (int i = 0; i < l.length; i++) armNode[i] = l[i] || r[i];
        }
        float w = 0;
        for (int i = 0; i < 4; i++) if (armNode[m.skins.getFirst().joints[p.joints[v * 4 + i]]]) w += p.weights[v * 4 + i];
        return w > 0.5F;
    }

    static float mod(float a, float b) { return a - b * (float) Math.floor(a / b); }

    static void mesh(Matrix4f cam, GltfModel m, Matrix4f[] joints, Matrix4f model, int[][] tex, int[][] size) {
        for (int root : m.rootNodes) {
            int mesh = m.nodes.get(root).mesh;
            if (mesh < 0) continue;
            for (GltfModel.Primitive p : m.meshes.get(mesh).primitives) {
                Vector3f[] pos = new Vector3f[p.vertexCount()];
                for (int i = 0; i < pos.length; i++) {
                    pos[i] = model.transformPosition(Pose.skinPosition(p, i, joints, new Vector3f()));
                }
                int image = m.materials.get(p.material).baseColorImage;
                for (int t = 0; t + 2 < p.indices.length; t += 3) {
                    int a = p.indices[t], b = p.indices[t + 1], c = p.indices[t + 2];
                    if (armsOnly && !arm(m, p, a)) continue;
                    float[] uv = {p.uv0[a * 2], p.uv0[a * 2 + 1], p.uv0[b * 2], p.uv0[b * 2 + 1], p.uv0[c * 2], p.uv0[c * 2 + 1]};
                    Vector3f nrm = new Vector3f(pos[b]).sub(pos[a]).cross(new Vector3f(pos[c]).sub(pos[a])).normalize();
                    float light = 0.85F + 0.75F * Math.max(0, nrm.dot(0.35F, 0.8F, 0.48F)) + 0.18F * Math.max(0, nrm.dot(0.8F, 0.1F, 0.4F));
                    tri(cam, pos[a], pos[b], pos[c], uv, tex[image], size[image][0], size[image], 0, light);
                }
            }
        }
    }

    static void tri(Matrix4f cam, Vector3f a, Vector3f b, Vector3f c, float[] uv, int[] tex, int tw, int[] size, int flat, float light) {
        int w = W * SS, h = H * SS;
        org.joml.Vector4f A = cam.transform(new org.joml.Vector4f(a, 1)), B = cam.transform(new org.joml.Vector4f(b, 1)), C = cam.transform(new org.joml.Vector4f(c, 1));
        if (A.w < 0.1 || B.w < 0.1 || C.w < 0.1) return;
        float ax = (A.x / A.w * 0.5F + 0.5F) * w, ay = (0.5F - A.y / A.w * 0.5F) * h;
        float bx = (B.x / B.w * 0.5F + 0.5F) * w, by = (0.5F - B.y / B.w * 0.5F) * h;
        float cx = (C.x / C.w * 0.5F + 0.5F) * w, cy = (0.5F - C.y / C.w * 0.5F) * h;
        float area = (bx - ax) * (cy - ay) - (by - ay) * (cx - ax);
        if (Math.abs(area) < 1e-6) return;
        int x0 = Math.max(0, (int) Math.min(ax, Math.min(bx, cx))), x1 = Math.min(w - 1, (int) Math.max(ax, Math.max(bx, cx)) + 1);
        int y0 = Math.max(0, (int) Math.min(ay, Math.min(by, cy))), y1 = Math.min(h - 1, (int) Math.max(ay, Math.max(by, cy)) + 1);
        for (int y = y0; y <= y1; y++) for (int x = x0; x <= x1; x++) {
            float px = x + 0.5F, py = y + 0.5F;
            float wb = ((px - ax) * (cy - ay) - (py - ay) * (cx - ax)) / area;
            float wc = ((bx - ax) * (py - ay) - (by - ay) * (px - ax)) / area;
            float wa = 1 - wb - wc;
            if (wa < 0 || wb < 0 || wc < 0) continue;
            float iw = wa / A.w + wb / B.w + wc / C.w, z = 1 / iw;
            int at = y * w + x;
            if (z >= depth[at]) continue;
            int col = flat;
            if (tex != null) {
                float u = (wa * uv[0] / A.w + wb * uv[2] / B.w + wc * uv[4] / C.w) * z;
                float v = (wa * uv[1] / A.w + wb * uv[3] / B.w + wc * uv[5] / C.w) * z;
                col = tex[Math.floorMod((int) (v * size[1]), size[1]) * tw + Math.floorMod((int) (u * tw), tw)];
                if ((col >>> 24) < 100) continue;
            }
            depth[at] = z;
            int r = Math.min(255, (int) ((col >> 16 & 255) * light)), g = Math.min(255, (int) ((col >> 8 & 255) * light)), bl = Math.min(255, (int) ((col & 255) * light));
            color[at] = r << 16 | g << 8 | bl;
        }
    }
}
