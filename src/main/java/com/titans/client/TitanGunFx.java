package com.titans.client;

import com.titans.entity.TitanEntity;
import com.titans.weapon.Arsenal;
import com.titans.weapon.Xo16;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.WeakHashMap;
import net.minecraft.util.Mth;
import net.minecraft.world.phys.Vec3;

/**
 * Per-titan client state of the gun: the springs that give it weight (recoil, lag behind the aim), the feed wheel,
 * the bolt, the muzzle flash, spent casings and tracers. Updated once per rendered frame from the synced weapon state.
 */
public final class TitanGunFx {
    private static final Map<TitanEntity, TitanGunFx> ALL = new WeakHashMap<>();

    public static TitanGunFx of(TitanEntity titan) {
        return ALL.computeIfAbsent(titan, t -> new TitanGunFx());
    }

    // ---- springs. Each is (position, velocity); stiffness/damping are tuned for a heavy weapon.
    /** Gun pushed back along its barrel (m). */
    public float kick, kickVel;
    /** Muzzle climb (degrees, positive = up). */
    public float climb, climbVel;
    /** Sideways muzzle drift (degrees, positive = to the pilot's left). */
    public float drift, driftVel;
    /** The gun trails the aim: angular lag behind the torso (degrees). */
    public float lagYaw, lagYawVel, lagPitch, lagPitchVel;
    /** Shoulder rock: extra torso pitch from the recoil (degrees). */
    public float rock, rockVel;
    /** Vertical bob of the arm from footfalls (m). */
    public float bob, bobVel;

    public float bolt;           // 0..1 slide of the bolt
    public float boltSpeed;
    /** Rounds the belt has fed, how much of the last step it still has to go, and how many rounds are left on it. */
    public float fed, feedLag;
    public int rounds = 40;
    private float sinceReload = 9;
    public float flash;          // 1 at the shot, decays quickly
    /** 1 when a round has just struck something, for the reticle. */
    public float hitMarker;
    public int flashSeed;
    public float heat;           // 0..1, tints the barrel and drives vent steam
    /** 0 hanging low at the hip, 1 raised and aimed. */
    public float ready;
    /** 0..1: carrying the gun low across the body while running. */
    public float sprint;
    /** 0..1: how far into the reload choreography (gun canted, left hand on the magazine). */
    public float reloadBlend;
    /** Distance to whatever the crosshair is on, so the barrel converges there (metres, smoothed). */
    public float targetDistance = 45;
    /** Heavy landing: the arm sinks and rebounds. */
    public float land, landVel;
    /** 1 when the Titan is posed for onlookers, 0 for its own pilot's cabin. Eases while climbing in or out. */
    public float external = 1;
    /** The bolt stays back when the magazine is empty. */
    public boolean boltLocked;
    private float lastReload = -1;
    /**
     * Seconds into the reload, -1 when there is none. Runs on the frame clock: the server's countdown arrives unevenly,
     * so it only steers this, and the motion never stutters.
     */
    public float reloadClock = -1;
    /** Where the blade has just been, newest last: stroke seconds, then its middle and its tip in the Titan's model space. */
    final java.util.ArrayDeque<float[]> swordTrail = new java.util.ArrayDeque<>();
    /** The same for the sword stroke and the missile salvo. */
    public float strokeClock = -1, salvoClock = -1;
    private float lastParry = -1;
    /** 0..1 how far the blade is out in the hand, and how far it is raised to block. */
    public float blade, guard;
    /** How far the sword is still held out on the side of its last cut (1 just after it, 0 back in the middle), and what it was when the present cut began. */
    public float sideRest, startRest;
    private float restHold;
    /** Seconds the sword stays on its side after a cut, and how long it then takes to come back. */
    private static final float REST_HOLD = 1.1F, REST_RETURN = 0.9F;
    /** Down on a knee, power gone, attention on someone: smoothed for the rig. */
    public float kneel, collapse, lookYaw, lookPitch;
    /** The hull knocked by a hit, degrees. */
    public float flinchPitch, flinchPitchVel, flinchRoll, flinchRollVel;
    private float lastHealth = -1;
    private int lastTick = -1;
    private com.titans.entity.TitanState lastState;
    /** The left palm out with the vortex in it. */
    public float vortex;
    /** Thruster fire, 0..1: jumps up with a dash, fades with it. */
    public float thrust;

    public Vec3 muzzleWorld = Vec3.ZERO;
    public Vec3 muzzleDir = new Vec3(0, 0, 1);
    public Vec3 ejectWorld = Vec3.ZERO;
    public Vec3 ejectDir = new Vec3(-1, 0, 0);

    /** Dev harness: hold the gun as if a pilot were aboard. */
    static boolean forceReady;

    public final List<Casing> casings = new ArrayList<>();
    public final List<Tracer> tracers = new ArrayList<>();

    private int lastShots = Integer.MIN_VALUE;
    private long lastNanos;
    private float lastYaw, lastPitch;
    private boolean haveAim;
    private float lastFootfall;

    public static final class Casing {
        public Vec3 pos, vel;
        public float spin, tumble, age;
    }

    /** An empty drum thrown aside: falls, rings on the ground, rolls out and is gone after a while. */
    public static final class Drum {
        private static final float LIFE = 9, RADIUS = 0.40F;
        public Vec3 pos, vel;
        public final org.joml.Quaternionf rotation;
        private final org.joml.Vector3f spin = new org.joml.Vector3f(2.5F, 0.8F, -4.5F);
        float age;
        private boolean landed;
        final boolean empty;

        Drum(Vec3 pos, org.joml.Quaternionf rotation, Vec3 vel, boolean empty) {
            this.empty = empty;
            this.pos = pos;
            this.rotation = rotation;
            this.vel = vel;
        }

        /** Sinks out of sight at the end of its life. */
        double sink() {
            return Math.max(0, this.age - LIFE + 1) * 1.1;
        }

        void tick(TitanEntity titan, float dt) {
            this.age += dt;
            this.vel = this.vel.add(0, -24.0 * dt, 0);
            Vec3 next = this.pos.add(this.vel.scale(dt));
            var hit = titan.level().clip(new net.minecraft.world.level.ClipContext(this.pos, next.add(0, -RADIUS, 0),
                    net.minecraft.world.level.ClipContext.Block.COLLIDER, net.minecraft.world.level.ClipContext.Fluid.NONE, titan));
            if (hit.getType() != net.minecraft.world.phys.HitResult.Type.MISS && this.vel.y < 0) {
                next = new Vec3(next.x, hit.getLocation().y + RADIUS, next.z);
                double impact = -this.vel.y;
                if (!this.landed) {
                    this.landed = true;
                    for (int i = 0; i < 6; i++) {
                        var r = titan.getRandom();
                        titan.level().addParticle(net.minecraft.core.particles.ParticleTypes.SMOKE, next.x + (r.nextDouble() - 0.5) * 0.7, next.y - 0.35, next.z + (r.nextDouble() - 0.5) * 0.7,
                                (r.nextDouble() - 0.5) * 0.12, 0.01 + r.nextDouble() * 0.02, (r.nextDouble() - 0.5) * 0.12);
                    }
                }
                this.vel = new Vec3(this.vel.x * 0.72, impact > 1.5 ? impact * 0.30 : 0, this.vel.z * 0.72);
                // on its side it can only roll: the drum's axis lies down and the spin follows the travel
                org.joml.Vector3f axis = this.rotation.transform(new org.joml.Vector3f(0, 0, 1));
                org.joml.Vector3f flat = new org.joml.Vector3f(axis.x, 0, axis.z);
                if (flat.lengthSquared() > 1.0E-4F) {
                    org.joml.Quaternionf lie = new org.joml.Quaternionf().rotationTo(axis, flat.normalize());
                    this.rotation.premul(new org.joml.Quaternionf().slerp(lie, impact > 1.5 ? 0.45F : 0.25F));
                }
                this.spin.lerp(new org.joml.Vector3f((float) this.vel.z / RADIUS, 0, (float) -this.vel.x / RADIUS), 0.6F);
            }
            this.pos = next;
            float speed = this.spin.length();
            if (speed > 0.05F) {
                this.rotation.premul(new org.joml.Quaternionf().rotationAxis(speed * dt, new org.joml.Vector3f(this.spin).normalize())).normalize();
            }
        }
    }

    public final List<Drum> drums = new ArrayList<>();
    /** Set as the hand lets go; the renderer, which knows where the hand is, throws the drum. */
    boolean tossDrum;

    public static final class Tracer {
        public final Vec3 from, to;
        public float age;

        Tracer(Vec3 from, Vec3 to) {
            this.from = from;
            this.to = to;
        }
    }

    public void addTracer(Vec3 hit) {
        this.tracers.add(new Tracer(this.muzzleWorld, hit));
        if (this.tracers.size() > 24) {
            this.tracers.remove(0);
        }
    }

    /** Called once per rendered frame for each visible titan. */
    public void update(TitanEntity titan, float partialTick) {
        long now = System.nanoTime();
        float dt = this.lastNanos == 0 ? 0 : Math.min((now - this.lastNanos) / 1.0E9F, 0.05F);
        this.lastNanos = now;
        if (dt <= 0) {
            return;
        }

        int shots = titan.shotCount();
        if (this.lastShots == Integer.MIN_VALUE) {
            this.lastShots = shots;
        }
        int fired = Math.clamp(shots - this.lastShots, 0, 4);
        this.lastShots = shots;
        float spin = titan.gunSpin();
        for (int i = 0; i < fired; i++) {
            this.onShot(titan);
        }

        // Aim lag: the torso follows the mouse instantly, the heavy gun does not.
        float yaw = titan.getYRot(partialTick);
        float pitch = titan.getXRot(partialTick);
        if (!this.haveAim) {
            this.lastYaw = yaw;
            this.lastPitch = pitch;
            this.haveAim = true;
        }
        float dyaw = Mth.wrapDegrees(yaw - this.lastYaw);
        float dpitch = pitch - this.lastPitch;
        this.lastYaw = yaw;
        this.lastPitch = pitch;
        // turning right (yaw increasing in Minecraft) drags the muzzle to the left of the new heading, and so on
        this.lagYawVel += Math.clamp(dyaw, -20, 20) * 2.4F;
        this.lagPitchVel += Math.clamp(dpitch, -20, 20) * -2.1F;

        // a living weapon never sits perfectly still: slow sway and breathing of the heavy arm
        float time = titan.tickCount + partialTick;
        this.lagYawVel += (float) Math.sin(time * 0.071) * 0.35F;
        this.lagPitchVel += (float) Math.sin(time * 0.093 + 1.3) * 0.28F;

        spring(dt, 150, 15, 0, 1);   // kick
        spring(dt, 95, 9, 1, 1);     // climb
        spring(dt, 85, 8, 2, 1);     // drift
        spring(dt, 40, 6.5F, 3, 1);  // lag yaw: soft and heavy
        spring(dt, 46, 7, 4, 1);     // lag pitch
        spring(dt, 70, 8, 5, 1);     // rock
        spring(dt, 120, 12, 6, 1);   // bob

        // carry: run with the gun low across the body, dash tightens it further
        float fast = titan.speedNorm > 0.76F && titan.onGround() ? 1.0F : 0.0F;
        this.sprint += (Math.max(fast, titan.dashLean > 0.2F ? 1.0F : 0.0F) - this.sprint) * (1.0F - (float) Math.exp(-dt * (fast > this.sprint ? 5.0F : 3.0F)));

        // reload choreography: the gun cants toward the left hand, which takes the magazine
        if (titan.reloadLeft() > 0) {
            float server = this.reloadSeconds(titan, partialTick);
            if (this.reloadClock < 0) {
                this.reloadClock = server < 0.3F ? 0 : server;
            } else {
                float error = server - this.reloadClock - dt;
                this.reloadClock += Math.abs(error) > 0.35F ? error + dt : dt * Math.clamp(1 + error * 1.5F, 0.8F, 1.2F);
            }
        } else if (this.reloadClock >= 0) {
            this.reloadClock = this.reloadClock > Xo16Rig.DONE - 0.4F && this.reloadClock + dt < 3.0F ? this.reloadClock + dt : -1;
        }
        float sec = this.reloadClock;
        float strokeBefore = this.strokeClock, salvoBefore = this.salvoClock;
        this.strokeClock = follow(this.strokeClock, titan.strokeLeft(), titan.strokeTotal(), partialTick, dt);
        this.salvoClock = follow(this.salvoClock, titan.salvoLeft(), Arsenal.SALVO_TICKS, partialTick, dt);
        boolean mine = TitanCamera.pilotedTitan() == titan;
        boolean heavy = titan.bladeOut();
        this.blade += ((heavy ? 1 : 0) - this.blade) * (1 - (float) Math.exp(-dt * (heavy ? 9 : 7)));
        this.guard += ((titan.blocking() ? 1 : 0) - this.guard) * (1 - (float) Math.exp(-dt * (titan.blocking() ? 16 : 9)));
        if (!heavy) {
            this.sideRest = this.startRest = 0;
        } else if (strokeBefore < 0 && this.strokeClock >= 0) {
            this.startRest = this.sideRest;
        } else if (strokeBefore >= 0 && this.strokeClock < 0) {
            this.sideRest = 1;
            this.restHold = 0;
        } else if (this.strokeClock < 0) {
            // left alone for a moment, or put up to block, the sword comes back to the middle
            this.restHold += dt;
            if (this.guard > 0.25F) {
                this.sideRest -= this.sideRest * (1 - (float) Math.exp(-dt * 9));
            } else if (this.restHold > REST_HOLD) {
                this.sideRest = Math.max(0, this.sideRest - dt / REST_RETURN);
            }
        }
        if (mine && !heavy && crossed(strokeBefore, this.strokeClock, SwordMove.GRAB)) {
            TitanCamera.INSTANCE.onReloadBeat(0.5F);
        }
        if (mine && crossed(strokeBefore, this.strokeClock, (heavy ? SwordMove.B_STRIKE : SwordMove.STRIKE) - 0.03F)) {
            TitanCamera.INSTANCE.onSwordStroke(heavy, heavy && Math.floorMod(titan.strokeCount() - 1, 2) == 1 ? -1 : 1);
        }
        float parry = titan.parrySeconds(partialTick);
        if (mine && parry >= 0 && (this.lastParry < 0 || parry < this.lastParry)) {
            TitanCamera.INSTANCE.onSwordStroke(true, titan.parrySide());
        }
        this.lastParry = parry;
        for (int i = 0; mine && i < Arsenal.ROCKETS; i++) {
            if (crossed(salvoBefore, this.salvoClock, (Arsenal.FIRST_ROCKET + i * Arsenal.ROCKET_INTERVAL) / 20.0F)) {
                TitanCamera.INSTANCE.onReloadBeat(0.55F);
            }
        }
        this.condition(titan, partialTick, dt, mine);
        this.vortex += ((titan.vortexUp() ? 1 : 0) - this.vortex) * (1 - (float) Math.exp(-dt * (titan.vortexUp() ? 15 : 8)));
        float burning = Math.clamp(titan.dashLean * 1.5F, 0.0F, 1.0F);
        this.thrust += (burning - this.thrust) * (1.0F - (float) Math.exp(-dt * (burning > this.thrust ? 40.0F : 9.0F)));
        float envelope = 0;
        if (sec >= 0) {
            float in = Math.clamp(sec / 0.35F, 0.0F, 1.0F);
            float out = Math.clamp((Xo16Rig.DONE + 0.05F - sec) / 0.5F, 0.0F, 1.0F);
            envelope = Math.min(in * in * (3 - 2 * in), out * out * (3 - 2 * out));
            // physical beats of the clip: the release, the new magazine seating, the charging handle
            if (this.lastReload < Xo16Rig.TOSS && this.lastReload >= 0 && sec >= Xo16Rig.TOSS) {
                this.tossDrum = true;
            }
            for (float[] beat : Xo16Rig.BEATS) {
                if (this.lastReload < beat[0] && sec >= beat[0]) {
                    this.kickVel += 0.8F * beat[1];
                    this.rockVel += 3.0F * beat[1];
                    if (TitanCamera.pilotedTitan() == titan) {
                        TitanCamera.INSTANCE.onReloadBeat(beat[1]);
                    }
                }
            }
        }
        this.lastReload = sec;
        this.reloadBlend += (envelope - this.reloadBlend) * (1.0F - (float) Math.exp(-dt * 14.0F));
        this.boltLocked = titan.ammo() == 0 && titan.reloadLeft() == 0;

        // where the crosshair lands: the local pilot looks at it, so the barrel can converge on it
        var mc = net.minecraft.client.Minecraft.getInstance();
        if (mc.player != null && mc.player.getVehicle() == titan) {
            Vec3 eye = mc.player.getEyePosition(partialTick);
            Vec3 look = mc.player.getViewVector(partialTick);
            var hit = titan.level().clip(new net.minecraft.world.level.ClipContext(eye, eye.add(look.scale(90)),
                    net.minecraft.world.level.ClipContext.Block.COLLIDER, net.minecraft.world.level.ClipContext.Fluid.NONE, titan));
            float distance = hit.getType() == net.minecraft.world.phys.HitResult.Type.MISS ? 90.0F : (float) hit.getLocation().distanceTo(eye);
            this.targetDistance += (Math.clamp(distance, 14.0F, 90.0F) - this.targetDistance) * (1.0F - (float) Math.exp(-dt * 9.0F));
        }

        // landings
        spring(dt, 130, 9, 7, 1);

        boolean firstPerson = mc.options.getCameraType().isFirstPerson();
        boolean aboard = mc.player != null && mc.player.getVehicle() == titan;
        float outside = aboard && firstPerson ? 0 : 1;
        this.external = !firstPerson ? 1 : this.external + (outside - this.external) * (1.0F - (float) Math.exp(-dt * 5.0F));

        // raise the gun once the pilot has control, lower it when they climb out
        float up = forceReady || titan.armed() || titan.canPilot() && titan.isVehicle() ? 1.0F : 0.0F;
        this.ready += (up - this.ready) * (1.0F - (float) Math.exp(-dt * (up > this.ready ? 2.2F : 3.5F)));

        this.lagYaw = Math.clamp(this.lagYaw, -9.0F, 9.0F);
        this.lagPitch = Math.clamp(this.lagPitch, -7.0F, 7.0F);

        // mechanisms
        // one shot, one round: the belt is snatched along by its own length each time
        this.feedLag *= (float) Math.exp(-dt * 19.0F);
        this.sinceReload = this.reloadClock >= 0 ? 0 : this.sinceReload + dt;
        this.rounds = titan.ammo() == 0 && this.sinceReload > 0 && this.sinceReload < 0.4F ? 40 : titan.ammo();
        if (this.boltSpeed != 0 || this.bolt > 0) {
            this.bolt = Math.max(0, this.bolt - dt * 9.0F);
        }
        this.flash = Math.max(0, this.flash - dt * 12.0F);
        this.hitMarker = Math.max(0, this.hitMarker - dt * 5.5F);
        this.heat = Math.clamp(this.heat + (fired > 0 ? 0.02F * fired : 0) - dt * 0.12F, 0, 1);

        // a hot barrel breathes smoke
        if (this.heat > 0.3F && this.flash < 0.05F && this.muzzleWorld != Vec3.ZERO
                && titan.getRandom().nextFloat() < this.heat * dt * 18.0F) {
            titan.level().addParticle(net.minecraft.core.particles.ParticleTypes.SMOKE, this.muzzleWorld.x, this.muzzleWorld.y, this.muzzleWorld.z,
                    this.muzzleDir.x * 0.05, 0.03 + titan.getRandom().nextFloat() * 0.03, this.muzzleDir.z * 0.05);
        }

        for (int i = this.drums.size() - 1; i >= 0; i--) {
            this.drums.get(i).tick(titan, dt);
            if (this.drums.get(i).age > Drum.LIFE) {
                this.drums.remove(i);
            }
        }

        // casings and tracers
        for (int i = this.casings.size() - 1; i >= 0; i--) {
            Casing c = this.casings.get(i);
            c.age += dt;
            c.vel = c.vel.add(0, -22.0 * dt, 0).scale(1.0 - 0.4 * dt);
            c.pos = c.pos.add(c.vel.scale(dt));
            c.tumble += c.spin * dt;
            if (c.age > 1.2F) {
                this.casings.remove(i);
            }
        }
        for (int i = this.tracers.size() - 1; i >= 0; i--) {
            Tracer t = this.tracers.get(i);
            t.age += dt;
            if (t.age > 0.12F) {
                this.tracers.remove(i);
            }
        }
    }

    /** Follows the Titan's health and larger state. */
    private void condition(TitanEntity titan, float partialTick, float dt, boolean mine) {
        var state = titan.state();
        int since = titan.stateTicks();
        float down = switch (state) {
            case LANDED -> 1 - Xo16Rig.ease((since - 18) / 26.0F);
            case RESTING -> 1;
            case DROPPING -> 0.30F;
            default -> 0;
        };
        float rate = state == com.titans.entity.TitanState.LANDED && since < 18 ? 22 : state == com.titans.entity.TitanState.LANDED ? 12 : 2.4F;
        this.kneel += (down - this.kneel) * (1 - (float) Math.exp(-dt * rate));
        this.collapse = titan.isDeadOrDying() ? Xo16Rig.ease((titan.deathTime + partialTick) / 20.0F) : 0;
        if (this.lastState == com.titans.entity.TitanState.DROPPING && state == com.titans.entity.TitanState.LANDED) {
            TitanCamera.INSTANCE.shakeGround(titan.position(), 1.35, 60);
        }
        this.lastState = state;

        float health = titan.getHealth();
        if (this.lastHealth >= 0 && health < this.lastHealth - 1.5F) {
            float blow = Math.clamp((this.lastHealth - health) / 30.0F, 0.15F, 1.3F);
            this.flinchPitchVel += (titan.getRandom().nextFloat() - 0.35F) * 90 * blow;
            this.flinchRollVel += (titan.getRandom().nextFloat() - 0.5F) * 130 * blow;
            if (mine) {
                TitanCamera.INSTANCE.onHullHit(blow);
            }
        }
        this.lastHealth = health;
        int steps = Math.max(1, (int) Math.ceil(dt / 0.008F));
        for (int i = 0; i < steps; i++) {
            float h = dt / steps;
            this.flinchPitchVel += (-90 * this.flinchPitch - 9 * this.flinchPitchVel) * h;
            this.flinchPitch += this.flinchPitchVel * h;
            this.flinchRollVel += (-80 * this.flinchRoll - 8 * this.flinchRollVel) * h;
            this.flinchRoll += this.flinchRollVel * h;
        }

        // an empty Titan pays attention to whoever stands near it
        float wantYaw = 0, wantPitch = 0;
        if (!titan.isVehicle() && !titan.armed() && !titan.isDeadOrDying() && titan.act() != IdleActs.SURVEY && titan.act() != IdleActs.CHECK_GUN
                && titan.act() != IdleActs.FLEX_HAND && state != com.titans.entity.TitanState.DROPPING) {
            var near = titan.level().getNearestPlayer(titan, 12);
            if (near != null) {
                Vec3 to = near.getEyePosition(partialTick).subtract(titan.getPosition(partialTick).add(0, 6.6 - 1.4 * this.kneel, 0));
                float yaw = Mth.wrapDegrees((float) Math.toDegrees(Math.atan2(-to.x, to.z)) - titan.getYRot(partialTick));
                if (Math.abs(yaw) < 110) {
                    wantYaw = -Math.clamp(yaw, -48.0F, 48.0F);
                    wantPitch = Math.clamp((float) -Math.toDegrees(Math.atan2(to.y, Math.max(1.5, to.horizontalDistance()))), -20.0F, 48.0F);
                }
            }
        }
        this.lookYaw += (wantYaw - this.lookYaw) * (1 - (float) Math.exp(-dt * 2.6F));
        this.lookPitch += (wantPitch - this.lookPitch) * (1 - (float) Math.exp(-dt * 2.6F));

        if (titan.tickCount != this.lastTick) {
            this.lastTick = titan.tickCount;
            if (!mine || !net.minecraft.client.Minecraft.getInstance().options.getCameraType().isFirstPerson()) {
                TitanDamage.tick(titan); // its own smoke would drift through the cabin
            }
        }
    }

    private static boolean crossed(float before, float now, float beat) {
        return before >= 0 && before < beat && now >= beat;
    }

    /** Runs a clock on frame time, steered by the server's countdown. */
    private static float follow(float clock, int left, int total, float partialTick, float dt) {
        if (left <= 0) {
            return clock >= 0 && clock > total / 20.0F - 0.4F && clock + dt < total / 20.0F ? clock + dt : -1;
        }
        float server = (total - left + partialTick) / 20.0F;
        if (clock < 0) {
            return server < 0.3F ? 0 : server;
        }
        float error = server - clock - dt;
        return Math.abs(error) > 0.35F ? server : clock + dt * Math.clamp(1 + error * 1.5F, 0.8F, 1.2F);
    }

    /** Kicks everything for one round. */
    private void onShot(TitanEntity titan) {
        this.kickVel += 2.3F;
        this.climbVel += 24.0F + 8.0F * titan.getRandom().nextFloat();
        this.driftVel += (titan.getRandom().nextFloat() - 0.5F) * 26.0F;
        this.rockVel += 6.0F;
        this.bolt = 1.0F;
        this.fed = (this.fed + 1) % 360;
        this.feedLag = Math.min(1.0F, this.feedLag + 1);
        this.flash = 1.0F;
        this.flashSeed = titan.getRandom().nextInt();
        if (TitanCamera.pilotedTitan() == titan) {
            TitanCamera.INSTANCE.onShot();
        }
        Casing c = new Casing();
        c.pos = this.ejectWorld;
        Vec3 side = this.ejectDir;
        c.vel = side.scale(5.5 + titan.getRandom().nextDouble() * 2.5).add(0, 4.0 + titan.getRandom().nextDouble() * 2.0, 0)
                .add(titan.getDeltaMovement());
        c.spin = 18 + titan.getRandom().nextFloat() * 20;
        this.casings.add(c);
        if (this.casings.size() > 40) {
            this.casings.remove(0);
        }
    }

    public void addLanding(float strength) {
        this.landVel -= 2.4F * strength;
        this.kickVel += 0.5F * strength;
    }

    public void addFootfall(float intensity) {
        this.bobVel -= 0.35F + 0.45F * intensity;
    }

    public float reloadSeconds(TitanEntity titan, float partialTick) {
        return Math.max(0, Xo16.RELOAD_TICKS - titan.reloadLeft() + (titan.reloadLeft() > 0 ? partialTick : 0)) / 20.0F;
    }

    private void spring(float dt, float k, float c, int which, float unused) {
        int n = Math.max(1, (int) Math.ceil(dt / 0.004F));
        float h = dt / n;
        for (int i = 0; i < n; i++) {
            switch (which) {
                case 0 -> { this.kickVel += (-k * this.kick - c * this.kickVel) * h; this.kick += this.kickVel * h; }
                case 1 -> { this.climbVel += (-k * this.climb - c * this.climbVel) * h; this.climb += this.climbVel * h; }
                case 2 -> { this.driftVel += (-k * this.drift - c * this.driftVel) * h; this.drift += this.driftVel * h; }
                case 3 -> { this.lagYawVel += (-k * this.lagYaw - c * this.lagYawVel) * h; this.lagYaw += this.lagYawVel * h; }
                case 4 -> { this.lagPitchVel += (-k * this.lagPitch - c * this.lagPitchVel) * h; this.lagPitch += this.lagPitchVel * h; }
                case 5 -> { this.rockVel += (-k * this.rock - c * this.rockVel) * h; this.rock += this.rockVel * h; }
                case 7 -> { this.landVel += (-k * this.land - c * this.landVel) * h; this.land += this.landVel * h; }
                default -> { this.bobVel += (-k * this.bob - c * this.bobVel) * h; this.bob += this.bobVel * h; }
            }
        }
    }
}
