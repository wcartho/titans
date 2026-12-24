package com.titans;

import net.neoforged.neoforge.common.ModConfigSpec;

/**
 * Every number that shapes how a titan moves. Server config: it syncs to clients and
 * hot-reloads when the file changes, so feel can be tuned while the game is running
 * (edit config/titans-synced.toml in the game folder).
 *
 * Speeds are blocks per second (1 block = 1 meter). Accelerations are blocks per second squared.
 */
public final class TitanConfig {
    private static final ModConfigSpec.Builder B = new ModConfigSpec.Builder();

    static { B.comment("Ground movement (Source-style accelerate + friction)").push("movement"); }

    public static final ModConfigSpec.DoubleValue WALK_SPEED = B
            .comment("Top speed walking forward")
            .defineInRange("walkSpeed", 5.2, 0.5, 40.0);
    public static final ModConfigSpec.DoubleValue SPRINT_SPEED = B
            .comment("Top speed while sprinting forward")
            .defineInRange("sprintSpeed", 8.4, 0.5, 40.0);
    public static final ModConfigSpec.DoubleValue BACKPEDAL_MULT = B
            .comment("Speed multiplier when moving backwards")
            .defineInRange("backpedalMultiplier", 0.65, 0.1, 1.0);
    public static final ModConfigSpec.DoubleValue STRAFE_MULT = B
            .comment("Speed multiplier for pure sideways movement")
            .defineInRange("strafeMultiplier", 0.85, 0.1, 1.0);
    public static final ModConfigSpec.DoubleValue GROUND_ACCEL = B
            .comment("Source 'accelerate'. Higher = snappier, lower = heavier wind-up. Keep it at or above friction or top speed is never reached")
            .defineInRange("groundAccelerate", 3.4, 0.1, 50.0);
    public static final ModConfigSpec.DoubleValue FRICTION = B
            .comment("Source 'friction'. Higher = stops sooner")
            .defineInRange("friction", 2.7, 0.0, 30.0);
    public static final ModConfigSpec.DoubleValue STOP_SPEED = B
            .comment("Source 'stopspeed'. Below this speed friction uses this value as the control speed")
            .defineInRange("stopSpeed", 2.5, 0.0, 20.0);
    public static final ModConfigSpec.DoubleValue AIR_ACCEL = B
            .comment("Steering while airborne")
            .defineInRange("airAccelerate", 0.6, 0.0, 20.0);
    public static final ModConfigSpec.DoubleValue GRAVITY = B
            .defineInRange("gravity", 30.0, 1.0, 100.0);
    public static final ModConfigSpec.DoubleValue TERMINAL_VELOCITY = B
            .defineInRange("terminalVelocity", 60.0, 5.0, 200.0);
    public static final ModConfigSpec.DoubleValue STEP_HEIGHT = B
            .comment("Tallest ledge the titan walks up, in blocks")
            .defineInRange("stepHeight", 2.0, 0.5, 4.0);

    static { B.pop().comment("Thruster dash").push("dash"); }

    public static final ModConfigSpec.DoubleValue DASH_IMPULSE = B
            .comment("Velocity added by a dash")
            .defineInRange("impulse", 15.0, 0.0, 60.0);
    public static final ModConfigSpec.DoubleValue DASH_MAX_SPEED = B
            .comment("Horizontal speed cap right after a dash")
            .defineInRange("maxSpeed", 18.0, 1.0, 80.0);
    public static final ModConfigSpec.IntValue DASH_LOW_FRICTION_TICKS = B
            .comment("Ticks after a dash where friction is reduced (the glide)")
            .defineInRange("glideTicks", 7, 0, 40);
    public static final ModConfigSpec.DoubleValue DASH_GLIDE_FRICTION_MULT = B
            .defineInRange("glideFrictionMultiplier", 0.2, 0.0, 1.0);
    public static final ModConfigSpec.IntValue DASH_CHARGES = B
            .defineInRange("charges", 2, 1, 5);
    public static final ModConfigSpec.IntValue DASH_RECHARGE_DELAY = B
            .comment("Ticks after a dash before charges start refilling")
            .defineInRange("rechargeDelayTicks", 20, 0, 200);
    public static final ModConfigSpec.IntValue DASH_RECHARGE_TICKS = B
            .comment("Ticks to refill one charge")
            .defineInRange("rechargeTicksPerCharge", 60, 1, 400);

    static { B.pop().comment("Body").push("body"); }

    public static final ModConfigSpec.DoubleValue STRIDE_LENGTH = B
            .comment("Blocks travelled per footstep at walk speed")
            .defineInRange("strideLength", 2.6, 0.5, 8.0);
    public static final ModConfigSpec.DoubleValue LEG_TURN_RATE = B
            .comment("Degrees per tick the legs rotate to follow the torso")
            .defineInRange("legTurnRate", 7.0, 0.5, 45.0);
    public static final ModConfigSpec.DoubleValue MAX_TORSO_TWIST = B
            .comment("Degrees the torso can twist away from the legs before they are dragged along")
            .defineInRange("maxTorsoTwist", 60.0, 0.0, 120.0);
    public static final ModConfigSpec.DoubleValue MAX_HEALTH = B
            .defineInRange("maxHealth", 500.0, 1.0, 10000.0);

    static { B.pop().comment("Weapons").push("weapons"); }

    public static final ModConfigSpec.DoubleValue GUN_DAMAGE = B
            .comment("Damage of one XO-16 round (10 rounds a second)")
            .defineInRange("xo16Damage", 6.0, 0.0, 1000.0);
    public static final ModConfigSpec.DoubleValue SWORD_DAMAGE = B
            .comment("Damage of the sword to everything in its arc")
            .defineInRange("swordDamage", 45.0, 0.0, 1000.0);
    public static final ModConfigSpec.DoubleValue MISSILE_POWER = B
            .comment("Explosion power of one shoulder missile (TNT is 4)")
            .defineInRange("missilePower", 2.8, 0.0, 10.0);
    public static final ModConfigSpec.BooleanValue SWORD_BREAKS_BLOCKS = B
            .comment("Whether the sword cuts down soft blocks and trees in its arc (also needs the mobGriefing game rule)")
            .define("swordBreaksBlocks", true);
    public static final ModConfigSpec.BooleanValue GUN_BREAKS_BLOCKS = B
            .comment("Whether XO-16 rounds wear soft blocks down until they break (also needs the mobGriefing game rule)")
            .define("gunBreaksBlocks", true);
    public static final ModConfigSpec.BooleanValue MISSILES_BREAK_BLOCKS = B
            .comment("Whether missile and reactor explosions destroy blocks")
            .define("missilesBreakBlocks", true);
    public static final ModConfigSpec.BooleanValue TITANFALL_BREAKS_BLOCKS = B
            .comment("Whether a Titan dropping from orbit blasts a crater and flattens what is soft around it, and whether footsteps crush plants (also needs the mobGriefing game rule)")
            .define("titanfallBreaksBlocks", true);

    public static final ModConfigSpec.DoubleValue STOMP_DAMAGE = B
            .comment("Damage of a footstep to whatever is under it")
            .defineInRange("stompDamage", 16.0, 0.0, 1000.0);
    public static final ModConfigSpec.DoubleValue REACTOR_POWER = B
            .comment("Explosion power of a destroyed Titan")
            .defineInRange("reactorPower", 7.0, 0.0, 30.0);
    public static final ModConfigSpec.BooleanValue FELL_TREES = B
            .comment("Whether Titans knock trees over (also needs the mobGriefing game rule)")
            .define("fellTrees", true);
    public static final ModConfigSpec.BooleanValue PROTECT_STRUCTURES = B
            .comment("Whether the sword, gun and Titanfall leave alone anything inside a generated structure (villages, outposts, temples)")
            .define("protectStructures", true);
    public static final ModConfigSpec.BooleanValue REQUIRE_AMMO = B
            .comment("Whether each reload of the XO-16 uses an XO-16 drum from the pilot's inventory (creative pilots never run out)")
            .define("requireAmmo", false);
    public static final ModConfigSpec.IntValue REBUILD_SECONDS = B
            .comment("Seconds before a player can call another Titan once theirs is destroyed (0 for none; creative players never wait)")
            .defineInRange("rebuildSeconds", 90, 0, 3600);
    public static final ModConfigSpec.BooleanValue AUTO_TITAN = B
            .comment("Whether an empty Titan fights nearby monsters")
            .define("autoTitan", true);

    static { B.pop(); }

    public static final ModConfigSpec SPEC = B.build();

    private TitanConfig() {}
}
