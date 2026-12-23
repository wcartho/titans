package com.titans.weapon;

/** XO-16 chaingun numbers, shared by the server (which fires it) and the client (which animates it). */
public final class Xo16 {
    private Xo16() {}

    public static final int MAGAZINE = 40;
    /** Ticks between rounds once spun up: 10 rounds a second. */
    public static final int FIRE_INTERVAL = 2;
    /** The reload clip is 3.0 s long. */
    public static final int RELOAD_TICKS = 60;
    /** Spin rises to 1 in 0.4 s of held trigger and falls in 1.2 s after release. */
    public static final float SPIN_UP_PER_TICK = 1.0F / 8.0F;
    public static final float SPIN_DOWN_PER_TICK = 1.0F / 24.0F;
    /** The first round leaves once the feed wheel has reached this fraction of its speed. */
    public static final float SPIN_TO_FIRE = 0.6F;
    public static final double RANGE = 160.0;
    public static final float DAMAGE = 6.0F;
    /** Cone half-angle in degrees, standing and while moving fast. Bullets are spread within it. */
    public static final float SPREAD = 0.55F;
    public static final float SPREAD_MOVING = 1.5F;

    /** Where the barrel ends in the gun's own space (metres). The gun faces +Z with +Y up. */
    public static final float MUZZLE_X = 0.0F, MUZZLE_Y = 0.27F, MUZZLE_Z = 4.36F;
    /** Ejection port, on the gun's right (-X) at the bolt. */
    public static final float EJECT_X = -0.14F, EJECT_Y = 0.45F, EJECT_Z = 1.45F;
    /** Right-hand grip in the gun's space. */
    public static final float GRIP_X = -0.302F, GRIP_Y = -0.066F, GRIP_Z = -0.48F;
}
