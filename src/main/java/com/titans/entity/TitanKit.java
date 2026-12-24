package com.titans.entity;

import com.titans.weapon.Arsenal;
import com.titans.weapon.TitanSounds;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.projectile.Projectile;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import org.jspecify.annotations.Nullable;

/** The rest of the loadout, decided on the server: the vortex shield, electric smoke and the burst core. */
final class TitanKit {
    private final TitanEntity titan;
    /** The pilot is holding the shield up. */
    boolean shieldHeld;
    boolean smokeQueued, coreQueued;
    private int throwing;
    private Vec3 cloud = Vec3.ZERO;
    private int cloudTicks;

    TitanKit(TitanEntity titan) {
        this.titan = titan;
    }

    void tick(ServerLevel level) {
        TitanEntity t = this.titan;
        ServerPlayer pilot = t.canPilot() && t.getControllingPassenger() instanceof ServerPlayer p ? p : null;
        this.shield(level, pilot);
        this.smoke(level, pilot);
        this.core(pilot);
    }

    // ---------------------------------------------------------------------------------------------- vortex

    private void shield(ServerLevel level, @Nullable ServerPlayer pilot) {
        TitanEntity t = this.titan;
        boolean busy = t.reloadLeft() > 0 || t.strokeLeft() > 0;
        boolean up = t.vortexUp();
        float energy = t.vortexEnergy();
        boolean want = pilot != null && this.shieldHeld && !busy && (up ? energy > 0 : energy > 0.15F);
        if (want && !up) {
            t.weaponSound(TitanSounds.VORTEX_START.get(), 1.3F, 1.0F);
        }
        if (!want && up) {
            this.throwing = t.vortexCaught();
            t.weaponSound(TitanSounds.VORTEX_END.get(), 1.3F, this.throwing > 0 ? 0.8F : 1.1F);
            if (energy <= 0) {
                this.shieldHeld = false; // burnt out: the button has to be pressed again
            }
        }
        t.setVortex(want, Math.clamp(energy + (want ? -1.0F / Arsenal.VORTEX_TICKS : 1.0F / Arsenal.VORTEX_RECHARGE), 0.0F, 1.0F));
        if (want) {
            Vec3 look = pilot.getLookAngle();
            Vec3 centre = pilot.getEyePosition().add(look.scale(4.5));
            for (Projectile p : level.getEntitiesOfClass(Projectile.class, new AABB(centre, centre).inflate(6.5))) {
                if (p.getOwner() == pilot || p.getOwner() == t || p.getDeltaMovement().dot(look) > 0) {
                    continue;
                }
                this.swallow(level, p.position());
                com.titans.network.TitanAdvancements.grant(pilot, "vortex");
                p.discard();
            }
        } else if (this.throwing > 0 && pilot != null) {
            // everything caught goes back out through the crosshair
            for (int i = 0; i < 2 && this.throwing > 0; i++) {
                this.throwing--;
                t.throwBack(pilot);
            }
            t.setCaught(this.throwing);
        } else if (this.throwing == 0 && t.vortexCaught() > 0) {
            t.setCaught(0);
        }
    }

    private void swallow(ServerLevel level, Vec3 at) {
        this.titan.setCaught(Math.min(this.titan.vortexCaught() + 1, 40));
        level.sendParticles(ParticleTypes.ELECTRIC_SPARK, at.x, at.y, at.z, 8, 0.2, 0.2, 0.2, 0.3);
        this.titan.weaponSound(TitanSounds.VORTEX_CATCH.get(), 0.8F, 0.9F + this.titan.getRandom().nextFloat() * 0.3F);
    }

    /** True when the shield takes this blow: shots and missiles from in front, not fists. */
    boolean absorbs(ServerLevel level, DamageSource source) {
        if (!this.titan.vortexUp() || source.getSourcePosition() == null) {
            return false;
        }
        Vec3 to = source.getSourcePosition().subtract(this.titan.position().add(0, 6, 0));
        Vec3 look = this.titan.getControllingPassenger() instanceof LivingEntity p ? p.getLookAngle() : this.titan.getLookAngle();
        if (to.normalize().dot(look) < 0.25 || !(source.getDirectEntity() instanceof Projectile) && to.length() < 9) {
            return false;
        }
        this.swallow(level, this.titan.position().add(0, 6, 0).add(look.scale(3.4)));
        return true;
    }

    // ---------------------------------------------------------------------------------------------- electric smoke

    private void smoke(ServerLevel level, @Nullable ServerPlayer pilot) {
        TitanEntity t = this.titan;
        if (t.smokeWait() > 0) {
            t.setSmokeWait(t.smokeWait() - 1);
        }
        if (this.smokeQueued && pilot != null && t.smokeWait() == 0) {
            t.setSmokeWait(Arsenal.SMOKE_COOLDOWN);
            this.cloud = t.position();
            this.cloudTicks = Arsenal.SMOKE_TICKS;
            t.weaponSound(TitanSounds.SMOKE.get(), 2.0F, 1.0F);
        }
        this.smokeQueued = false;
        if (this.cloudTicks <= 0) {
            return;
        }
        int age = Arsenal.SMOKE_TICKS - this.cloudTicks--;
        double reach = Arsenal.SMOKE_RADIUS * Math.min(1, 0.35 + age / 14.0);
        var random = t.getRandom();
        for (int i = 0; i < (age < 16 ? 16 : 7); i++) {
            double a = random.nextDouble() * Math.PI * 2, r = reach * Math.sqrt(random.nextDouble());
            level.sendParticles(ParticleTypes.CAMPFIRE_COSY_SMOKE, true, true, this.cloud.x + Math.cos(a) * r, this.cloud.y + 0.3 + random.nextDouble() * 3.2,
                    this.cloud.z + Math.sin(a) * r, 0, Math.cos(a) * 0.05, 0.02, Math.sin(a) * 0.05, 1);
        }
        for (int i = 0; i < 3; i++) {
            double a = random.nextDouble() * Math.PI * 2, r = reach * Math.sqrt(random.nextDouble());
            level.sendParticles(ParticleTypes.ELECTRIC_SPARK, this.cloud.x + Math.cos(a) * r, this.cloud.y + random.nextDouble() * 4, this.cloud.z + Math.sin(a) * r, 5, 0.5, 0.5, 0.5, 0.5);
        }
        if (age % 8 == 0) {
            for (LivingEntity e : level.getEntitiesOfClass(LivingEntity.class, new AABB(this.cloud, this.cloud).inflate(reach, 5, reach), e -> e != t && e != pilot && e.isAlive())) {
                if (e.distanceToSqr(this.cloud) > (reach + 1) * (reach + 1) || t.isFriend(e)) {
                    continue;
                }
                e.damageCooldownTime = 0;
                e.hurtServer(level, pilot != null ? level.damageSources().playerAttack(pilot) : level.damageSources().lightningBolt(), 4);
                e.addEffect(new MobEffectInstance(MobEffects.SLOWNESS, 30, 2, false, false));
                if (e instanceof Mob mob) {
                    mob.setTarget(null); // it cannot see through the cloud
                }
            }
        }
    }

    // ---------------------------------------------------------------------------------------------- burst core

    private void core(@Nullable ServerPlayer pilot) {
        TitanEntity t = this.titan;
        if (t.coreLeft() > 0) {
            t.setCoreLeft(t.coreLeft() - 1);
            if (t.coreLeft() == 0) {
                t.weaponSound(TitanSounds.SPIN_DOWN.get(), 1.4F, 0.7F);
            }
        } else if (t.coreCharge() < 1) {
            t.setCoreCharge(Math.min(1, t.coreCharge() + 1.0F / Arsenal.CORE_BUILD_TICKS));
        }
        if (this.coreQueued && pilot != null && t.coreLeft() == 0 && t.coreCharge() >= 1) {
            t.setCoreCharge(0);
            t.setCoreLeft(Arsenal.CORE_TICKS);
            t.refillMagazine();
            t.weaponSound(TitanSounds.CORE.get(), 2.0F, 1.0F);
            com.titans.network.TitanAdvancements.grant(pilot, "core");
        }
        this.coreQueued = false;
    }

    /** Dealing damage builds the core. */
    void dealt(Entity victim, float damage) {
        if (victim instanceof LivingEntity && this.titan.coreLeft() == 0) {
            this.titan.setCoreCharge(Math.min(1, this.titan.coreCharge() + damage / 900.0F));
        }
    }
}
