package com.titans.client;

import com.titans.entity.TitanEntity;
import net.minecraft.client.Minecraft;
import net.minecraft.util.Mth;
import net.minecraft.world.phys.Vec3;
import org.jspecify.annotations.Nullable;

/**
 * Cockpit camera feel. Everything is a damped spring driven by impulses (footfalls, dashes, landings),
 * integrated per rendered frame so it stays smooth at any framerate.
 * Only active while the local player pilots a titan in first person; otherwise it outputs zero and
 * vanilla's camera is untouched.
 */
public final class TitanCamera implements TitanEntity.PilotFeedback {
    public static final TitanCamera INSTANCE = new TitanCamera();

    // vertical offset spring (blocks)
    private double y, yVel;
    // pitch spring (degrees, positive = nose down)
    private double pitch, pitchVel;
    // roll spring (degrees)
    private double roll, rollVel;
    // extra FOV (degrees)
    private double fov, fovTarget;
    private long lastNanos;
    private boolean active;
    private @Nullable TitanEntity observed;
    private Vec3 lastVelocity = Vec3.ZERO;
    private float surge, swayX, targetSurge, targetSway;

    private TitanCamera() {}

    public static TitanEntity pilotedTitan() {
        Minecraft mc = Minecraft.getInstance();
        if (mc.player != null && mc.player.getVehicle() instanceof TitanEntity t && mc.options.getCameraType().isFirstPerson()) {
            return t;
        }
        return null;
    }

    private static boolean isLocalPilot(TitanEntity titan) {
        Minecraft mc = Minecraft.getInstance();
        return mc.player != null && mc.player.getVehicle() == titan;
    }

    /** Sample chassis acceleration at the simulation rate. Its seat mounts settle at render rate. */
    void observe(@Nullable TitanEntity titan) {
        if (titan == null || titan != this.observed) {
            this.observed = titan;
            this.lastVelocity = titan == null ? Vec3.ZERO : titan.getDeltaMovement();
            this.targetSurge = this.targetSway = 0;
            return;
        }
        Vec3 velocity = titan.getDeltaMovement();
        Vec3 delta = velocity.subtract(this.lastVelocity).yRot(titan.getYRot() * Mth.DEG_TO_RAD);
        this.lastVelocity = velocity;
        this.targetSurge = (float) Math.clamp(-delta.z * 1.65, -0.12, 0.15);
        this.targetSway = (float) Math.clamp(delta.x * 1.05, -0.085, 0.085);
        if (delta.z < -0.010 && titan.canPilot() && titan.onGround()) {
            this.pitchVel += Math.min(1.5, -delta.z * 35);
        }
    }

    // ------------------------------------------------------------ impulses (called from the entity on the client)

    @Override
    public void onFootfall(TitanEntity titan, float intensity) {
        TitanGunFx.of(titan).addFootfall(intensity);
        this.shakeGround(titan.position(), 0.42 * intensity, 22);
        if (isLocalPilot(titan)) {
            // felt, not seen: the displays ride on the hull, so anything more makes them jump about at every step
            this.yVel -= 0.18 + 0.22 * intensity;
            this.pitchVel += 0.7 + 1.3 * intensity;
            this.rollVel += (titan.gaitPhase % (2 * Math.PI) < Math.PI ? 1 : -1) * 0.7 * intensity;
        }
    }

    @Override
    public void onDash(TitanEntity titan, double localX, double localZ) {
        if (isLocalPilot(titan)) {
            this.rollVel += -localX * 35.0;   // bank away from the thrust
            this.pitchVel += -localZ * 25.0;  // forward dash pushes you back into the seat
            this.yVel += 0.6;
            this.fov += 7.0;
        }
    }

    /** A mechanical beat of the reload: a firm thump through the seat. */
    public void onReloadBeat(float strength) {
        this.pitchVel += 5.0 * strength;
        this.yVel -= 0.5 * strength;
        this.rollVel += (Math.random() - 0.5) * 5.0 * strength;
    }

    // ---- tremors felt by people on foot
    private double tremor;
    private double tremorTime;

    /** The ground jumps. strength 1 is a Titan landing next to you. */
    public void shakeGround(Vec3 at, double strength, double reach) {
        var player = Minecraft.getInstance().player;
        if (player != null && !(player.getVehicle() instanceof TitanEntity)) {
            double near = 1 - Math.min(1, player.position().distanceTo(at) / reach);
            this.tremor = Math.min(1.4, Math.max(this.tremor, strength * near));
        }
    }

    public float groundPitch() {
        return (float) (Math.sin(this.tremorTime * 47) * this.tremor * this.tremor * 3.2);
    }

    public float groundRoll() {
        return (float) (Math.sin(this.tremorTime * 39 + 1.7) * this.tremor * this.tremor * 2.6);
    }

    private void settleGround(double dt) {
        this.tremorTime += dt;
        this.tremor = Math.max(0, this.tremor - dt * 1.5);
    }

    /** The hull takes a hit. */
    public void onHullHit(float strength) {
        this.rollVel += (Math.random() - 0.5) * 60.0 * strength;
        this.pitchVel += (Math.random() - 0.4) * 40.0 * strength;
        this.yVel -= 1.0 * strength;
    }

    /** The sword comes across: the whole cab is thrown over with it. */
    public void onSwordStroke(boolean heavy, int side) {
        this.rollVel += side * (heavy ? 30.0 : 20.0);
        this.pitchVel += heavy ? 12.0 : 5.0;
        this.yVel -= heavy ? 0.8 : 0.4;
        this.fov += 2.5;
    }

    /** One round leaves the gun: the cab shudders and the view jerks up. */
    public void onShot() {
        this.pitchVel -= 9.0 + 5.0 * Math.random();
        this.rollVel += (Math.random() - 0.5) * 12.0;
        this.yVel -= 0.35;
        this.fov += 0.5;
    }

    @Override
    public void onLand(TitanEntity titan, double impactSpeed) {
        TitanGunFx.of(titan).addLanding((float) Math.clamp(impactSpeed / 20.0, 0.2, 2.0));
        if (isLocalPilot(titan)) {
            double k = Math.clamp(impactSpeed / 20.0, 0.2, 2.5);
            this.yVel -= 2.5 * k;
            this.pitchVel += 20.0 * k;
        }
    }

    // ------------------------------------------------------------ per-frame integration

    public void frame(float partialTick) {
        long now = System.nanoTime();
        double dt = this.lastNanos == 0 ? 0.0 : Math.min((now - this.lastNanos) / 1.0E9, 0.05);
        this.lastNanos = now;
        this.settleGround(dt);

        TitanEntity t = pilotedTitan();
        this.active = t != null;
        if (!this.active) {
            this.y = this.yVel = this.pitch = this.pitchVel = this.roll = this.rollVel = this.fov = 0.0;
            this.surge = this.swayX = 0;
            return;
        }

        // Weight sway: the cab rides on whichever leg is planted.
        float gait = Mth.lerp(partialTick, t.gaitPhaseO, t.gaitPhase);
        float amount = Mth.lerp(partialTick, t.gaitAmountO, t.gaitAmount);
        float speed = Mth.lerp(partialTick, t.speedNormO, t.speedNorm);
        double swayRoll = Mth.sin(gait) * 0.22 * amount;
        double swayY = -(1.0 - Math.abs(Mth.sin(gait))) * 0.012 * amount;

        // Underdamped springs read as mass: they overshoot a little and settle.
        step(dt, 140.0, 15.0, 0);
        step(dt, 90.0, 12.0, 1);
        step(dt, 80.0, 11.0, 2);

        this.fovTarget = 4.0 * Math.clamp((speed - 0.62) / 0.38, 0.0, 1.0); // opens up while sprinting
        this.fov += (this.fovTarget - this.fov) * Math.min(1.0, dt * 4.0);

        float follow = (float) (1 - Math.exp(-dt * 11));
        this.surge = Mth.lerp(follow, this.surge, this.targetSurge);
        this.swayX = Mth.lerp(follow, this.swayX, this.targetSway);
        this.swayRoll = swayRoll;
        this.swayY = swayY;
    }

    private double swayRoll, swayY;

    private void step(double dt, double k, double c, int which) {
        // semi-implicit Euler, substepped for stability at low framerates
        int n = Math.max(1, (int) Math.ceil(dt / 0.004));
        double h = dt / n;
        for (int i = 0; i < n; i++) {
            switch (which) {
                case 0 -> { this.yVel += (-k * this.y - c * this.yVel) * h; this.y += this.yVel * h; }
                case 1 -> { this.pitchVel += (-k * this.pitch - c * this.pitchVel) * h; this.pitch += this.pitchVel * h; }
                default -> { this.rollVel += (-k * this.roll - c * this.rollVel) * h; this.roll += this.rollVel * h; }
            }
        }
    }

    /** A short compression and rebound as the final latch catches. */
    public static float latchImpact(float ticksAfterLatch) {
        if (ticksAfterLatch < 0 || ticksAfterLatch >= 8) {
            return 0;
        }
        float t = ticksAfterLatch / 8;
        return Mth.sin(t * 2.0F * Mth.PI) * (1 - t) * (1 - t);
    }

    float cabinSurge() { return this.surge; }
    float cabinSway() { return this.swayX; }

    public boolean active() { return this.active; }
    public double yOffset() { return this.active ? this.y + this.swayY : 0.0; }
    public float pitchOffset() { return this.active ? (float) this.pitch : 0.0F; }
    public float rollOffset() { return this.active ? (float) (this.roll + this.swayRoll) : 0.0F; }
    public float fovOffset() { return this.active ? (float) this.fov : 0.0F; }
}
