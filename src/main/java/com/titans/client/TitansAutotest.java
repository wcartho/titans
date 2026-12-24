package com.titans.client;

import com.mojang.logging.LogUtils;
import com.titans.entity.TitanEntity;
import net.minecraft.client.CameraType;
import net.minecraft.core.BlockPos;
import net.minecraft.client.Minecraft;
import net.minecraft.client.Screenshot;
import net.minecraft.util.Mth;
import com.titans.network.TitanPayloads;
import net.neoforged.neoforge.client.network.ClientPacketDistributor;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.phys.EntityHitResult;
import net.minecraft.world.phys.Vec3;
import org.slf4j.Logger;

/**
 * Dev-only scripted playtest, enabled with {@code -Dtitans.autotest=<label>} (see {@code ./gradlew runClient -Pautotest=x}).
 * Joins the test world, summons a Titan, boards it and writes screenshots named {@code <label>_<step>.png}.
 */
final class TitansAutotest {
    private static final Logger LOG = LogUtils.getLogger();
    private static final String LABEL = System.getProperty("titans.autotest");
    static final boolean ENABLED = LABEL != null;
    private static final boolean FP = LABEL != null && LABEL.contains("fp");
    private static final boolean MOVE = false;
    private static final boolean INSPECT = LABEL != null && LABEL.contains("insp");
    private static int tick = -1;
    private static int boardedAt = -1;
    private static TitanEntity titan;

    private TitansAutotest() {}

    static boolean enabled() {
        return LABEL != null;
    }

    static void onTick(Minecraft mc) {
        if (mc.player == null || mc.level == null) {
            return;
        }
        if (tick < 0) {
            tick = 0;
        }
        tick++;
        var player = mc.player;
        if (pendingCamera) {
            findCamera(mc);
        }
        if (tick == 12) {
            // early, so their reactors are long gone before the next one is summoned
            player.connection.sendCommand("kill @e[type=titans:titan]");
            if (LABEL.contains("perf")) {
                mc.options.enableVsync().set(false);
                mc.options.framerateLimit().set(260);
            }
        }
        if (tick == 60) {
            mc.options.pauseOnLostFocus = false;
            player.connection.sendCommand("gamemode creative");
            // camera stands left behind by earlier runs would be shot at
            player.connection.sendCommand("kill @e[type=armor_stand,nbt={Invisible:1b}]");
        }
        if (tick == 90) {
            player.connection.sendCommand("tp @s 5.5 154 0 180 0");
            player.connection.sendCommand("summon titans:titan ~ ~ ~-5 {Rotation:[0f,0f]}");
        }
        if (tick == 140) {
            if (LABEL.contains("free")) {
                mc.options.setCameraType(CameraType.FIRST_PERSON);
            }
            titan = mc.level.getEntitiesOfClass(TitanEntity.class, player.getBoundingBox().inflate(30)).stream().findFirst().orElse(null);
            if (titan == null) {
                LOG.error("[titans-autotest] no titan spawned");
                mc.stop();
                return;
            }
            LOG.info("[titans-autotest] titan at {} player at {}", titan.position(), player.position());
            // stand in front of the hatch and look at it
            Vec3 t = titan.position();
            player.connection.sendCommand(String.format("tp @s %.2f %.2f %.2f 180 -15", t.x + 3.5, t.y, t.z + 3.5).replace(" 180 -15", " 135 -10"));
            mc.options.setCameraType(FP ? CameraType.FIRST_PERSON : CameraType.THIRD_PERSON_BACK);
        }
        if (LABEL.contains("life") && titan != null) {
            life(mc, tick);
            return;
        }
        if (LABEL.contains("free") && titan != null) {
            free(mc, tick);
            return;
        }
        if (tick == 170) {
            shot(mc, "ext_idle");
        }
        if (tick == 180) {
            var result = mc.gameMode.interact(player, titan, new EntityHitResult(titan), InteractionHand.MAIN_HAND);
            LOG.info("[titans-autotest] interact -> {}", result);
            boardedAt = tick;
        }
        if (boardedAt > 0) {
            int dt = tick - boardedAt;
            LOG.info("[titans-autotest] dt={} access={} progress={} vehicle={}", dt, titan.access(),
                    titan.accessProgress(0), player.getVehicle() != null);
            if (INSPECT) {
                inspect(mc, dt);
                return;
            }
            if (LABEL.contains("gait")) {
                gait(mc, dt);
                return;
            }
            if (LABEL.contains("terrain")) {
                terrain(mc, dt);
                return;
            }
            if (LABEL.contains("sworn")) {
                sworn(mc, dt);
                return;
            }
            if (LABEL.contains("real")) {
                real(mc, dt);
                return;
            }
            if (LABEL.contains("burst")) {
                burst(mc, dt);
                return;
            }
            if (LABEL.contains("alone")) {
                alone(mc, dt);
                return;
            }
            if (LABEL.contains("vkit")) {
                kit(mc, dt);
                return;
            }
            if (LABEL.contains("doom")) {
                doom(mc, dt);
                return;
            }
            if (LABEL.contains("arsenal")) {
                arsenal(mc, dt);
                return;
            }
            if (LABEL.contains("move")) {
                move(mc, dt);
                return;
            }
            if (dt > 0 && dt % 6 == 0 && dt <= 48) {
                shot(mc, (FP ? "board_fp_" : "board_3p_") + dt);
            }
            if (dt == 50) {
                mc.options.setCameraType(LABEL.startsWith("tp") ? CameraType.THIRD_PERSON_FRONT : CameraType.FIRST_PERSON);
            }
            if (dt == 112) {
                shot(mc, "idle");
            }
            if (dt == 116) {
                ClientPacketDistributor.sendToServer(new TitanPayloads.Trigger(true));
            }
            if (dt == 119 || dt == 122 || dt == 125 || dt == 129 || dt == 140) {
                shot(mc, "fire_" + dt);
            }
            if (dt == 143) {
                player.setYRot(player.getYRot() + 40);
            }
            if (dt == 145 || dt == 148) {
                shot(mc, "swing_" + dt);
            }
            if (dt == 150) {
                ClientPacketDistributor.sendToServer(new TitanPayloads.Trigger(false));
            }
            if (dt == 170) {
                shot(mc, "after_fire");
                ClientPacketDistributor.sendToServer(TitanPayloads.Reload.INSTANCE);
            }
            if (dt >= 172 && dt <= 234 && dt % 2 == 0) {
                shot(mc, "reload_" + dt);
            }
            if (dt == 240) {
                view(mc, -9.0F, 4.0F, 4.0F);
            }
            if (dt == 248) {
                shot(mc, "ext_ready");
                ClientPacketDistributor.sendToServer(new TitanPayloads.Trigger(true));
            }
            if (dt == 254 || dt == 259) {
                shot(mc, "ext_fire_" + dt);
            }
            if (dt == 266) {
                ClientPacketDistributor.sendToServer(new TitanPayloads.Trigger(false));
            }
            if (dt == 275) {
                ClientPacketDistributor.sendToServer(TitanPayloads.Reload.INSTANCE);
            }
            if (dt >= 272 && dt <= 332 && dt % 3 == 0) {
                shot(mc, "ext_reload_" + dt);
            }
            if (dt == 345) {
                view(mc, -4.0F, 3.0F, 9.0F);
            }
            if (dt == 352) {
                shot(mc, "ext_front");
                LOG.info("[titans-autotest] done");
                mc.stop();
            }
        }
    }

    /** Missiles at a group of targets, then the sword into one close by. "x" in the label films from outside. */
    private static void arsenal(Minecraft mc, int dt) {
        boolean outside = LABEL.contains("x");
        var c = mc.player.connection;
        double yaw = Math.toRadians(titan.getYRot());
        Vec3 forward = new Vec3(-Math.sin(yaw), 0, Math.cos(yaw)), left = new Vec3(Math.cos(yaw), 0, Math.sin(yaw));
        if (dt == 50) {
            mc.options.setCameraType(CameraType.FIRST_PERSON);
            c.sendCommand("kill @e[type=husk]");
        }
        if (dt == 90) {
            for (int i = 0; i < 4; i++) {
                Vec3 at = titan.position().add(forward.scale(22 + 2 * i)).add(left.scale(-6 + 4 * i));
                c.sendCommand(String.format(java.util.Locale.ROOT, "summon husk %.2f %.2f %.2f {NoAI:1b,PersistenceRequired:1b,attributes:[{id:\"minecraft:scale\",base:2.5}]}", at.x, at.y, at.z));
            }
        }
        if (dt == 100) {
            mc.player.setXRot(12);
            if (outside) {
                view(mc, -7.0F, 7.0F, 10.0F);
            }
        }
        if (dt == 112) {
            shot(mc, "ready");
            ClientPacketDistributor.sendToServer(new TitanPayloads.Special((byte) 0));
        }
        if (dt >= 116 && dt <= 172 && dt % 2 == 0) {
            shot(mc, "salvo_" + dt);
        }
        if (dt == 174 && outside) {
            c.sendCommand("kill @e[tag=cam]");
        }
        if (dt == 176 && outside) {
            view(mc, -7.0F, 5.0F, -9.0F);
        }
        if (dt == 176) {
            Vec3 at = titan.position().add(forward.scale(6.5));
            c.sendCommand(String.format(java.util.Locale.ROOT, "summon husk %.2f %.2f %.2f {NoAI:0b,PersistenceRequired:1b,attributes:[{id:\"minecraft:scale\",base:2.5}]}", at.x, at.y, at.z));
        }
        if (dt == 180) {
            ClientPacketDistributor.sendToServer(new TitanPayloads.Special((byte) 1));
        }
        if (dt >= 182 && dt <= 222) {
            shot(mc, "sword_" + dt);
        }
        if (dt == 235) {
            LOG.info("[titans-autotest] done");
            mc.stop();
        }
    }

    private static java.io.PrintWriter samples;

    /** One line per rendered frame, camera-relative: time, reload clock, seat view, gun, left wrist, left elbow. */
    static void sample(float reload, boolean seat, org.joml.Vector3f gun, org.joml.Vector3f wrist, org.joml.Vector3f elbow) {
        try {
            if (samples == null) {
                samples = new java.io.PrintWriter(new java.io.FileWriter("frames_" + LABEL + ".csv"), true);
            }
            samples.printf(java.util.Locale.ROOT, "%d,%.4f,%d,%.5f,%.5f,%.5f,%.5f,%.5f,%.5f,%.5f,%.5f,%.5f%n", System.nanoTime(), reload, seat ? 1 : 0,
                    gun.x, gun.y, gun.z, wrist.x, wrist.y, wrist.z, elbow.x, elbow.y, elbow.z);
        } catch (java.io.IOException e) {
            LOG.warn("no frame samples", e);
        }
    }

    /** Gun close-ups: an external camera beside the gun, filming a burst and two reloads from two sides. */
    private static void inspect(Minecraft mc, int dt) {
        if (dt == 100) {
            viewGun(mc, 1.0F, 0.0F, 0.2F);    // from the left, a little ahead: the magazine side
        }
        if (dt == 106) {
            shot(mc, "a_idle");
            ClientPacketDistributor.sendToServer(new TitanPayloads.Trigger(true));
        }
        if (LABEL.contains("feed")) { // the belt close up, every tick of a burst
            if (dt == 100) {
                normalFov = mc.options.fov().get();
                mc.options.fov().set(30);
            }
            if (dt > 106 && dt < 124) {
                shot(mc, "feed_" + dt);
            }
            if (dt == 126) {
                mc.options.fov().set(normalFov);
                LOG.info("[titans-autotest] done");
                mc.stop();
                return;
            }
        }
        if (dt == 112 || dt == 114 || dt == 116) {
            shot(mc, "a_fire_" + dt);
        }
        if (dt == 124) {
            ClientPacketDistributor.sendToServer(new TitanPayloads.Trigger(false));
        }
        if (dt == 135) {
            ClientPacketDistributor.sendToServer(TitanPayloads.Reload.INSTANCE);
        }
        if (dt >= 138 && dt <= 200 && (dt - 138) % 3 == 0) {
            shot(mc, String.format("a_rel_%03d", dt - 138));
        }
        if (dt == 205) {
            viewGun(mc, -1.0F, 0.0F, 0.2F);   // from the right
            ClientPacketDistributor.sendToServer(new TitanPayloads.Trigger(true));
        }
        if (dt == 215) {
            ClientPacketDistributor.sendToServer(new TitanPayloads.Trigger(false));
        }
        if (dt == 224) {
            ClientPacketDistributor.sendToServer(TitanPayloads.Reload.INSTANCE);
        }
        if (dt >= 227 && dt <= 290 && (dt - 227) % 3 == 0) {
            shot(mc, String.format("b_rel_%03d", dt - 227));
        }
        if (dt == 296) {
            LOG.info("[titans-autotest] done");
            mc.stop();
        }
    }

    /** Vortex against arrows, smoke, then the burst core. "x" in the label films from outside. */
    private static int solid(Minecraft mc, BlockPos from, BlockPos to) {
        int n = 0;
        for (BlockPos p : BlockPos.betweenClosed(from, to)) {
            if (!mc.level.getBlockState(p).isAir()) {
                n++;
            }
        }
        return n;
    }

    /** The sword against a village (protected) and a plain wooden hut (not): what is left of each. */
    private static void terrain(Minecraft mc, int dt) {
        var c = mc.player.connection;
        double yaw = Math.toRadians(titan.getYRot());
        Vec3 forward = new Vec3(-Math.sin(yaw), 0, Math.cos(yaw));
        BlockPos village = BlockPos.containing(titan.position().add(forward.scale(11)));
        BlockPos hut = BlockPos.containing(titan.position().add(forward.scale(5)));
        if (dt == 20) {
            mc.options.setCameraType(CameraType.FIRST_PERSON);
            c.sendCommand(String.format("place structure minecraft:village_plains %d %d %d", village.getX(), village.getY(), village.getZ()));
        }
        if (dt == 40) {
            c.sendCommand(String.format("fill %d %d %d %d %d %d oak_planks", hut.getX() - 1, hut.getY(), hut.getZ() - 1, hut.getX() + 1, hut.getY() + 2, hut.getZ() + 1));
        }
        BlockPos a = village.offset(-12, -1, -12), b = village.offset(12, 10, 12);
        BlockPos ha = hut.offset(-2, 0, -2), hb = hut.offset(2, 3, 2);
        if (dt == 90) {
            LOG.info("[titans-autotest] BEFORE village blocks={} hut blocks={}", solid(mc, a, b), solid(mc, ha, hb));
            shot(mc, "before");
            ClientPacketDistributor.sendToServer(new TitanPayloads.Special((byte) 7));
        }
        for (int start : new int[] {110, 132, 154}) {
            if (dt == start) {
                ClientPacketDistributor.sendToServer(new TitanPayloads.Trigger(true));
            }
            if (dt == start + 2) {
                ClientPacketDistributor.sendToServer(new TitanPayloads.Trigger(false));
            }
        }
        if (dt == 190) {
            LOG.info("[titans-autotest] AFTER village blocks={} hut blocks={}", solid(mc, a, b), solid(mc, ha, hb));
            shot(mc, "after");
        }
        if (dt == 196) {
            LOG.info("[titans-autotest] done");
            mc.stop();
        }
    }

    /** Sword mode: draw with 2, three cuts with the mouse, a block with the right button, sheathe with 1. x films from outside. */
    private static void sworn(Minecraft mc, int dt) {
        var c = mc.player.connection;
        boolean outside = LABEL.contains("x");
        double yaw = Math.toRadians(titan.getYRot());
        Vec3 forward = new Vec3(-Math.sin(yaw), 0, Math.cos(yaw));
        if (dt == 50) {
            mc.options.setCameraType(CameraType.FIRST_PERSON);
            c.sendCommand("kill @e[type=husk]");
            Vec3 at = titan.position().add(forward.scale(6.0));
            c.sendCommand(String.format(java.util.Locale.ROOT, "summon husk %.2f %.2f %.2f {NoAI:1b,PersistenceRequired:1b,Health:400f,attributes:[{id:\"minecraft:scale\",base:2.5},{id:\"minecraft:max_health\",base:400}]}", at.x, at.y, at.z));
        }
        if (dt == 70 && outside) {
            if (LABEL.contains("close")) {
                view(mc, -4.5F, 6.0F, 5.5F);
            } else {
                view(mc, -8.0F, 5.0F, 7.0F);
            }
        }
        if (dt == 90) {
            ClientPacketDistributor.sendToServer(new TitanPayloads.Special((byte) 7));
        }
        if (dt >= 90 && dt < 110 && dt % 2 == 0) {
            shot(mc, "draw_" + dt);
        }
        for (int start : new int[] {112, 134, 156}) {
            if (dt == start) {
                ClientPacketDistributor.sendToServer(new TitanPayloads.Trigger(true));
            }
            if (dt == start + 2) {
                ClientPacketDistributor.sendToServer(new TitanPayloads.Trigger(false));
            }
        }
        if (dt >= 112 && dt < 180) {
            shot(mc, "cut_" + dt);
        }
        if (dt == 186) {
            ClientPacketDistributor.sendToServer(new TitanPayloads.Special((byte) 5));
        }
        if (dt >= 186 && dt < 204 && dt % 2 == 0) {
            shot(mc, "block_" + dt);
        }
        if (dt == 206) {
            ClientPacketDistributor.sendToServer(new TitanPayloads.Special((byte) 6));
            ClientPacketDistributor.sendToServer(new TitanPayloads.Special((byte) 8));
        }
        if (dt >= 206 && dt < 228 && dt % 2 == 0) {
            shot(mc, "gun_" + dt);
        }
        if (dt == 232) {
            LOG.info("[titans-autotest] done");
            mc.stop();
        }
    }

    /** Played with the real keys: through grown trees and a cow, a cut, and out by the ejection handle. x films from outside. */
    private static void real(Minecraft mc, int dt) {
        var c = mc.player.connection;
        var o = mc.options;
        boolean outside = LABEL.contains("x");
        double yaw = Math.toRadians(titan.getYRot());
        Vec3 forward = new Vec3(-Math.sin(yaw), 0, Math.cos(yaw));
        if (dt == 50) {
            o.setCameraType(CameraType.FIRST_PERSON);
            String[] kinds = {"oak", "birch", "spruce", "fancy_oak"};
            for (int i = 0; i < kinds.length; i++) {
                Vec3 at = titan.position().add(forward.scale(14 + 9 * i));
                c.sendCommand(String.format("setblock %d %d %d grass_block", (int) Math.floor(at.x), (int) Math.floor(at.y) - 1, (int) Math.floor(at.z)));
                c.sendCommand(String.format("place feature minecraft:%s %d %d %d", kinds[i], (int) Math.floor(at.x), (int) Math.floor(at.y), (int) Math.floor(at.z)));
            }
            Vec3 at = titan.position().add(forward.scale(8));
            c.sendCommand(String.format(java.util.Locale.ROOT, "summon cow %.2f %.2f %.2f {NoAI:1b}", at.x + 0.9, at.y, at.z));
        }
        if (dt == 100) {
            shot(mc, "before");
            if (outside) {
                o.setCameraType(CameraType.THIRD_PERSON_FRONT);
                mc.player.setXRot(4);
            }
        }
        if (dt == 110) {
            o.keyUp.setDown(true);
        }
        if (dt > 110 && dt < 230 && dt % 4 == 0) {
            shot(mc, "walk_" + dt);
            LOG.info("[titans-autotest] z={} pitch={} roll={} y={}", titan.position().subtract(0, 0, 0), TitanCamera.INSTANCE.pitchOffset(), TitanCamera.INSTANCE.rollOffset(), TitanCamera.INSTANCE.yOffset());
        }
        if (dt == 230) {
            o.keyUp.setDown(false);
        }
        if (dt == 250) {
            ClientPacketDistributor.sendToServer(new TitanPayloads.Special((byte) 1));
        }
        if (dt >= 250 && dt < 282) {
            shot(mc, "cut_" + dt);
        }
        if (dt == 290) {
            mc.setCameraEntity(mc.player);
            o.setCameraType(CameraType.FIRST_PERSON);
            ClientPacketDistributor.sendToServer(new TitanPayloads.Special((byte) 2));
        }
        if (dt == 296) {
            mc.player.setXRot(80);
        }
        if (dt >= 290 && dt < 340 && dt % 4 == 0) {
            shot(mc, "eject_" + dt);
            LOG.info("[titans-autotest] pilot riding={} at {}", mc.player.getVehicle() != null, mc.player.position());
        }
        if (dt == 345) {
            LOG.info("[titans-autotest] done");
            mc.stop();
        }
    }

    /** Burst Core with a full charge; label with an x for the outside view. */
    private static void burst(Minecraft mc, int dt) {
        var c = mc.player.connection;
        if (dt == 50) {
            mc.options.setCameraType(CameraType.FIRST_PERSON);
        }
        if (dt == 100) {
            c.sendCommand("data merge entity @e[type=titans:titan,limit=1,sort=nearest] {CoreCharge:1f}");
            if (LABEL.contains("x")) {
                view(mc, 8.0F, 4.0F, 9.0F);
            }
        }
        if (dt == 112) {
            shot(mc, "ready");
            ClientPacketDistributor.sendToServer(new TitanPayloads.Special((byte) 4));
        }
        if (dt == 120) {
            ClientPacketDistributor.sendToServer(new TitanPayloads.Trigger(true));
        }
        if (dt > 112 && dt < 340 && (dt % 20 == 0 || dt > 120 && dt < 130)) {
            LOG.info("[titans-autotest] core {} left {} ammo {}", titan.coreCharge(), titan.coreLeft(), titan.ammo());
            shot(mc, "burst_" + dt);
        }
        if (dt == 340) {
            LOG.info("[titans-autotest] done");
            mc.stop();
        }
    }

    /** The pilot gets out: the Titan follows, fights what comes near, and kneels when left alone. */
    private static void alone(Minecraft mc, int dt) {
        var c = mc.player.connection;
        if (dt == 104) {
            ClientPacketDistributor.sendToServer(TitanPayloads.Disembark.INSTANCE);
        }
        if (dt == 190) {
            c.sendCommand("execute at @e[type=titans:titan,limit=1,sort=nearest] run tp @s ~4 ~ ~34");
        }
        if (dt == 196 || dt == 390 || dt == 570) {
            view(mc, 11, 5, 10);
        }
        if (dt > 198 && dt < 380 && dt % 9 == 0) {
            shot(mc, "follow_" + dt);
        }
        if (dt == 392) {
            for (int i = 0; i < 4; i++) {
                c.sendCommand("execute at @e[type=titans:titan,limit=1,sort=nearest] run summon husk ~" + (i * 3 - 9) + " ~ ~" + (15 + i % 2 * 4));
            }
        }
        if (dt > 392 && dt < 460 && dt % 5 == 0) {
            shot(mc, "fight_" + dt);
        }
        if (dt == 562) {
            c.sendCommand("kill @e[type=husk]");
            c.sendCommand("data merge entity @e[type=titans:titan,limit=1,sort=nearest] {Following:0b}");
            c.sendCommand("execute at @e[type=titans:titan,limit=1,sort=nearest] run tp @s ~-2 ~ ~-20");
        }
        if (dt % 20 == 0) {
            LOG.info("[titans-autotest] alone dt {} at {} state {} armed {} act {} player {}", dt, titan.position(), titan.state(), titan.armed(), titan.act(), mc.player.position());
        }
        if (dt > 580 && dt < 1600 && dt % 90 == 0) {
            shot(mc, "rest_" + dt);
        }
        if (dt == 1600) {
            // coming back wakes it
            c.sendCommand("execute at @e[type=titans:titan,limit=1,sort=nearest] run tp @s ~4 ~ ~8");
        }
        if (dt > 1600 && dt < 1660 && dt % 9 == 0) {
            shot(mc, "wake_" + dt);
        }
        if (dt == 1660) {
            LOG.info("[titans-autotest] done");
            mc.stop();
        }
    }

    private static void kit(Minecraft mc, int dt) {
        var server = mc.getSingleplayerServer();
        var c = mc.player.connection;
        double yaw = Math.toRadians(titan.getYRot());
        Vec3 forward = new Vec3(-Math.sin(yaw), 0, Math.cos(yaw));
        if (dt == 50) {
            mc.options.setCameraType(CameraType.FIRST_PERSON);
        }
        if (dt == 100 && LABEL.contains("x")) {
            view(mc, 6.5F, 5.0F, 10.5F);
        }
        if (dt == 110) {
            server.execute(() -> {
                if (server.overworld().getEntity(titan.getId()) instanceof TitanEntity t) {
                    t.pilotShield(true);
                }
            });
        }
        if (dt >= 116 && dt < 150 && dt % 2 == 0) {
            Vec3 from = titan.position().add(forward.scale(16)).add(Math.random() * 3 - 1.5, 6.5, 0), v = forward.scale(-1.6);
            c.sendCommand(String.format(java.util.Locale.ROOT, "summon arrow %.2f %.2f %.2f {Motion:[%.2f,%.2f,%.2f],NoGravity:1b}", from.x, from.y, from.z, v.x, 0.0, v.z));
        }
        if (dt >= 113 && dt < 172 && dt % 4 == 1) {
            shot(mc, "vortex_" + dt);
        }
        if (dt == 156) {
            server.execute(() -> {
                if (server.overworld().getEntity(titan.getId()) instanceof TitanEntity t) {
                    t.pilotShield(false);
                }
            });
        }
        if (dt == 176) {
            ClientPacketDistributor.sendToServer(new TitanPayloads.Special((byte) 3));
        }
        if (dt > 176 && dt < 215 && dt % 9 == 0) {
            shot(mc, "smoke_" + dt);
        }
        if (dt == 225) {
            LOG.info("[titans-autotest] done");
            mc.stop();
        }
    }

    /** From the seat: hurt, doomed, thrown out. */
    private static void doom(Minecraft mc, int dt) {
        var server = mc.getSingleplayerServer();
        var c = mc.player.connection;
        java.util.function.Consumer<java.util.function.Consumer<TitanEntity>> on = what -> server.execute(() -> {
            if (server.overworld().getEntity(titan.getId()) instanceof TitanEntity t) {
                what.accept(t);
            }
        });
        if (dt == 50) {
            mc.options.setCameraType(CameraType.FIRST_PERSON);
        }
        if (dt == 112) {
            on.accept(t -> t.setHealth(140));
        }
        if (dt == 114 || dt == 118 || dt == 126) {
            shot(mc, "hit_" + dt);
        }
        if (dt == 130) {
            on.accept(t -> t.hurtServer(server.overworld(), server.overworld().damageSources().generic(), 9000));
        }
        if (dt >= 133 && dt < 150 && dt % 4 == 0) {
            shot(mc, "doomed_" + dt);
        }
        if (dt == 152) {
            ClientPacketDistributor.sendToServer(TitanPayloads.Disembark.INSTANCE);
        }
        if (dt > 153) {
            mc.player.setXRot(dt < 175 ? 75 : 80);
            if (dt < 230 && dt % 5 == 0) {
                shot(mc, "eject_" + dt);
            }
        }
        if (dt == 250) {
            LOG.info("[titans-autotest] done");
            mc.stop();
        }
    }

    private static void plant(Minecraft mc, int left, int ahead) {
        double yaw = Math.toRadians(titan.getYRot());
        int x = (int) Math.floor(filmStart.x - Math.sin(yaw) * ahead + Math.cos(yaw) * left), z = (int) Math.floor(filmStart.z + Math.cos(yaw) * ahead + Math.sin(yaw) * left);
        int y = (int) Math.floor(filmStart.y);
        var c = mc.player.connection;
        c.sendCommand(String.format("fill %d %d %d %d %d %d oak_leaves[persistent=true]", x - 2, y + 5, z - 2, x + 2, y + 6, z + 2));
        c.sendCommand(String.format("fill %d %d %d %d %d %d oak_leaves[persistent=true]", x - 1, y + 7, z - 1, x + 1, y + 8, z + 1));
        c.sendCommand(String.format("fill %d %d %d %d %d %d oak_log", x, y, z, x, y + 7, z));
    }

    /** The Titan on its own: called down from orbit, idling, beaten up, felling a tree, destroyed. A spectator films it. */
    private static void life(Minecraft mc, int tick) {
        var server = mc.getSingleplayerServer();
        var c = mc.player.connection;
        int t = tick - 150;
        if (t < 0) {
            return;
        }
        if (t == 0) {
            mc.getTutorial().setStep(net.minecraft.client.tutorial.TutorialSteps.NONE);
            c.sendCommand("gamemode spectator");
            c.sendCommand("kill @e[type=titans:titan]");
            c.sendCommand("kill @e[type=husk]");
            filmStart = titan.position();
        }
        mc.options.setCameraType(CameraType.FIRST_PERSON);
        double angle = t < 230 ? 35 : t < 640 ? 25 : t < 900 ? 60 : 40;
        double distance = t < 130 ? 17 : 11.5;
        double a = Math.toRadians(angle + 180);
        double x = filmStart.x + Math.sin(a) * distance, z = filmStart.z + Math.cos(a) * distance;
        c.sendCommand(String.format(java.util.Locale.ROOT, "tp @s %.3f %.3f %.3f facing %.3f %.3f %.3f", x, filmStart.y + 2.5, z,
                filmStart.x, filmStart.y + (t < 130 ? 7 : 4.2), filmStart.z));
        if (t == 40) {
            server.execute(() -> {
                TitanEntity fresh = new TitanEntity(com.titans.TitansMod.TITAN.get(), server.overworld());
                fresh.setPos(filmStart.x, filmStart.y + 100, filmStart.z);
                fresh.setYRot(180);
                fresh.yBodyRot = 180;
                fresh.beginDrop(server.getPlayerList().getPlayers().getFirst());
                server.overworld().addFreshEntity(fresh);
            });
        }
        java.util.function.Consumer<java.util.function.Consumer<TitanEntity>> on = what -> server.execute(() -> {
            for (var e : server.overworld().getAllEntities()) {
                if (e instanceof TitanEntity other && other.isAlive()) {
                    what.accept(other);
                }
            }
        });
        if (t >= 58 && t <= 130 && t % 2 == 0) {
            shot(mc, String.format("a_drop_%03d", t));
        }
        int[] acts = {4, 1, 2, 3, 5};
        for (int i = 0; i < acts.length; i++) {
            int from = 150 + i * 100, act = acts[i];
            if (t == from) {
                on.accept(o -> o.perform(act));
            }
            if (t > from + 6 && t < from + 96 && t % 9 == 0) {
                shot(mc, String.format("b_act%d_%03d", act, t));
            }
        }
        float[] levels = {0.6F, 0.4F, 0.28F, 0.12F};
        for (int i = 0; i < levels.length; i++) {
            int from = 660 + i * 50;
            float level = levels[i];
            if (t == from) {
                on.accept(o -> o.setHealth(o.getMaxHealth() * level));
            }
            if (t == from + 30 || t == from + 40) {
                shot(mc, String.format("c_hurt%02d_%03d", (int) (level * 100), t));
            }
        }
        if (t == 870) {
            on.accept(o -> o.hurtServer(server.overworld(), server.overworld().damageSources().generic(), 9000));
        }
        if (t == 900 || t == 915) {
            shot(mc, "d_doomed_" + t);
        }
        if (t == 920) {
            on.accept(o -> o.hurtServer(server.overworld(), server.overworld().damageSources().genericKill(), 9000));
        }
        if (t > 920 && t < 985 && t % 3 == 0) {
            shot(mc, "e_death_" + t);
        }
        if (t == 1000) {
            c.sendCommand("gamemode creative");
        }
        if (t == 1010) {
            LOG.info("[titans-autotest] done");
            mc.stop();
        }
    }

    private record Phase(String name, Vec3 input, boolean sprint, boolean dash, double angle, boolean armed) {}

    private static final Phase[] PHASES = {
            new Phase("idle", new Vec3(0, 0, 0), false, false, 35, true), new Phase("walk", new Vec3(0, 0, 1), false, false, 90, true),
            new Phase("walkq", new Vec3(0, 0, 1), false, false, 35, true), new Phase("sprint", new Vec3(0, 0, 1), true, false, 90, true),
            new Phase("sprintq", new Vec3(0, 0, 1), true, false, -35, true), new Phase("back", new Vec3(0, 0, -1), false, false, 90, true),
            new Phase("left", new Vec3(1, 0, 0), false, false, 0, true), new Phase("right", new Vec3(-1, 0, 0), false, false, 0, true),
            new Phase("diag", new Vec3(1, 0, 1), false, false, 20, true), new Phase("dash", new Vec3(0, 0, 1), true, true, 90, true),
            new Phase("turn", new Vec3(0, 0, 0), false, false, 30, true), new Phase("fall", new Vec3(0, 0, 0), false, false, 60, true),
            new Phase("dormant", new Vec3(0, 0, 0), false, false, 30, false)};
    private static Vec3 filmStart;

    /** Gait audit: the server drives the Titan, the player flies alongside as a spectator and films it. */
    private static void free(Minecraft mc, int tick) {
        var server = mc.getSingleplayerServer();
        var sTitan = server == null ? null : (TitanEntity) server.overworld().getEntity(titan.getId());
        int t = tick - 150;
        if (sTitan == null || t < 0) {
            return;
        }
        int length = 60;
        int index = t / length;
        if (t == 0) {
            mc.getTutorial().setStep(net.minecraft.client.tutorial.TutorialSteps.NONE);
            mc.player.connection.sendCommand("gamerule send_command_feedback false");
            mc.player.connection.sendCommand("gamemode spectator");
            filmStart = titan.position();
        }
        if (LABEL.contains("tree") && t == length + 2) {
            for (int[] at : new int[][] {{0, 13}, {-3, 19}}) {
                plant(mc, at[0], at[1]);
            }
        }
        if (index >= PHASES.length) {
            mc.player.connection.sendCommand("gamemode creative");
            if (t >= index * length + 5) {
                LOG.info("[titans-autotest] done");
                mc.stop();
            }
            return;
        }
        mc.options.setCameraType(CameraType.FIRST_PERSON);
        Phase ph = PHASES[index];
        int local = t % length;
        TitanGunFx.forceReady = ph.armed;
        boolean fall = ph.name.equals("fall");
        server.execute(() -> {
            if (local == 0) {
                sTitan.simulatedPilot = true;
                sTitan.simulatedInput = Vec3.ZERO;
                sTitan.setDeltaMovement(Vec3.ZERO);
                sTitan.teleportTo(filmStart.x, filmStart.y, filmStart.z);
            }
            if (local == 8) {
                sTitan.simulatedInput = ph.input;
                sTitan.pilotSprint = ph.sprint;
            }
            if (local == 24 && ph.dash) {
                sTitan.pilotDashQueued = true;
            }
            if (local == 20 && fall) {
                sTitan.teleportTo(filmStart.x, filmStart.y + 7, filmStart.z);
            }
            if (ph.name.equals("turn") && local >= 12 && local < 42) {
                sTitan.setYRot(sTitan.getYRot() + 4);
            }
        });
        // angle 0 films the front, 90 the Titan's left side
        Vec3 p = titan.getPosition(1);
        double a = Math.toRadians(ph.angle - (ph.name.equals("turn") ? 0 : titan.yBodyRot));
        double distance = 12;
        double x = p.x + Math.sin(a) * distance, z = p.z + Math.cos(a) * distance;
        float yaw = (float) Math.toDegrees(Math.atan2(-(p.x - x), p.z - z));
        double y = fall ? filmStart.y : p.y;
        mc.player.connection.sendCommand(String.format(java.util.Locale.ROOT, "tp @s %.3f %.3f %.3f %.2f 3", x, y + 2.9, z, yaw));
        if (local >= 22 && local % 3 == 0 && local <= 58) {
            shot(mc, String.format("f%02d_%s_%02d", index, ph.name, local));
        }
    }

    /** Walking in every direction, watched from behind and from the front. */
    private static void gait(Minecraft mc, int dt) {
        var o = mc.options;
        if (dt == 100) {
            o.setCameraType(CameraType.THIRD_PERSON_BACK);
            shot(mc, "g_idle");
        }
        // phase table: [start, keys], 28 ticks each, shots every 4
        int[][] phases = {{104, 1}, {140, 2}, {176, 3}, {212, 4}, {248, 5}};
        for (int[] ph : phases) {
            int start = ph[0];
            if (dt == start) {
                o.keyUp.setDown(ph[1] == 1 || ph[1] == 2);
                o.keyDown.setDown(ph[1] == 3);
                o.keyLeft.setDown(ph[1] == 4);
                o.keyRight.setDown(ph[1] == 5);
                if (ph[1] == 2) {
                    o.setCameraType(CameraType.THIRD_PERSON_FRONT);
                }
                if (ph[1] == 3) {
                    o.setCameraType(CameraType.THIRD_PERSON_FRONT);
                }
            }
            if (dt > start + 8 && dt <= start + 32 && (dt - start) % 4 == 0) {
                shot(mc, "g" + ph[1] + "_" + (dt - start));
            }
        }
        if (dt == 284) {
            o.keyUp.setDown(false);
            o.keyDown.setDown(false);
            o.keyLeft.setDown(false);
            o.keyRight.setDown(false);
            o.keySprint.setDown(false);
        }
        if (dt == 225) {
            shot(mc, "g_stop");
            LOG.info("[titans-autotest] done");
            mc.stop();
        }
    }

    /** Running with the gun, first person: carry pose, bob, landing. */
    private static void move(Minecraft mc, int dt) {
        if (dt == 100 && LABEL.contains("mext")) {
            mc.options.setCameraType(CameraType.THIRD_PERSON_FRONT);  // follows the pilot, so the Titan keeps running
        }
        if (dt == 105) {
            shot(mc, "m_idle");
            mc.options.keyUp.setDown(true);
            mc.options.keySprint.setDown(true);
        }
        if (dt >= 115 && dt <= 175 && (dt - 115) % 5 == 0) {
            shot(mc, String.format("m_run_%03d", dt - 115));
        }
        if (dt == 176) {
            mc.options.keyJump.setDown(true);   // dash
        }
        if (dt == 178) {
            mc.options.keyJump.setDown(false);
        }
        if (dt == 180 || dt == 184 || dt == 190) {
            shot(mc, "m_dash_" + dt);
        }
        if (dt == 200) {
            mc.options.keyUp.setDown(false);
            mc.options.keySprint.setDown(false);
        }
        if (dt == 230) {
            shot(mc, "m_stop");
            LOG.info("[titans-autotest] done");
            mc.stop();
        }
    }

    /** Camera beside the gun: side -1 right, +1 left; the offsets nudge it forward/up for other angles. */
    private static int normalFov = 70;

    private static void viewGun(Minecraft mc, float side, float up, float forward) {
        Vec3 t = titan.position();
        float yaw = titan.getYRot() * Mth.DEG_TO_RAD;
        Vec3 f = new Vec3(-Math.sin(yaw), 0, Math.cos(yaw));
        Vec3 l = new Vec3(Math.cos(yaw), 0, Math.sin(yaw));
        Vec3 target = t.add(l.scale(-1.2)).add(f.scale(2.6)).add(0, 4.9, 0);
        Vec3 from = target.add(l.scale(side * 1.4 + 0.0)).add(f.scale(forward * 1.4)).add(0, up * 1.4 + 0.3, 0);
        double dx = target.x - from.x, dz = target.z - from.z;
        float cyaw = (float) Math.toDegrees(Math.atan2(-dx, dz));
        float cpitch = (float) -Math.toDegrees(Math.atan2(target.y - from.y, Math.hypot(dx, dz)));
        mc.player.connection.sendCommand(String.format(java.util.Locale.ROOT,
                "summon armor_stand %.2f %.2f %.2f {NoGravity:1b,Invisible:1b,Invulnerable:1b,Rotation:[%.1ff,%.1ff]}",
                from.x, from.y, from.z, cyaw, cpitch));
        pendingCamera = true;
    }

    /** An external camera: an invisible stand at an offset from the Titan, seen from behind by the third-person camera. */
    private static void view(Minecraft mc, float dx, float dy, float dz) {
        Vec3 t = titan.position();
        double fromX = t.x + dx, fromY = t.y + dy, fromZ = t.z + dz;
        float yaw = (float) Math.toDegrees(Math.atan2(-(t.x - fromX), t.z - fromZ));
        float pitch = (float) -Math.toDegrees(Math.atan2(t.y + 5.0 - fromY, Math.hypot(t.x - fromX, t.z - fromZ)));
        mc.player.connection.sendCommand(String.format(java.util.Locale.ROOT,
                "summon armor_stand %.2f %.2f %.2f {NoGravity:1b,Invisible:1b,Invulnerable:1b,Tags:[\"cam\"],Rotation:[%.1ff,%.1ff]}",
                fromX, fromY, fromZ, yaw, pitch));
        pendingCamera = true;
    }

    private static boolean pendingCamera;

    private static void findCamera(Minecraft mc) {
        for (var e : mc.level.getEntitiesOfClass(net.minecraft.world.entity.decoration.ArmorStand.class, titan.getBoundingBox().inflate(40))) {
            // the newest stand is the one just summoned
            if (e.isInvisible() && e.tickCount < 6) {
                mc.setCameraEntity(e);
                mc.options.setCameraType(CameraType.THIRD_PERSON_BACK);
                pendingCamera = false;
            }
        }
    }

    private static long lastShot;

    private static void shot(Minecraft mc, String name) {
        // each grab holds a 40 MB native image until it is written out: never more than a few at once
        while (System.nanoTime() - lastShot < 15_000_000L) {
            Thread.onSpinWait();
        }
        lastShot = System.nanoTime();
        Screenshot.grab(mc.gameDirectory, LABEL + "_" + name + ".png", mc.gameRenderer.mainRenderTarget(), 1,
                message -> LOG.info("[titans-autotest] {}", message.getString()));
    }
}
