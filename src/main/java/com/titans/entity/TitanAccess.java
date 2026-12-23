package com.titans.entity;

import net.minecraft.util.Mth;
import net.minecraft.world.phys.Vec3;

/** Shared timing for the passenger, animated hatch, camera and cockpit display. */
public enum TitanAccess {
    READY(0),
    BOARDING(42),
    EXITING(25),
    BOOTING(39);

    public static final int BUS_POWER_TICK = 5;
    public static final int LINK_POWER_TICK = 14;
    public static final int ALIGN_TICK = 32;
    public static final int VIEW_FEED_TICK = 8;
    public static final int VIEW_FEED_INTERVAL = 4;

    private static final Vec3 SEAT = new Vec3(0, TitanEntity.COCKPIT_UP, TitanEntity.COCKPIT_FORWARD);
    private static final Vec3 SILL = new Vec3(0, TitanEntity.COCKPIT_UP + 0.08, 2.0);

    public final int ticks;

    TitanAccess(int ticks) {
        this.ticks = ticks;
    }

    static TitanAccess fromId(int id) {
        return switch (id) {
            case 1 -> BOARDING;
            case 2 -> EXITING;
            case 3 -> BOOTING;
            default -> READY;
        };
    }

    public Vec3 attachment(Vec3 outside, float progress) {
        return switch (this) {
            case READY, BOOTING -> SEAT;
            case BOARDING -> progress < 0.65F
                    ? climb(outside, ease(progress, 0.08F, 0.65F))
                    : SILL.lerp(SEAT, ease(progress, 0.65F, 0.9F));
            case EXITING -> progress < 0.43F
                    ? SEAT.lerp(SILL, ease(progress, 0.13F, 0.43F))
                    : climb(outside, 1 - ease(progress, 0.43F, 1.0F));
        };
    }

    private static Vec3 climb(Vec3 outside, float towardSill) {
        // Approach from the side or rear by arcing around the hull to its front sill.
        double radius = Mth.lerp(towardSill, outside.horizontalDistance(), SILL.z);
        double angle = (1 - towardSill) * Math.atan2(outside.x, outside.z);
        return new Vec3(radius * Math.sin(angle), Mth.lerp(towardSill, outside.y, SILL.y),
                radius * Math.cos(angle));
    }

    public float hatch(float progress) {
        return switch (this) {
            case READY, BOOTING -> 0;
            case BOARDING -> ease(progress, 0.02F, 0.32F) * (1 - this.viewSeal(progress));
            case EXITING -> ease(progress, 0.0F, 0.36F) * (1 - ease(progress, 0.72F, 1.0F));
        };
    }

    public float viewSeal(float progress) {
        return switch (this) {
            case READY, BOOTING -> 1;
            case BOARDING -> ease(progress, 0.74F, 0.99F);
            case EXITING -> 1 - ease(progress, 0.12F, 0.34F);
        };
    }

    public boolean inside(float progress) {
        return switch (this) {
            case READY, BOOTING -> true;
            case BOARDING -> progress >= 0.72F;
            case EXITING -> progress < 0.35F;
        };
    }

    public static float ease(float progress, float from, float to) {
        float t = Math.clamp(Mth.inverseLerp(progress, from, to), 0, 1);
        return t * t * (3 - 2 * t);
    }
}
