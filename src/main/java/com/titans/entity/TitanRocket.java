package com.titans.entity;

import com.titans.TitanConfig;
import com.titans.weapon.TitanSounds;
import java.util.UUID;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.projectile.Projectile;
import net.minecraft.world.entity.projectile.ProjectileUtil;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;

/** A shoulder missile: leaves the tube on its booster, then lights its motor and steers onto the lock. */
public class TitanRocket extends Projectile {
    private static final int BOOST = 4;
    private static final int LIFE = 110;
    private static final double TOP_SPEED = 2.3;
    /** Degrees per tick. */
    private static final double TURN = 9.5;

    private UUID lock;
    private Vec3 aim;
    private double weave;
    /** Ticks since launch. */
    private int flight;

    public TitanRocket(EntityType<? extends TitanRocket> type, Level level) {
        super(type, level);
        this.setNoGravity(true);
    }

    void launch(LivingEntity pilot, Entity target, Vec3 aimPoint, Vec3 velocity) {
        this.setOwner(pilot);
        this.lock = target == null ? null : target.getUUID();
        this.aim = aimPoint;
        this.weave = this.random.nextDouble() * Math.PI * 2;
        this.setDeltaMovement(velocity);
    }

    @Override
    protected void defineSynchedData(SynchedEntityData.Builder builder) {
    }

    @Override
    protected boolean canHitEntity(Entity entity) {
        Entity pilot = this.getOwner();
        return super.canHitEntity(entity) && !(entity instanceof TitanRocket) && entity != pilot
                && (pilot == null || entity != pilot.getVehicle());
    }

    @Override
    public void tick() {
        super.tick();
        this.flight++;
        Vec3 from = this.position();
        if (this.level() instanceof ServerLevel level) {
            HitResult hit = ProjectileUtil.getHitResultOnMoveVector(this, this::canHitEntity);
            if (hit.getType() != HitResult.Type.MISS || this.flight > LIFE) {
                if (hit instanceof net.minecraft.world.phys.EntityHitResult struck) {
                    // the warhead itself, on top of the blast
                    struck.getEntity().hurtServer(level, level.damageSources().explosion(this, this.getOwner()), 10);
                }
                this.detonate(level, hit.getType() == HitResult.Type.MISS ? from : hit.getLocation());
                return;
            }
            this.steer(level);
        } else {
            this.trail(from);
        }
        Vec3 v = this.getDeltaMovement();
        this.setPos(from.add(v));
        this.updateRotation();
    }

    private void steer(ServerLevel level) {
        Vec3 v = this.getDeltaMovement();
        double speed = v.length();
        Vec3 heading = v.scale(1 / Math.max(speed, 1.0E-6));
        if (this.flight > BOOST) {
            Entity target = this.lock == null ? null : level.getEntity(this.lock);
            if (target != null && target.isAlive()) {
                // lead a moving target a little
                double time = target.position().distanceTo(this.position()) / Math.max(speed, 0.5);
                this.aim = target.getBoundingBox().getCenter().add(target.getDeltaMovement().scale(Math.min(time, 10)));
            }
            if (this.aim != null) {
                Vec3 to = this.aim.subtract(this.position());
                double distance = to.length();
                // slow enough to make the turn it needs, flat out once it is lined up
                double aligned = Math.max(0, heading.dot(to.normalize()));
                double wanted = Math.min(TOP_SPEED, 0.75 + distance * 0.05 * aligned + 0.6 * aligned);
                speed += Math.clamp(wanted - speed, -0.22, 0.2);
                Vec3 want = to.normalize();
                // each missile corkscrews on its own until it closes in
                double wander = 0.16 * Math.clamp((distance - 6) / 24, 0.0, 1.0);
                Vec3 side = want.cross(new Vec3(0, 1, 0));
                side = side.lengthSqr() < 1.0E-4 ? new Vec3(1, 0, 0) : side.normalize();
                Vec3 up = side.cross(want);
                double phase = this.weave + this.flight * 0.55;
                want = want.add(side.scale(Math.cos(phase) * wander)).add(up.scale(Math.sin(phase) * wander)).normalize();
                double angle = Math.acos(Math.clamp(heading.dot(want), -1.0, 1.0));
                double turn = Math.toRadians(TURN) * (distance < 14 ? 2.6 : 1.3);
                if (angle > 1.0E-3) {
                    double part = Math.min(1, turn / angle);
                    heading = heading.scale(1 - part).add(want.scale(part)).normalize();
                }
                if (distance < 1.4) {
                    this.detonate(level, this.position());
                    return;
                }
            }
        }
        this.setDeltaMovement(heading.scale(speed));
        this.needsSync = true;
    }

    private void detonate(ServerLevel level, Vec3 at) {
        Entity pilot = this.getOwner();
        for (LivingEntity near : level.getEntitiesOfClass(LivingEntity.class, this.getBoundingBox().inflate(6))) {
            near.damageCooldownTime = 0; // every missile of the salvo counts
        }
        level.explode(this, level.damageSources().explosion(this, pilot), null, at, (float) TitanEntity.cfg(TitanConfig.MISSILE_POWER), false,
                TitanEntity.cfg(TitanConfig.MISSILES_BREAK_BLOCKS) ? Level.ExplosionInteraction.TNT : Level.ExplosionInteraction.NONE);
        this.discard();
    }

    private void trail(Vec3 from) {
        Vec3 v = this.getDeltaMovement();
        Vec3 tail = from.subtract(v.normalize().scale(0.5));
        boolean lit = this.flight > BOOST;
        for (int i = 0; i < 3; i++) {
            Vec3 p = tail.add(v.scale(i / 3.0));
            this.level().addParticle(lit ? ParticleTypes.WHITE_SMOKE : ParticleTypes.SMOKE, true, true, p.x, p.y, p.z,
                    (this.random.nextDouble() - 0.5) * 0.03, 0.01, (this.random.nextDouble() - 0.5) * 0.03);
        }
        if (this.flight == BOOST + 1) {
            this.level().playLocalSound(from.x, from.y, from.z, TitanSounds.ROCKET_MOTOR.get(), SoundSource.NEUTRAL, 1.6F,
                    0.92F + this.random.nextFloat() * 0.16F, false);
        }
    }

    @Override
    public boolean shouldRenderAtSqrDistance(double distance) {
        return distance < 160 * 160;
    }

    @Override
    public boolean shouldBeSaved() {
        return false;
    }
}

