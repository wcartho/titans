package com.titans.weapon;

/** Numbers of the shoulder missiles and the sword, shared by the server (which decides) and the client (which animates). */
public final class Arsenal {
    private Arsenal() {}

    /** One salvo empties the six tubes of the pod. */
    public static final int ROCKETS = 6;
    /** The pod rises, its caps open, the tubes fire one after another, and it folds away again. */
    public static final int SALVO_TICKS = 50;
    public static final int FIRST_ROCKET = 14;
    public static final int ROCKET_INTERVAL = 3;
    public static final int SALVO_COOLDOWN = 240;
    public static final double LOCK_RANGE = 110;
    /** Half-angle of the lock-on cone, degrees. */
    public static final double LOCK_CONE = 14;
    /** Where the raised tubes point out, in the torso's frame: left, up, forward (metres). */
    public static final double POD_X = 0.88, POD_Y = 8.08, POD_Z = -0.35;

    /** The vortex holds for four seconds and takes seven to recover. */
    public static final int VORTEX_TICKS = 80;
    public static final int VORTEX_RECHARGE = 140;
    public static final float VORTEX_ROUND = 7;

    public static final int SMOKE_TICKS = 120;
    public static final int SMOKE_COOLDOWN = 400;
    public static final double SMOKE_RADIUS = 6.5;

    /** Ten seconds of uninterrupted fire. */
    public static final int CORE_TICKS = 200;
    /** How long the core takes to charge without a fight. */
    public static final int CORE_BUILD_TICKS = 3600;

    public static final int STROKE_TICKS = 28;
    /** The edge crosses the middle of the arc on this tick (SwordMove.STRIKE). */
    public static final int STRIKE_TICK = 6;
    public static final int STROKE_COOLDOWN = 30;
    public static final double SWORD_REACH = 8.5;
    /** Half-angle of the cut, degrees. */
    public static final double SWORD_ARC = 75;

    /** Sword mode: the blade is already in the hand, so the cut starts at once, lands hard and takes its time coming back. */
    public static final int BLADE_STROKE_TICKS = 16;
    public static final int BLADE_STRIKE_TICK = 5;
    public static final int BLADE_COOLDOWN = 5;
    /** Drawing or sheathing, before the blade can cut or the gun can fire. */
    public static final int BLADE_DRAW_TICKS = 8;
    /** A blow met with the raised blade is cut down to this much. */
    public static final float BLOCK_LEFT = 0.12F;
}
