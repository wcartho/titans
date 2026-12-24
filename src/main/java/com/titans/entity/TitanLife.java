package com.titans.entity;

import com.titans.TitanConfig;
import com.titans.network.TitanEvents;
import com.titans.weapon.Arsenal;
import com.titans.weapon.TitanSounds;
import com.titans.weapon.Xo16;
import java.util.ArrayDeque;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.BlockParticleOption;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.chat.Component;
import net.minecraft.network.protocol.game.ClientboundSetEntityMotionPacket;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.tags.BlockTags;
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.monster.Enemy;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.gamerules.GameRules;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;

/**
 * What a Titan does beyond being driven, decided on the server: burning out and blowing up, throwing its pilot clear,
 * landing from orbit, trampling what is underfoot, felling trees, and looking after itself while its pilot is away.
 */
final class TitanLife {
    private static final double DROP_SPEED = 2.9;
    private static final float DOOMED_HEALTH = 0.18F;
    private static final int DOOMED_TICKS = 200;
    private static final double SIGHT = 40;

    private final TitanEntity titan;
    private @org.jspecify.annotations.Nullable UUID owner;
    /** What an empty Titan does: follow its pilot, hold its ground, or go after anything hostile in sight. */
    enum Order { FOLLOW, GUARD, HUNT }

    private Order order = Order.FOLLOW;
    private LivingEntity target;
    private int nextAct = 100;
    private int actEnds;
    private int lonely;
    private int salute = -1;
    private int detonateIn = -1;
    private int treesThisSecond;
    private int clock;
    private int armedSince;

    TitanLife(TitanEntity titan) {
        this.titan = titan;
    }

    @org.jspecify.annotations.Nullable UUID owner() {
        return this.owner;
    }

    int orderId() {
        return this.order.ordinal();
    }

    void restore(@org.jspecify.annotations.Nullable UUID owner, int order) {
        this.owner = owner;
        this.order = Order.values()[Math.clamp(order, 0, Order.values().length - 1)];
    }

    void claim(Player player) {
        this.owner = player.getUUID();
    }

    /** The next order: follow, hold, hunt, and round again. */
    void cycleOrders(Player player) {
        this.claim(player);
        this.order = Order.values()[(this.order.ordinal() + 1) % Order.values().length];
        if (player instanceof ServerPlayer sp) {
            sp.sendSystemMessage(Component.translatable("hud.titans." + this.order.name().toLowerCase(java.util.Locale.ROOT)), true);
            com.titans.network.TitanAdvancements.grant(sp, "orders");
        }
        this.titan.weaponSound(SoundEvents.NOTE_BLOCK_CHIME.value(), 1.0F, 1.0F + 0.25F * this.order.ordinal());
        this.salute = 4;
    }

    private double sight() {
        return this.order == Order.HUNT ? SIGHT * 2 : SIGHT;
    }

    /** The pilot has just stepped out. */
    void pilotLeft(Player pilot) {
        this.claim(pilot);
        this.salute = 24;
        this.nextAct = 200;
    }

    void tick(ServerLevel level) {
        this.clock++;
        this.titan.autoInput = null;
        this.titan.autoFire = null;
        if (this.clock % 20 == 0) {
            this.treesThisSecond = 0;
        }
        int since = this.titan.stateTicks();
        switch (this.titan.state()) {
            case DROPPING -> {
                this.fall(level);
                return;
            }
            case LANDED -> {
                if (since >= TitanState.LANDED_TICKS) {
                    this.titan.setState(TitanState.NORMAL);
                    this.salute = 12;
                }
                return;
            }
            case DOOMED -> this.burnDown(level, since);
            default -> { }
        }
        if (this.titan.isAlive()) {
            this.trample(level);
            if (this.titan.isVehicle() || this.titan.simulatedPilot) {
                this.titan.setAct(0);
                this.titan.setArmed(false);
                this.lonely = 0;
                if (this.titan.state() == TitanState.RESTING) {
                    this.titan.setState(TitanState.NORMAL);
                }
            } else {
                this.think(level);
            }
        }
    }

    // ================================================================================================== doomed

    /** True when the blow should doom the Titan and not kill it. */
    boolean dooms(float damage) {
        return this.titan.state() != TitanState.DOOMED && damage >= this.titan.getHealth();
    }

    void doom() {
        this.titan.setHealth(this.titan.getMaxHealth() * DOOMED_HEALTH);
        this.titan.setState(TitanState.DOOMED);
        this.titan.weaponSound(SoundEvents.GENERIC_EXPLODE.value(), 2.0F, 0.7F);
        this.titan.weaponSound(TitanSounds.ALARM.get(), 1.6F, 1.0F);
    }

    private void burnDown(ServerLevel level, int since) {
        if (this.detonateIn > 0 && --this.detonateIn == 0) {
            this.titan.setHealth(0);
            this.titan.die(level.damageSources().generic());
            return;
        }
        if (since % 26 == 25) {
            this.titan.weaponSound(TitanSounds.ALARM.get(), 1.4F, 1.0F);
        }
        float left = this.titan.getHealth() - this.titan.getMaxHealth() * DOOMED_HEALTH / DOOMED_TICKS;
        if (left <= 0) {
            this.titan.setHealth(0);
            this.titan.die(level.damageSources().generic());
        } else {
            this.titan.setHealth(left);
        }
    }

    /** Throws the pilot straight up out of the hatch. A doomed Titan goes off right after. */
    void eject(ServerPlayer pilot) {
        com.titans.network.TitanAdvancements.grant(pilot, "eject");
        Vec3 up = this.titan.position().add(0, TitanEntity.HEIGHT + 0.6, 0);
        this.titan.endAccess();
        TitanEvents.dismount(pilot);
        if (pilot.getAbilities().flying) { // a creative pilot who flew to the hatch would hang in the air right above it
            pilot.getAbilities().flying = false;
            pilot.onUpdateAbilities();
        }
        pilot.teleportTo(up.x, up.y, up.z);
        double yaw = Math.toRadians(this.titan.getYRot());
        pilot.setDeltaMovement(Math.sin(yaw) * 0.35, 2.6, -Math.cos(yaw) * 0.35);
        pilot.connection.send(new ClientboundSetEntityMotionPacket(pilot));
        pilot.resetFallDistance();
        pilot.addEffect(new MobEffectInstance(MobEffects.SLOW_FALLING, 260, 0, false, false));
        pilot.addEffect(new MobEffectInstance(MobEffects.RESISTANCE, 80, 4, false, false));
        ServerLevel level = (ServerLevel) this.titan.level();
        level.sendParticles(ParticleTypes.CAMPFIRE_COSY_SMOKE, up.x, up.y, up.z, 30, 0.6, 0.3, 0.6, 0.06);
        level.sendParticles(ParticleTypes.FLAME, up.x, up.y, up.z, 40, 0.4, 0.2, 0.4, 0.12);
        level.playSound(null, up.x, up.y, up.z, TitanSounds.THRUSTER.get(), SoundSource.PLAYERS, 2.0F, 1.35F);
        if (this.titan.state() == TitanState.DOOMED) {
            this.detonateIn = 26;
        }
    }

    /** The Titan is gone for good: its pilot has to wait for the next one to be built. */
    private void markLost(ServerLevel level) {
        int seconds = TitanEntity.cfg(TitanConfig.REBUILD_SECONDS);
        if (this.owner != null && seconds > 0 && level.getPlayerByUUID(this.owner) instanceof ServerPlayer owner && !owner.hasInfiniteMaterials()) {
            owner.setData(com.titans.TitansMod.READY_AT, level.getGameTime() + seconds * 20L);
            owner.sendSystemMessage(Component.translatable("hud.titans.lost", seconds));
        }
    }

    /** The reactor goes. Harmless to blocks unless configured otherwise. */
    void explode(ServerLevel level) {
        this.markLost(level);
        Vec3 at = this.titan.position().add(0, 3.5, 0);
        level.explode(this.titan, at.x, at.y, at.z, (float) TitanEntity.cfg(TitanConfig.REACTOR_POWER), false,
                TitanEntity.cfg(TitanConfig.MISSILES_BREAK_BLOCKS) ? Level.ExplosionInteraction.TNT : Level.ExplosionInteraction.NONE);
        for (int i = 0; i < 5; i++) {
            RandomSource r = this.titan.getRandom();
            level.sendParticles(ParticleTypes.EXPLOSION_EMITTER, at.x + r.nextGaussian() * 1.8, at.y + r.nextGaussian() * 2, at.z + r.nextGaussian() * 1.8, 1, 0, 0, 0, 0);
        }
        level.sendParticles(ParticleTypes.LAVA, at.x, at.y, at.z, 60, 1.5, 2, 1.5, 0.4);
        level.sendParticles(ParticleTypes.CAMPFIRE_SIGNAL_SMOKE, at.x, at.y, at.z, 50, 1.6, 2.2, 1.6, 0.05);
        level.sendParticles(new BlockParticleOption(ParticleTypes.BLOCK, net.minecraft.world.level.block.Blocks.IRON_BLOCK.defaultBlockState()),
                at.x, at.y, at.z, 160, 1.6, 2.4, 1.6, 0.6);
        level.playSound(null, at.x, at.y, at.z, SoundEvents.GENERIC_EXPLODE.value(), SoundSource.NEUTRAL, 8.0F, 0.5F);
    }

    // ================================================================================================== Titanfall

    private void fall(ServerLevel level) {
        Vec3 from = this.titan.position();
        this.titan.setDeltaMovement(0, -DROP_SPEED, 0);
        this.titan.move(net.minecraft.world.entity.MoverType.SELF, new Vec3(0, -DROP_SPEED, 0));
        this.titan.needsSync = true;
        if (this.clock % 2 == 0) {
            HitResult ground = level.clip(new ClipContext(from, from.add(0, -260, 0), ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, this.titan));
            Vec3 at = ground.getLocation();
            double r = 1.2 + 2.6 * Math.abs(Math.sin(this.clock * 0.2));
            for (int i = 0; i < 14; i++) {
                double a = i * Math.PI / 7 + this.clock * 0.05;
                level.sendParticles(ParticleTypes.SOUL_FIRE_FLAME, true, true, at.x + Math.cos(a) * r, at.y + 0.1, at.z + Math.sin(a) * r, 1, 0, 0, 0, 0);
            }
            for (int i = 0; i < 10; i++) {
                level.sendParticles(ParticleTypes.END_ROD, true, true, at.x, at.y + i * 2.2 + (this.clock % 8) * 0.27, at.z, 1, 0.02, 0, 0.02, 0);
            }
        }
        if (this.titan.verticalCollisionBelow || this.titan.onGround()) {
            this.land(level);
        } else if (from.y < level.getMinY() - 20) {
            this.titan.discard();
        }
    }

    private void land(ServerLevel level) {
        Vec3 at = this.titan.position();
        this.titan.setDeltaMovement(Vec3.ZERO);
        this.titan.setState(TitanState.LANDED);
        for (LivingEntity e : level.getEntitiesOfClass(LivingEntity.class, this.titan.getBoundingBox().inflate(7, 2, 7), e -> e != this.titan)) {
            Vec3 away = new Vec3(e.getX() - at.x, 0, e.getZ() - at.z);
            double close = 1 - Math.clamp((away.length() - 2) / 7, 0.0, 1.0);
            if (close <= 0) {
                continue;
            }
            Player caller = this.owner == null ? null : level.getPlayerByUUID(this.owner);
            if (e != caller) {
                e.hurtServer(level, caller == null ? level.damageSources().mobAttack(this.titan) : level.damageSources().playerAttack(caller),
                        (float) (close > 0.95 ? 200 : 30 * close));
            }
            Vec3 push = (away.lengthSqr() < 1.0E-4 ? new Vec3(1, 0, 0) : away.normalize()).scale(1.3 * close);
            e.setDeltaMovement(e.getDeltaMovement().add(push.x, 0.55 * close, push.z));
            e.needsSync = true;
            if (e instanceof ServerPlayer p) {
                p.connection.send(new ClientboundSetEntityMotionPacket(p));
            }
        }
        BlockState ground = level.getBlockState(BlockPos.containing(at.x, at.y - 0.3, at.z));
        if (!ground.isAir()) {
            for (int i = 0; i < 48; i++) {
                double a = i * Math.PI / 24;
                level.sendParticles(new BlockParticleOption(ParticleTypes.DUST_PILLAR, ground), true, true, at.x + Math.cos(a) * 2.4, at.y + 0.2, at.z + Math.sin(a) * 2.4,
                        3, 0.4, 0.1, 0.4, 0.3);
                level.sendParticles(ParticleTypes.CAMPFIRE_COSY_SMOKE, true, true, at.x + Math.cos(a) * 3, at.y + 0.3, at.z + Math.sin(a) * 3,
                        0, Math.cos(a) * 0.22, 0.03, Math.sin(a) * 0.22, 1);
            }
        }
        level.sendParticles(ParticleTypes.EXPLOSION_EMITTER, at.x, at.y + 0.5, at.z, 1, 0, 0, 0, 0);
        this.titan.wreckage().slam(level, 6.5);
        if (this.owner != null && level.getPlayerByUUID(this.owner) instanceof ServerPlayer caller) {
            this.titan.radio(caller, "landed", 0);
        }
        level.playSound(null, at.x, at.y, at.z, com.titans.weapon.TitanSounds.TITANFALL_IMPACT.get(), SoundSource.NEUTRAL, 6.0F, 1.0F);
        level.playSound(null, at.x, at.y, at.z, SoundEvents.GENERIC_EXPLODE.value(), SoundSource.NEUTRAL, 3.0F, 0.55F);
    }

    // ================================================================================================== underfoot

    /** One foot comes down. */
    void stomp(ServerLevel level, boolean leftFoot, float intensity) {
        double yaw = Math.toRadians(this.titan.yBodyRot);
        double side = leftFoot ? 0.95 : -0.95;
        Vec3 move = this.titan.travelled();
        Vec3 ahead = move.horizontalDistance() > 0.02 ? new Vec3(move.x, 0, move.z).normalize().scale(1.7) : Vec3.ZERO;
        Vec3 foot = this.titan.position().add(Math.cos(yaw) * side, 0, Math.sin(yaw) * side).add(ahead);
        AABB sole = new AABB(foot.x - 1.1, foot.y - 0.5, foot.z - 1.1, foot.x + 1.1, foot.y + 1.6, foot.z + 1.1);
        for (LivingEntity e : level.getEntitiesOfClass(LivingEntity.class, sole, e -> this.underfoot(e))) {
            this.hit(level, e, (float) TitanEntity.cfg(TitanConfig.STOMP_DAMAGE) * Math.clamp(intensity, 0.5F, 1.2F));
            level.playSound(null, e.getX(), e.getY(), e.getZ(), SoundEvents.PLAYER_ATTACK_KNOCKBACK, SoundSource.NEUTRAL, 1.0F, 0.6F);
        }
        this.titan.wreckage().crush(level, foot);
        BlockState ground = level.getBlockState(BlockPos.containing(foot.x, foot.y - 0.3, foot.z));
        if (!ground.isAir()) {
            level.sendParticles(new BlockParticleOption(ParticleTypes.BLOCK, ground), foot.x, foot.y + 0.1, foot.z, (int) (14 * intensity), 0.7, 0.05, 0.7, 0.12);
            for (int i = 0; i < 8; i++) {
                double a = i * Math.PI / 4;
                level.sendParticles(ParticleTypes.DUST_PLUME, foot.x + Math.cos(a) * 0.9, foot.y + 0.1, foot.z + Math.sin(a) * 0.9, 0, Math.cos(a) * 0.12, 0.02, Math.sin(a) * 0.12, intensity);
            }
        }
    }

    private boolean underfoot(LivingEntity e) {
        return e != this.titan && e.isAlive() && !this.titan.hasPassenger(e) && !(e instanceof TitanEntity) && !e.isSpectator()
                && !(e.getUUID().equals(this.owner)) && !(e instanceof net.minecraft.world.entity.TamableAnimal pet && pet.isTame());
    }

    private void hit(ServerLevel level, LivingEntity e, float damage) {
        e.hurtServer(level, this.titan.getControllingPassenger() instanceof Player p ? level.damageSources().playerAttack(p)
                : level.damageSources().mobAttack(this.titan), damage);
    }

    /** Runs down whatever is in the way at speed, and pushes through trees. */
    private void trample(ServerLevel level) {
        double dx = this.titan.travelled().x, dz = this.titan.travelled().z;
        Vec3 intent = this.titan.getDeltaMovement();
        double speed = Math.max(Math.sqrt(dx * dx + dz * dz), intent.horizontalDistance()) * 20;
        Vec3 wish = this.pilotWish();
        if (speed > 7) {
            Vec3 way = new Vec3(dx, 0, dz).normalize();
            for (LivingEntity e : level.getEntitiesOfClass(LivingEntity.class, this.titan.getBoundingBox().inflate(0.7, 0, 0.7), this::underfoot)) {
                this.hit(level, e, (float) (speed * 0.9));
                e.setDeltaMovement(way.x * speed * 0.09, 0.4, way.z * speed * 0.09);
                e.needsSync = true;
            }
        }
        // leaning on a trunk counts too: the pilot's own game stops the Titan there, and the server only sees it stand still
        boolean pushing = this.titan.horizontalCollision || speed > 1.2 || wish != null;
        if (pushing && TitanEntity.cfg(TitanConfig.FELL_TREES) && level.getGameRules().get(GameRules.MOB_GRIEFING)) {
            Vec3 way = wish != null ? wish : new Vec3(dx, 0, dz);
            if (way.lengthSqr() < 1.0E-5) {
                way = Vec3.directionFromRotation(0, this.titan.getYRot());
            }
            this.pushThrough(level, way.normalize());
        }
    }

    /** The way the pilot is steering, or null with no keys held or nobody at the controls. */
    private @org.jspecify.annotations.Nullable Vec3 pilotWish() {
        if (!this.titan.canPilot() || !(this.titan.getControllingPassenger() instanceof ServerPlayer pilot)) {
            return null;
        }
        var keys = pilot.getLastClientInput();
        double forward = (keys.forward() ? 1 : 0) - (keys.backward() ? 1 : 0), left = (keys.left() ? 1 : 0) - (keys.right() ? 1 : 0);
        if (forward == 0 && left == 0) {
            return null;
        }
        double yaw = Math.toRadians(this.titan.getYRot());
        return new Vec3(left * Math.cos(yaw) - forward * Math.sin(yaw), 0, forward * Math.cos(yaw) + left * Math.sin(yaw)).normalize();
    }

    void pushThrough(ServerLevel level, Vec3 way) {
        AABB reach = this.titan.getBoundingBox().inflate(0.75, 0, 0.75).move(way.scale(0.6)).setMinY(this.titan.getY() + 0.1);
        int leaves = 0;
        for (BlockPos pos : BlockPos.betweenClosed(BlockPos.containing(reach.minX, reach.minY, reach.minZ), BlockPos.containing(reach.maxX, reach.maxY, reach.maxZ))) {
            BlockState state = level.getBlockState(pos);
            if (state.is(BlockTags.LOGS)) {
                if (this.treesThisSecond < 3 && TitanFallingTree.fell(level, pos.immutable(), way)) {
                    this.treesThisSecond++;
                    if (this.titan.getControllingPassenger() instanceof ServerPlayer driver) {
                        com.titans.network.TitanAdvancements.grant(driver, "timber");
                    }
                    return;
                }
            } else if (state.is(BlockTags.LEAVES) && leaves < 24) {
                leaves++;
                level.destroyBlock(pos, false);
            }
        }
    }

    // ================================================================================================== on its own

    private void think(ServerLevel level) {
        TitanEntity t = this.titan;
        Player pilot = this.owner == null ? null : level.getPlayerByUUID(this.owner);
        if (this.clock % 10 == 0 || this.target != null && !this.target.isAlive()) {
            this.target = this.findTarget(level);
        }
        boolean calm = this.target == null && t.state() != TitanState.DOOMED;
        if (this.target != null) {
            this.fight();
        } else {
            t.setArmed(false);
            if (t.ammo() < Xo16.MAGAZINE / 2 && t.reloadLeft() == 0) {
                t.pilotReloadQueued = true;
            }
        }
        boolean walking = false;
        if (this.order == Order.FOLLOW && pilot != null && !pilot.isPassenger() && t.state() != TitanState.DOOMED) {
            Vec3 to = pilot.position().subtract(t.position());
            double far = to.horizontalDistance();
            boolean going = t.getDeltaMovement().horizontalDistance() > 0.05;
            if (far > (going ? 7 : 13) && far < 96) {
                walking = true;
                if (this.target == null) {
                    this.face(to, 5, 0);
                }
                // steer in the torso's own frame, so it can keep shooting while it walks
                Vec3 local = new Vec3(to.x, 0, to.z).normalize().yRot(t.getYRot() * Mth.DEG_TO_RAD);
                double turnFirst = this.target == null && local.z < 0.6 ? 0.15 : 1;
                t.autoInput = new Vec3(local.x * turnFirst, 0, local.z * turnFirst);
                t.pilotSprint = far > 22 && this.target == null;
            }
        }
        Player near = level.getNearestPlayer(t, 14);
        this.lonely = near != null || !calm || walking ? 0 : this.lonely + 1;
        if (t.state() == TitanState.RESTING && this.lonely == 0) {
            t.setState(TitanState.NORMAL);
            t.weaponSound(TitanSounds.SERVO.get(), 0.9F, 0.8F);
            this.nextAct = 60;
        } else if (t.state() == TitanState.NORMAL && this.lonely > 900) {
            t.setState(TitanState.RESTING);
            t.weaponSound(TitanSounds.SERVO.get(), 0.9F, 0.65F);
        }
        this.passTime(calm && !walking && t.state() == TitanState.NORMAL && t.access() == TitanAccess.READY, near);
    }

    /** Picks something to do now and then. The clients animate it (IdleActs). */
    private void passTime(boolean free, Player near) {
        TitanEntity t = this.titan;
        if (this.salute > 0 && --this.salute == 0 && free) {
            this.act(4);
            return;
        }
        if (!free) {
            t.setAct(0);
            this.nextAct = Math.max(this.nextAct, 60);
            return;
        }
        if (t.act() != 0) {
            if (--this.actEnds <= 0) {
                t.setAct(0);
                this.nextAct = 110 + t.getRandom().nextInt(200);
            }
        } else if (--this.nextAct <= 0) {
            boolean watched = near != null && near.getUUID().equals(this.owner) && near.isCrouching();
            int[] choices = {1, 1, 2, 3, 5};
            this.act(watched ? 4 : choices[t.getRandom().nextInt(choices.length)]);
        }
    }

    private static final int[] ACT_TICKS = {0, 150, 130, 84, 68, 92};

    void act(int act) {
        this.titan.setAct(act);
        this.actEnds = ACT_TICKS[act];
        this.titan.weaponSound(TitanSounds.SERVO.get(), 0.35F, 0.9F + this.titan.getRandom().nextFloat() * 0.3F);
    }

    private LivingEntity findTarget(ServerLevel level) {
        if (!TitanEntity.cfg(TitanConfig.AUTO_TITAN) || this.titan.state() == TitanState.DOOMED || this.titan.state() == TitanState.RESTING && this.clock % 40 != 0) {
            return null;
        }
        Vec3 eye = this.titan.position().add(0, 6.4, 0);
        LivingEntity best = null;
        double nearest = this.sight();
        for (LivingEntity e : level.getEntitiesOfClass(LivingEntity.class, this.titan.getBoundingBox().inflate(this.sight(), 14, this.sight()), e -> e instanceof Enemy && e.isAlive() && !e.isInvisible())) {
            double d = e.distanceTo(this.titan) - (e == this.target ? 6 : 0);
            if (d < nearest && level.clip(new ClipContext(eye, e.getEyePosition(), ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, this.titan)).getType() == HitResult.Type.MISS) {
                nearest = d;
                best = e;
            }
        }
        return best;
    }

    private void fight() {
        TitanEntity t = this.titan;
        if (t.state() == TitanState.RESTING) {
            t.setState(TitanState.NORMAL);
        }
        if (!t.armed()) {
            this.armedSince = this.clock;
        }
        t.setArmed(true);
        t.setAct(0);
        Vec3 eye = t.position().add(0, 6.4, 0);
        Vec3 to = this.target.getBoundingBox().getCenter().subtract(eye);
        float off = this.face(to, 7, 6);
        double far = to.horizontalDistance();
        if (this.order == Order.HUNT && far > 22 && off < 60) {
            // hunting: close the distance, turning first and walking in the torso's own frame
            Vec3 local = new Vec3(to.x, 0, to.z).normalize().yRot(t.getYRot() * Mth.DEG_TO_RAD);
            double turnFirst = local.z < 0.6 ? 0.15 : 1;
            t.autoInput = new Vec3(local.x * turnFirst, 0, local.z * turnFirst);
            t.pilotSprint = far > 45;
        }
        if (far < Arsenal.SWORD_REACH - 1.5 && off < 40 && t.strokeWait() == 0 && t.strokeLeft() == 0 && this.target.getHealth() > 14) {
            t.autoStroke = true;
        }
        if (off < 5 && this.clock - this.armedSince > 16 && t.reloadLeft() == 0) {
            // three-second bursts with a breath between them
            if (this.clock % 80 < 56) {
                t.autoFire = to.normalize();
            }
        }
    }

    /** Turns toward a direction. Returns how many degrees are left. */
    private float face(Vec3 to, float turn, float tilt) {
        TitanEntity t = this.titan;
        float yaw = (float) Math.toDegrees(Math.atan2(-to.x, to.z));
        float pitch = tilt == 0 ? 0 : (float) -Math.toDegrees(Math.atan2(to.y, to.horizontalDistance()));
        float left = Mth.wrapDegrees(yaw - t.getYRot());
        t.setYRot(t.getYRot() + Math.clamp(left, -turn, turn));
        t.setXRot(t.getXRot() + Math.clamp(pitch - t.getXRot(), -6.0F, 6.0F));
        t.yHeadRot = t.getYRot();
        return Math.abs(left);
    }

    static Set<BlockPos> connectedTree(ServerLevel level, BlockPos start, List<BlockPos> leaves) {
        Set<BlockPos> logs = new HashSet<>();
        ArrayDeque<BlockPos> queue = new ArrayDeque<>();
        queue.add(start);
        logs.add(start);
        while (!queue.isEmpty() && logs.size() < TitanFallingTree.MOST_LOGS) {
            BlockPos p = queue.poll();
            for (BlockPos q : BlockPos.betweenClosed(p.offset(-1, -1, -1), p.offset(1, 1, 1))) {
                if (!logs.contains(q) && level.getBlockState(q).is(BlockTags.LOGS) && q.closerThan(start, 34)) {
                    BlockPos i = q.immutable();
                    logs.add(i);
                    queue.add(i);
                }
            }
        }
        Set<BlockPos> seen = new HashSet<>();
        ArrayDeque<BlockPos> edge = new ArrayDeque<>(logs);
        java.util.Map<BlockPos, Integer> dist = new java.util.HashMap<>();
        for (BlockPos l : logs) {
            dist.put(l, 0);
        }
        while (!edge.isEmpty() && leaves.size() < 420) {
            BlockPos p = edge.poll();
            int d = dist.get(p);
            if (d >= 5) {
                continue;
            }
            for (net.minecraft.core.Direction dir : net.minecraft.core.Direction.values()) {
                BlockPos q = p.relative(dir);
                if (seen.add(q) && !logs.contains(q) && TitanFallingTree.grown(level.getBlockState(q))) {
                    leaves.add(q);
                    dist.put(q, d + 1);
                    edge.add(q);
                }
            }
        }
        return logs;
    }
}
