package com.titans.entity;

import com.titans.TitanConfig;
import com.titans.network.TitanEvents;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import com.titans.network.TitanPayloads;
import com.titans.weapon.Arsenal;
import com.titans.weapon.TitanSounds;
import com.titans.weapon.Xo16;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.EntityHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.entity.projectile.ProjectileUtil;
import net.neoforged.neoforge.network.PacketDistributor;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.tags.DamageTypeTags;
import net.minecraft.util.Mth;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.damagesource.DamageTypes;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityDimensions;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.HumanoidArm;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.MoverType;
import net.minecraft.world.entity.ai.attributes.AttributeSupplier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.entity.vehicle.DismountHelper;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.common.ModConfigSpec;
import org.joml.Vector3f;
import org.joml.Vector3fc;
import org.jspecify.annotations.Nullable;

/**
 * The titan. One class runs on both sides:
 *  - while piloted, the pilot's client simulates movement (like vanilla boats/horses) for zero input lag,
 *    and the server receives the resulting position;
 *  - while empty, the server simulates it (it just settles with friction and gravity).
 *
 * Yaw model: getYRot() is the torso / aim direction and follows the pilot's mouse 1:1.
 * yBodyRot is the legs, which lag behind and get dragged along when the torso twists too far.
 */
public class TitanEntity extends LivingEntity {
    public static final float WIDTH = 3.0F;
    public static final float HEIGHT = 8.0F;
    /** Where the pilot sits, relative to the titan's feet, in the torso's facing frame. */
    public static final double COCKPIT_UP = 5.70;
    public static final double COCKPIT_FORWARD = 0.18;
    private static final EntityDataAccessor<Integer> ACCESS = SynchedEntityData.defineId(TitanEntity.class, EntityDataSerializers.INT);
    private static final EntityDataAccessor<Long> ACCESS_START = SynchedEntityData.defineId(TitanEntity.class, EntityDataSerializers.LONG);
    private static final EntityDataAccessor<Vector3fc> OUTSIDE_ANCHOR = SynchedEntityData.defineId(TitanEntity.class, EntityDataSerializers.VECTOR3);
    private static final EntityDataAccessor<Integer> AMMO = SynchedEntityData.defineId(TitanEntity.class, EntityDataSerializers.INT);
    private static final EntityDataAccessor<Integer> RELOAD_LEFT = SynchedEntityData.defineId(TitanEntity.class, EntityDataSerializers.INT);
    private static final EntityDataAccessor<Float> SPIN = SynchedEntityData.defineId(TitanEntity.class, EntityDataSerializers.FLOAT);
    /** Counts rounds fired. Clients react to every change by playing the shot. */
    private static final EntityDataAccessor<Integer> SHOTS = SynchedEntityData.defineId(TitanEntity.class, EntityDataSerializers.INT);
    /** Ticks left of the missile salvo and of the sword stroke, and until either can be used again. */
    private static final EntityDataAccessor<Integer> SALVO_LEFT = SynchedEntityData.defineId(TitanEntity.class, EntityDataSerializers.INT);
    private static final EntityDataAccessor<Integer> SALVO_WAIT = SynchedEntityData.defineId(TitanEntity.class, EntityDataSerializers.INT);
    private static final EntityDataAccessor<Integer> STROKE_LEFT = SynchedEntityData.defineId(TitanEntity.class, EntityDataSerializers.INT);
    private static final EntityDataAccessor<Integer> STROKE_WAIT = SynchedEntityData.defineId(TitanEntity.class, EntityDataSerializers.INT);
    private static final EntityDataAccessor<Long> PARRY_AT = SynchedEntityData.defineId(TitanEntity.class, EntityDataSerializers.LONG);
    private static final EntityDataAccessor<Integer> PARRY_SIDE = SynchedEntityData.defineId(TitanEntity.class, EntityDataSerializers.INT);
    private static final EntityDataAccessor<Integer> STROKES = SynchedEntityData.defineId(TitanEntity.class, EntityDataSerializers.INT);
    private static final EntityDataAccessor<Boolean> BLADE = SynchedEntityData.defineId(TitanEntity.class, EntityDataSerializers.BOOLEAN);
    private static final EntityDataAccessor<Boolean> BLOCK = SynchedEntityData.defineId(TitanEntity.class, EntityDataSerializers.BOOLEAN);
    private static final EntityDataAccessor<Boolean> VORTEX = SynchedEntityData.defineId(TitanEntity.class, EntityDataSerializers.BOOLEAN);
    private static final EntityDataAccessor<Float> VORTEX_ENERGY = SynchedEntityData.defineId(TitanEntity.class, EntityDataSerializers.FLOAT);
    private static final EntityDataAccessor<Integer> CAUGHT = SynchedEntityData.defineId(TitanEntity.class, EntityDataSerializers.INT);
    private static final EntityDataAccessor<Integer> SMOKE_WAIT = SynchedEntityData.defineId(TitanEntity.class, EntityDataSerializers.INT);
    private static final EntityDataAccessor<Float> CORE_CHARGE = SynchedEntityData.defineId(TitanEntity.class, EntityDataSerializers.FLOAT);
    private static final EntityDataAccessor<Integer> CORE_LEFT = SynchedEntityData.defineId(TitanEntity.class, EntityDataSerializers.INT);
    private static final EntityDataAccessor<Integer> STATE = SynchedEntityData.defineId(TitanEntity.class, EntityDataSerializers.INT);
    private static final EntityDataAccessor<Long> STATE_START = SynchedEntityData.defineId(TitanEntity.class, EntityDataSerializers.LONG);
    /** What an empty Titan is up to (IdleActs), since when, and whether it has its gun up. */
    private static final EntityDataAccessor<Integer> ACT = SynchedEntityData.defineId(TitanEntity.class, EntityDataSerializers.INT);
    private static final EntityDataAccessor<Long> ACT_START = SynchedEntityData.defineId(TitanEntity.class, EntityDataSerializers.LONG);
    private static final EntityDataAccessor<Boolean> ARMED = SynchedEntityData.defineId(TitanEntity.class, EntityDataSerializers.BOOLEAN);
    private static final double DT = 0.05; // seconds per tick

    /** Hook the client installs so footfalls/dashes can drive the cockpit camera without common code touching client classes. */
    public interface PilotFeedback {
        void onFootfall(TitanEntity titan, float intensity);
        void onDash(TitanEntity titan, double localX, double localZ);
        void onLand(TitanEntity titan, double impactSpeed);
    }
    public static PilotFeedback pilotFeedback = null;

    // ---- pilot input, written by the client tick handler on the pilot's machine ----
    public boolean pilotSprint;
    /** Server side: trigger held and reload requested by the pilot (set from network messages). */
    public boolean pilotFireHeld;
    public boolean pilotReloadQueued;
    public boolean pilotSalvoQueued;
    public boolean pilotStrokeQueued;
    /** Sword mode: the right button is held, and how many ticks a click still counts for. */
    private boolean pilotBlockHeld, wasFireHeld;
    private int strokeBuffer;
    private long bladeSince;
    /** Orders the Titan gives itself while empty: where to walk, where to shoot, whether to swing. */
    @Nullable Vec3 autoInput;
    @Nullable Vec3 autoFire;
    boolean autoStroke;
    private final TitanLife life = new TitanLife(this);
    private final Wreckage wreck = new Wreckage(this);

    Wreckage wreckage() {
        return this.wreck;
    }
    private final TitanKit kit = new TitanKit(this);
    private final java.util.List<Entity> locks = new java.util.ArrayList<>();
    private Vec3 salvoAim = Vec3.ZERO;
    private int fireCooldown;
    private boolean dryFired;
    public boolean pilotDashQueued;
    /** Test seam: behave as if piloted without a real rider (the server never simulates a ridden titan). */
    public boolean simulatedPilot;
    public Vec3 simulatedInput = Vec3.ZERO;

    // ---- dash state (simulated on the authoritative side) ----
    private float dashCharges = -1; // -1 = not yet initialised from config
    private int dashRechargeDelay;
    private int glideTicks;

    // ---- gait (computed on every side from observed motion, no sync needed) ----
    /** Progress of the current step, 0..1. */
    private double strideAccum;
    private int stepCount;
    public float gaitPhase, gaitPhaseO;          // radians; a footfall lands on every multiple of PI
    public float gaitAmount, gaitAmountO;        // 0..1 how much the walk cycle is expressed (eases in/out)
    public float speedNorm, speedNormO;          // horizontal speed / sprint speed
    /** Travel direction in the frame of the legs (x left, z forward), up to unit length, smoothed. */
    public float moveX, moveXO, moveZ, moveZO;
    /** How far the pelvis turns toward a sideways or diagonal direction of travel, degrees. */
    public float hipYaw, hipYawO;
    /** Blocks per footstep, smoothed. The legs place the feet by it, so planted feet do not slide. */
    public float stride = 3.0F, strideO = 3.0F;
    /** 0 on the ground .. 1 airborne. */
    public float airborne, airborneO;
    /** Knees giving under a landing, metres, and its velocity. */
    public float crouch, crouchO;
    private float crouchVel;
    private boolean turningInPlace;
    /** Fastest descent since leaving the ground, blocks per second. */
    private float peakFall;
    public float dashLean, dashLeanO;            // decays after a dash, drives the forward lean
    private boolean wasOnGround = true;
    private double lastVerticalSpeed;
    private boolean accessSoundPlayed;

    public TitanEntity(EntityType<? extends TitanEntity> type, Level level) {
        super(type, level);
        this.yBodyRot = this.getYRot();
    }

    public static AttributeSupplier.Builder createAttributes() {
        return LivingEntity.createLivingAttributes()
                .add(Attributes.MAX_HEALTH, 500.0)
                .add(Attributes.ARMOR, 20.0)
                .add(Attributes.KNOCKBACK_RESISTANCE, 1.0)
                .add(Attributes.STEP_HEIGHT, 2.0);
    }

    static double cfg(ModConfigSpec.DoubleValue v) {
        return TitanConfig.SPEC.isLoaded() ? v.get() : v.getDefault();
    }

    /** Settings the tests pin down, since the config file is not loaded in a test server. */
    private static final java.util.Map<ModConfigSpec.ConfigValue<?>, Object> PINNED = new java.util.concurrent.ConcurrentHashMap<>();

    public static <T> void pin(ModConfigSpec.ConfigValue<T> value, T pinned) {
        PINNED.put(value, pinned);
    }

    public static void unpinAll() {
        PINNED.clear();
    }

    static boolean cfg(ModConfigSpec.BooleanValue v) {
        Object pinned = PINNED.get(v);
        if (pinned != null) {
            return (Boolean) pinned;
        }
        return TitanConfig.SPEC.isLoaded() ? v.get() : v.getDefault();
    }

    static int cfg(ModConfigSpec.IntValue v) {
        Object pinned = PINNED.get(v);
        if (pinned != null) {
            return (Integer) pinned;
        }
        return TitanConfig.SPEC.isLoaded() ? v.get() : v.getDefault();
    }

    // ------------------------------------------------------------------ embark / riding

    @Override
    protected void defineSynchedData(SynchedEntityData.Builder builder) {
        super.defineSynchedData(builder);
        builder.define(ACCESS, TitanAccess.READY.ordinal());
        builder.define(ACCESS_START, 0L);
        builder.define(OUTSIDE_ANCHOR, new Vector3f());
        builder.define(AMMO, Xo16.MAGAZINE);
        builder.define(RELOAD_LEFT, 0);
        builder.define(SALVO_LEFT, 0);
        builder.define(SALVO_WAIT, 0);
        builder.define(STROKE_LEFT, 0);
        builder.define(STROKE_WAIT, 0);
        builder.define(STROKES, 0);
        builder.define(PARRY_AT, -1000L);
        builder.define(PARRY_SIDE, 1);
        builder.define(BLADE, false);
        builder.define(BLOCK, false);
        builder.define(VORTEX, false);
        builder.define(VORTEX_ENERGY, 1.0F);
        builder.define(CAUGHT, 0);
        builder.define(SMOKE_WAIT, 0);
        builder.define(CORE_CHARGE, 0.0F);
        builder.define(CORE_LEFT, 0);
        builder.define(STATE, 0);
        builder.define(STATE_START, 0L);
        builder.define(ACT, 0);
        builder.define(ACT_START, 0L);
        builder.define(ARMED, false);
        builder.define(SPIN, 0.0F);
        builder.define(SHOTS, 0);
    }

    @Override
    public InteractionResult interact(Player player, InteractionHand hand, Vec3 location) {
        if (!this.isAlive() || this.isVehicle() || player.isPassenger() || this.state() == TitanState.DROPPING || this.state() == TitanState.LANDED) {
            return InteractionResult.PASS;
        }
        net.minecraft.world.item.ItemStack held = player.getItemInHand(hand);
        if (held.is(net.minecraft.world.item.Items.IRON_INGOT) || held.is(net.minecraft.world.item.Items.IRON_BLOCK) || held.is(com.titans.TitansMod.PLATING.get())) {
            return this.repair(player, held);
        }
        if (held.is(com.titans.TitansMod.BATTERY.get())) {
            return this.refit(player, held);
        }
        if (player.isSecondaryUseActive()) {
            if (!this.level().isClientSide() && hand == InteractionHand.MAIN_HAND) {
                this.life.cycleOrders(player);
            }
            return InteractionResult.SUCCESS;
        }
        if (this.state() == TitanState.DOOMED) {
            return InteractionResult.PASS;
        }
        if (!this.level().isClientSide()) {
            Vec3 outside = this.localAnchor(player.position().add(player.getVehicleAttachmentPoint(this)));
            if (!this.hasClearAccessPath(player, TitanAccess.BOARDING, outside)) {
                player.sendSystemMessage(Component.translatable("hud.titans.entry_blocked"));
                return InteractionResult.FAIL;
            }
            this.beginAccess(TitanAccess.BOARDING, outside);
            if (!player.startRiding(this)) {
                this.entityData.set(ACCESS, TitanAccess.READY.ordinal());
                return InteractionResult.PASS;
            }
            this.accessSound(SoundEvents.PISTON_EXTEND, 0.57F);
        }
        return InteractionResult.SUCCESS;
    }

    /** An ingot patches a little armour, a block a lot. Enough of it brings a doomed Titan back. */
    private InteractionResult repair(Player player, net.minecraft.world.item.ItemStack held) {
        if (this.getHealth() >= this.getMaxHealth()) {
            return InteractionResult.PASS;
        }
        if (this.level() instanceof ServerLevel level) {
            this.heal(held.is(com.titans.TitansMod.PLATING.get()) ? 250 : held.is(net.minecraft.world.item.Items.IRON_BLOCK) ? 160 : 18);
            held.consume(1, player);
            if (player instanceof ServerPlayer sp) {
                com.titans.network.TitanAdvancements.grant(sp, "repair");
            }
            if (this.state() == TitanState.DOOMED && this.getHealth() > this.getMaxHealth() * 0.4F) {
                this.setState(TitanState.NORMAL);
            }
            this.weaponSound(TitanSounds.REPAIR.get(), 1.4F, 1.0F);
            level.sendParticles(net.minecraft.core.particles.ParticleTypes.ELECTRIC_SPARK, player.getX() * 0.4 + this.getX() * 0.6, player.getEyeY(),
                    player.getZ() * 0.4 + this.getZ() * 0.6, 12, 0.3, 0.3, 0.3, 0.2);
        }
        return InteractionResult.SUCCESS;
    }

    /** A battery in the housing: the thrusters, the core, the smoke and the vortex all come back, and a sleeping Titan wakes. */
    private InteractionResult refit(Player player, net.minecraft.world.item.ItemStack held) {
        if (this.level() instanceof ServerLevel level) {
            this.dashCharges = this.maxDashCharges();
            this.setCoreCharge(Math.min(1.0F, this.coreCharge() + 0.5F));
            this.setSmokeWait(0);
            this.entityData.set(VORTEX_ENERGY, 1.0F);
            if (this.state() == TitanState.RESTING) {
                this.setState(TitanState.NORMAL);
            }
            held.consume(1, player);
            this.weaponSound(TitanSounds.BATTERY.get(), 1.5F, 1.0F);
            level.sendParticles(net.minecraft.core.particles.ParticleTypes.ELECTRIC_SPARK, this.getX(), this.getY() + 3.0, this.getZ(), 30, 0.8, 1.5, 0.8, 0.3);
            if (player instanceof ServerPlayer sp) {
                com.titans.network.TitanAdvancements.grant(sp, "battery");
                sp.sendSystemMessage(Component.translatable("hud.titans.refit"), true);
            }
        }
        return InteractionResult.SUCCESS;
    }

    // ------------------------------------------------------------------ radio

    private final java.util.Map<String, Long> radioAt = new java.util.HashMap<>();
    private float watchHull = 1.0F;
    private int watchAmmo = Xo16.MAGAZINE;
    private boolean watchCore, watchDoomed;

    /** A line from BT to the pilot, at most once in {@code cooldown} ticks. */
    public void radio(@Nullable ServerPlayer to, String key, int cooldown) {
        if (to == null) {
            return;
        }
        long now = this.level().getGameTime();
        Long last = this.radioAt.get(key);
        if (last != null && now - last < cooldown) {
            return;
        }
        this.radioAt.put(key, now);
        try {
            PacketDistributor.sendToPlayer(to, new TitanPayloads.Radio(key));
        } catch (UnsupportedOperationException cannotReceive) {
            // a connection that has not negotiated the channel (a test double) simply does not hear it
        }
    }

    /** Notices what the pilot should be told: armour going, the reactor, the last round, the core ready. */
    private void watch(@Nullable ServerPlayer pilot) {
        if (pilot == null) {
            return;
        }
        float hull = this.getHealth() / this.getMaxHealth();
        if (hull < 0.5F && this.watchHull >= 0.5F) {
            this.radio(pilot, "hull_half", 100);
        } else if (hull < 0.25F && this.watchHull >= 0.25F) {
            this.radio(pilot, "hull_low", 100);
        }
        this.watchHull = hull;
        if (this.state() == TitanState.DOOMED && !this.watchDoomed) {
            this.radio(pilot, "doomed", 0);
        }
        this.watchDoomed = this.state() == TitanState.DOOMED;
        if (this.ammo() == 0 && this.watchAmmo > 0 && this.reloadLeft() == 0) {
            this.radio(pilot, "empty", 200);
        }
        this.watchAmmo = this.ammo();
        boolean core = this.coreCharge() >= 1.0F;
        if (core && !this.watchCore) {
            this.radio(pilot, "core", 200);
        }
        this.watchCore = core;
    }

    // ------------------------------------------------------------------ kit

    public boolean vortexUp() {
        return this.entityData.get(VORTEX);
    }

    public float vortexEnergy() {
        return this.entityData.get(VORTEX_ENERGY);
    }

    /** Rounds held in the vortex. */
    public int vortexCaught() {
        return this.entityData.get(CAUGHT);
    }

    void setVortex(boolean up, float energy) {
        this.entityData.set(VORTEX, up);
        this.entityData.set(VORTEX_ENERGY, energy);
    }

    void setCaught(int caught) {
        this.entityData.set(CAUGHT, caught);
    }

    public int smokeWait() {
        return this.entityData.get(SMOKE_WAIT);
    }

    void setSmokeWait(int ticks) {
        this.entityData.set(SMOKE_WAIT, ticks);
    }

    public float coreCharge() {
        return this.entityData.get(CORE_CHARGE);
    }

    void setCoreCharge(float charge) {
        this.entityData.set(CORE_CHARGE, charge);
    }

    /** Ticks of burst core left. */
    public int coreLeft() {
        return this.entityData.get(CORE_LEFT);
    }

    void setCoreLeft(int ticks) {
        this.entityData.set(CORE_LEFT, ticks);
    }

    void refillMagazine() {
        this.entityData.set(AMMO, Xo16.MAGAZINE);
        this.entityData.set(RELOAD_LEFT, 0);
    }

    /** The pilot's shield button, and the presses of the smoke (3) and core (4) keys. */
    public void pilotShield(boolean held) {
        if (this.bladeOut()) {
            this.pilotBlockHeld = held;
        } else {
            this.kit.shieldHeld = held;
        }
    }

    /** Sword mode. Drawing the blade takes the gun out of the hand; the gun is back when it is sheathed. */
    public boolean bladeOut() {
        return this.entityData.get(BLADE);
    }

    /** Cuts made in sword mode so far: it decides which way the next one goes and which guard the blade settles in. */
    public int strokeCount() {
        return this.entityData.get(STROKES);
    }

    /** Seconds since the raised blade took a blow, or -1 when it has not lately. */
    public float parrySeconds(float partialTick) {
        float seconds = (this.level().getGameTime() - this.entityData.get(PARRY_AT) + partialTick) / 20.0F;
        return seconds > 1.0F ? -1.0F : seconds;
    }

    /** Which side the last blow on the blade came from: +1 the Titan's left, -1 its right. */
    public int parrySide() {
        return this.entityData.get(PARRY_SIDE);
    }

    public boolean blocking() {
        return this.entityData.get(BLOCK);
    }

    /** Ticks a cut lasts in the mode it was started in. */
    public int strokeTotal() {
        return this.bladeOut() ? Arsenal.BLADE_STROKE_TICKS : Arsenal.STROKE_TICKS;
    }

    public void pilotBlade(boolean out) {
        if (out == this.bladeOut() || !this.canPilot() || this.strokeLeft() > 0 || this.reloadLeft() > 0 || this.state() == TitanState.DROPPING) {
            return;
        }
        this.entityData.set(BLADE, out);
        this.entityData.set(BLOCK, false);
        this.bladeSince = this.level().getGameTime();
        this.pilotBlockHeld = false;
        this.kit.shieldHeld = false;
        this.pilotFireHeld = false;
        this.weaponSound(out ? TitanSounds.SWORD_DRAW.get() : TitanSounds.SERVO.get(), out ? 1.2F : 0.9F, out ? 1.0F : 1.2F);
    }

    private boolean bladeReady() {
        return this.bladeOut() && this.level().getGameTime() - this.bladeSince >= Arsenal.BLADE_DRAW_TICKS;
    }

    /** The raised blade takes a blow from the front: true if it did, with what is left of the damage. */
    private float bladeBlock(ServerLevel level, DamageSource source, float damage) {
        if (!this.blocking() || source.getSourcePosition() == null || source.is(DamageTypeTags.BYPASSES_INVULNERABILITY)) {
            return damage;
        }
        Vec3 to = source.getSourcePosition().subtract(this.position().add(0, 6, 0));
        Vec3 look = this.getControllingPassenger() instanceof LivingEntity p ? p.getLookAngle() : this.getLookAngle();
        if (to.normalize().dot(look) < 0.0) {
            return damage;
        }
        Vec3 sideways = new Vec3(look.z, 0, -look.x);
        if (this.getControllingPassenger() instanceof ServerPlayer holder) {
            com.titans.network.TitanAdvancements.grant(holder, "block");
        }
        this.entityData.set(PARRY_AT, level.getGameTime());
        this.entityData.set(PARRY_SIDE, to.dot(sideways) >= 0 ? -1 : 1);
        Vec3 at = this.position().add(0, 6, 0).add(look.scale(2.6));
        level.sendParticles(net.minecraft.core.particles.ParticleTypes.CRIT, at.x, at.y, at.z, 16, 0.5, 0.4, 0.5, 0.6);
        level.sendParticles(net.minecraft.core.particles.ParticleTypes.ELECTRIC_SPARK, at.x, at.y, at.z, 10, 0.4, 0.3, 0.4, 0.5);
        this.weaponSound(TitanSounds.SWORD_BLOCK.get(), 1.5F, 0.95F + this.random.nextFloat() * 0.1F);
        return damage * Arsenal.BLOCK_LEFT;
    }

    public void pilotKit(int which) {
        this.kit.smokeQueued |= which == 3;
        this.kit.coreQueued |= which == 4;
    }

    boolean isFriend(LivingEntity e) {
        return e.getUUID().equals(this.life.owner()) || e instanceof net.minecraft.world.entity.TamableAnimal pet && pet.isTame();
    }

    // ------------------------------------------------------------------ condition

    public TitanState state() {
        return TitanState.fromId(this.entityData.get(STATE));
    }

    /** Ticks since the condition last changed. */
    public int stateTicks() {
        return (int) (this.level().getGameTime() - this.entityData.get(STATE_START));
    }

    void setState(TitanState state) {
        this.entityData.set(STATE_START, this.level().getGameTime());
        this.entityData.set(STATE, state.ordinal());
    }

    public int act() {
        return this.entityData.get(ACT);
    }

    public float actSeconds(float partialTick) {
        return (this.level().getGameTime() - this.entityData.get(ACT_START) + partialTick) / 20.0F;
    }

    void setAct(int act) {
        if (act != this.act()) {
            this.entityData.set(ACT_START, this.level().getGameTime());
            this.entityData.set(ACT, act);
        }
    }

    /** True while an empty Titan is defending itself. */
    public boolean armed() {
        return this.entityData.get(ARMED);
    }

    void setArmed(boolean armed) {
        if (armed != this.armed()) {
            this.entityData.set(ARMED, armed);
        }
    }

    /** Called in from orbit by a player. */
    public void beginDrop(Player caller) {
        this.life.claim(caller);
        this.setState(TitanState.DROPPING);
    }

    /** Has an empty Titan do one of its idle acts now. */
    public void perform(int act) {
        this.life.act(act);
    }

    public boolean isOwnedBy(Player player) {
        return player.getUUID().equals(this.life.owner());
    }

    /** The pilot pulled the handle. */
    public boolean requestEject(ServerPlayer pilot) {
        if (pilot.getVehicle() != this || !this.isAlive()) {
            return false;
        }
        this.life.eject(pilot);
        return true;
    }

    void endAccess() {
        this.entityData.set(ACCESS, TitanAccess.READY.ordinal());
    }

    @Override
    protected void addAdditionalSaveData(net.minecraft.world.level.storage.ValueOutput out) {
        super.addAdditionalSaveData(out);
        if (this.life.owner() != null) {
            out.putString("Pilot", this.life.owner().toString());
        }
        out.putInt("Order", this.life.orderId());
        out.putInt("Ammo", this.ammo());
        out.putFloat("CoreCharge", this.coreCharge());
        out.putBoolean("Doomed", this.state() == TitanState.DOOMED);
    }

    @Override
    protected void readAdditionalSaveData(net.minecraft.world.level.storage.ValueInput in) {
        super.readAdditionalSaveData(in);
        this.life.restore(in.getString("Pilot").map(java.util.UUID::fromString).orElse(null), in.getIntOr("Order", in.getBooleanOr("Following", true) ? 0 : 1));
        this.entityData.set(AMMO, Math.clamp(in.getIntOr("Ammo", Xo16.MAGAZINE), 0, Xo16.MAGAZINE));
        this.setCoreCharge(Math.clamp(in.getFloatOr("CoreCharge", 0), 0.0F, 1.0F));
        if (in.getBooleanOr("Doomed", false)) {
            this.setState(TitanState.DOOMED);
        }
    }

    /** 0 follow, 1 hold, 2 hunt. */
    public int orders() {
        return this.life.orderId();
    }

    /** Follow, hold, hunt: the next order, for whoever asks. */
    public void cycleOrders(Player player) {
        this.life.cycleOrders(player);
    }

    public TitanAccess access() {
        return TitanAccess.fromId(this.entityData.get(ACCESS));
    }

    public float accessProgress(float partialTick) {
        TitanAccess access = this.access();
        if (access == TitanAccess.READY) {
            return 1;
        }
        return Math.clamp(this.accessElapsed(partialTick) / access.ticks, 0, 1);
    }

    public float accessElapsed(float partialTick) {
        return this.level().getGameTime() - this.entityData.get(ACCESS_START) + partialTick;
    }

    public boolean canPilot() {
        return this.access() == TitanAccess.READY;
    }

    private Vec3 localAnchor(Vec3 point) {
        return point.subtract(this.position()).yRot(this.getYRot() * Mth.DEG_TO_RAD);
    }

    private boolean hasClearAccessPath(Player pilot, TitanAccess phase, Vec3 anchor) {
        float yaw = -this.getYRot() * Mth.DEG_TO_RAD;
        Vec3 offset = pilot.getVehicleAttachmentPoint(this);
        Vec3 start = pilot.position();
        for (int tick = 0; tick <= phase.ticks; tick++) {
            Vec3 foot = this.position().add(phase.attachment(anchor, (float) tick / phase.ticks).yRot(yaw)).subtract(offset);
            if (this.level().getBlockCollisions(pilot, pilot.getBoundingBox().move(foot.subtract(start)).deflate(1.0E-4)).iterator().hasNext()) {
                return false;
            }
        }
        return true;
    }

    private void beginAccess(TitanAccess phase, Vec3 outside) {
        this.entityData.set(OUTSIDE_ANCHOR, outside.toVector3f());
        this.entityData.set(ACCESS_START, this.level().getGameTime());
        this.entityData.set(ACCESS, phase.ordinal());
        this.accessSoundPlayed = false;
    }

    public boolean requestExit(ServerPlayer pilot) {
        if (pilot.getVehicle() != this || !this.canPilot() || !this.onGround() || this.horizontalSpeed() > 0.75) {
            return false;
        }
        Vec3 landing = this.findExit(pilot);
        if (landing == null) {
            return false;
        }
        Vec3 anchor = this.localAnchor(landing.add(pilot.getVehicleAttachmentPoint(this)));
        if (!this.hasClearAccessPath(pilot, TitanAccess.EXITING, anchor)) {
            return false;
        }
        this.beginAccess(TitanAccess.EXITING, anchor);
        this.accessSound(SoundEvents.IRON_DOOR_OPEN, 0.72F);
        return true;
    }

    private void accessSound(SoundEvent sound, float pitch) {
        this.level().playSound(null, this.getX(), this.getY() + COCKPIT_UP, this.getZ(), sound, SoundSource.NEUTRAL, 1, pitch);
    }

    private void tickAccess() {
        if (this.level().isClientSide() || this.access() == TitanAccess.READY) {
            return;
        }
        if (!(this.getFirstPassenger() instanceof ServerPlayer pilot)) {
            this.entityData.set(ACCESS, TitanAccess.READY.ordinal());
            return;
        }
        TitanAccess phase = this.access();
        int elapsed = (int) this.accessElapsed(0);
        switch (phase) {
            case BOARDING -> {
                if (elapsed >= phase.ticks) {
                    pilot.setYRot(this.getYRot());
                    pilot.setXRot(0);
                    this.accessSound(SoundEvents.PISTON_CONTRACT, 0.57F);
                    this.accessSound(SoundEvents.IRON_DOOR_CLOSE, 0.62F);
                    this.beginAccess(TitanAccess.BOOTING, Vec3.ZERO);
                }
            }
            case BOOTING -> {
                if (elapsed == TitanAccess.BUS_POWER_TICK) {
                    this.accessSound(SoundEvents.LEVER_CLICK, 0.7F);
                } else if (elapsed >= TitanAccess.VIEW_FEED_TICK
                        && elapsed < TitanAccess.VIEW_FEED_TICK + 4 * TitanAccess.VIEW_FEED_INTERVAL
                        && (elapsed - TitanAccess.VIEW_FEED_TICK) % TitanAccess.VIEW_FEED_INTERVAL == 0) {
                    this.accessSound(SoundEvents.NOTE_BLOCK_HAT.value(), 0.64F + 0.014F * elapsed);
                } else if (elapsed >= phase.ticks) {
                    this.entityData.set(ACCESS, TitanAccess.READY.ordinal());
                    this.accessSound(SoundEvents.NOTE_BLOCK_CHIME.value(), 1.35F);
                    this.accessSound(TitanSounds.SERVO.get(), 1.0F);
                    this.radio(pilot, "embark", 0);
                    com.titans.network.TitanAdvancements.grant(pilot, "link");
                }
            }
            case EXITING -> {
                if (!this.accessSoundPlayed && elapsed >= 19) {
                    this.accessSoundPlayed = true;
                    this.accessSound(SoundEvents.IRON_DOOR_CLOSE, 0.65F);
                }
                if (elapsed >= phase.ticks) {
                    this.entityData.set(ACCESS, TitanAccess.READY.ordinal());
                    if (this.findExit(pilot) != null) {
                        TitanEvents.dismount(pilot);
                        this.life.pilotLeft(pilot);
                    }
                }
            }
            case READY -> { }
        }
    }

    @Override
    protected boolean canAddPassenger(Entity passenger) {
        return this.getPassengers().isEmpty() && passenger instanceof Player;
    }

    @Override
    public @Nullable LivingEntity getControllingPassenger() {
        return this.getFirstPassenger() instanceof Player p ? p : null;
    }

    @Override
    protected Vec3 getPassengerAttachmentPoint(Entity passenger, EntityDimensions dimensions, float scale) {
        return this.passengerAnchor(0).yRot(-this.getYRot() * Mth.DEG_TO_RAD);
    }

    public Vec3 passengerAnchor(float partialTick) {
        Vector3fc anchor = this.entityData.get(OUTSIDE_ANCHOR);
        return this.access().attachment(new Vec3(anchor.x(), anchor.y(), anchor.z()), this.accessProgress(partialTick));
    }

    @Override
    public Vec3 getDismountLocationForPassenger(LivingEntity passenger) {
        Vec3 safe = this.findExit(passenger);
        return safe != null ? safe : super.getDismountLocationForPassenger(passenger);
    }

    private @Nullable Vec3 findExit(LivingEntity passenger) {
        // Hop out the front, falling back to the sides and back if the front is blocked.
        float yawRad = -this.getYRot() * Mth.DEG_TO_RAD;
        Vec3[] dirs = {
                new Vec3(0, 0, 1), new Vec3(1, 0, 0), new Vec3(-1, 0, 0), new Vec3(0, 0, -1)
        };
        for (Vec3 d : dirs) {
            Vec3 p = this.position().add(d.yRot(yawRad).scale(WIDTH * 0.5 + 1.2));
            for (int dy = 1; dy >= -3; dy--) {
                Vec3 safe = DismountHelper.findSafeDismountLocation(passenger.getType(), this.level(), BlockPos.containing(p).above(dy), true);
                if (safe != null) {
                    return safe;
                }
            }
        }
        return null;
    }

    @Override
    protected void tickRidden(Player controller, Vec3 riddenInput) {
        super.tickRidden(controller, riddenInput);
        if (!this.canPilot()) {
            return;
        }
        // Torso/aim follows the mouse exactly. Legs are handled in updateLegs().
        this.setYRot(controller.getYRot());
        this.setXRot(controller.getXRot());
        this.yHeadRot = this.getYRot();
    }

    @Override
    protected Vec3 getRiddenInput(Player controller, Vec3 selfInput) {
        return this.canPilot() ? new Vec3(controller.xxa, 0.0, controller.zza) : Vec3.ZERO;
    }

    /** Whoever sits down is its pilot from then on, however they leave the seat. */
    @Override
    protected void addPassenger(Entity passenger) {
        super.addPassenger(passenger);
        if (!this.level().isClientSide() && passenger instanceof Player player) {
            this.life.claim(player);
        }
    }

    // ------------------------------------------------------------------ movement

    /**
     * Source-engine style ground movement (friction, then accelerate toward wish velocity),
     * done in real units (blocks/second) and converted to Minecraft's blocks/tick at the end.
     */
    @Override
    public void travel(Vec3 input) {
        if (this.state() == TitanState.DROPPING || this.isDeadOrDying()) {
            return; // TitanLife moves it
        }
        if (this.dashCharges < 0) {
            this.dashCharges = cfg(TitanConfig.DASH_CHARGES);
        }
        boolean piloted = this.simulatedPilot || (this.canPilot() && this.getControllingPassenger() != null);
        if (this.simulatedPilot) {
            input = this.simulatedInput;
        } else if (!piloted && this.autoInput != null) {
            piloted = true;
            input = this.autoInput;
        }
        Vec3 dm = this.getDeltaMovement();
        double vx = dm.x * 20.0, vy = dm.y * 20.0, vz = dm.z * 20.0;
        boolean ground = this.onGround();

        // --- wish direction from input, rotated into world space by torso yaw
        double strafe = piloted ? input.x : 0.0;
        double forward = piloted ? input.z : 0.0;
        double inputLen = Math.sqrt(strafe * strafe + forward * forward);
        double wishX = 0, wishZ = 0, wishSpeed = 0;
        if (inputLen > 1.0E-3) {
            double sx = strafe / inputLen, fz = forward / inputLen;
            float yawRad = this.getYRot() * Mth.DEG_TO_RAD;
            double sin = Mth.sin(yawRad), cos = Mth.cos(yawRad);
            wishX = sx * cos - fz * sin;
            wishZ = fz * cos + sx * sin;

            boolean sprinting = this.pilotSprint && fz > 0.5;
            double top = sprinting ? cfg(TitanConfig.SPRINT_SPEED) : cfg(TitanConfig.WALK_SPEED);
            // blend multipliers by how much of the input is backward / sideways
            double back = Math.max(0.0, -fz);
            double side = Math.abs(sx) * (1.0 - back);
            top *= Mth.lerp(back, 1.0, cfg(TitanConfig.BACKPEDAL_MULT));
            top *= Mth.lerp(side * side, 1.0, cfg(TitanConfig.STRAFE_MULT));
            wishSpeed = top * Math.min(inputLen, 1.0);
        }

        if (ground) {
            // --- friction
            double speed = Math.sqrt(vx * vx + vz * vz);
            if (speed > 1.0E-4) {
                double friction = cfg(TitanConfig.FRICTION);
                if (this.glideTicks > 0) {
                    friction *= cfg(TitanConfig.DASH_GLIDE_FRICTION_MULT);
                }
                double control = Math.max(speed, cfg(TitanConfig.STOP_SPEED));
                double newSpeed = Math.max(speed - control * friction * DT, 0.0);
                double k = newSpeed / speed;
                vx *= k;
                vz *= k;
            }
            // --- accelerate
            double[] v = accelerate(vx, vz, wishX, wishZ, wishSpeed, cfg(TitanConfig.GROUND_ACCEL));
            vx = v[0];
            vz = v[1];
        } else {
            double[] v = accelerate(vx, vz, wishX, wishZ, wishSpeed, cfg(TitanConfig.AIR_ACCEL));
            vx = v[0];
            vz = v[1];
        }

        // --- dash
        if (this.pilotDashQueued) {
            this.pilotDashQueued = false;
            if (this.dashCharges >= 1.0F && piloted) {
                double dx = wishX, dz = wishZ;
                if (inputLen <= 1.0E-3) { // no input: dash forward
                    float yawRad = this.getYRot() * Mth.DEG_TO_RAD;
                    dx = -Mth.sin(yawRad);
                    dz = Mth.cos(yawRad);
                }
                double impulse = cfg(TitanConfig.DASH_IMPULSE);
                vx += dx * impulse;
                vz += dz * impulse;
                double hs = Math.sqrt(vx * vx + vz * vz);
                double cap = cfg(TitanConfig.DASH_MAX_SPEED);
                if (hs > cap) {
                    vx *= cap / hs;
                    vz *= cap / hs;
                }
                this.dashCharges -= 1.0F;
                this.dashRechargeDelay = cfg(TitanConfig.DASH_RECHARGE_DELAY);
                this.glideTicks = cfg(TitanConfig.DASH_LOW_FRICTION_TICKS);
                this.dashLean = 1.0F;
                if (pilotFeedback != null && this.level().isClientSide()) {
                    // dash direction in the torso's local frame (x = right, z = forward)
                    float yawRad = this.getYRot() * Mth.DEG_TO_RAD;
                    double fwdX = -Mth.sin(yawRad), fwdZ = Mth.cos(yawRad);
                    double localZ = dx * fwdX + dz * fwdZ;
                    double localX = -(dx * fwdZ - dz * fwdX);
                    pilotFeedback.onDash(this, localX, localZ);
                }
            }
        }

        // --- gravity
        vy -= cfg(TitanConfig.GRAVITY) * DT;
        vy = Math.max(vy, -cfg(TitanConfig.TERMINAL_VELOCITY));

        this.lastVerticalSpeed = vy;
        this.setDeltaMovement(vx / 20.0, vy / 20.0, vz / 20.0);
        this.move(MoverType.SELF, this.getDeltaMovement());
    }

    /** Source's Accelerate(): only adds speed along wishdir up to wishspeed, which is what gives strafing its feel. */
    private static double[] accelerate(double vx, double vz, double wishX, double wishZ, double wishSpeed, double accel) {
        if (wishSpeed <= 0.0) {
            return new double[]{vx, vz};
        }
        double current = vx * wishX + vz * wishZ;
        double add = wishSpeed - current;
        if (add <= 0.0) {
            return new double[]{vx, vz};
        }
        double accelSpeed = Math.min(accel * DT * wishSpeed, add);
        return new double[]{vx + accelSpeed * wishX, vz + accelSpeed * wishZ};
    }

    /** Plain LivingEntity only runs travel() for AI entities; the server must simulate an empty titan so it falls and settles. */
    @Override
    public boolean isEffectiveAi() {
        return !this.level().isClientSide();
    }

    @Override
    public float maxUpStep() {
        return (float) cfg(TitanConfig.STEP_HEIGHT);
    }

    // ------------------------------------------------------------------ per-tick body logic

    @Override
    public void tick() {
        super.tick();
        this.measureTravel();
        if (this.level() instanceof ServerLevel level) {
            this.life.tick(level);
            this.kit.tick(level);
        }
        this.tickAccess();
        this.tickDash();
        this.tickWeapon();
        this.tickArsenal();
        this.updateLegs();
        this.updateGait();
    }

    // ------------------------------------------------------------------ weapon

    public int ammo() {
        return this.entityData.get(AMMO);
    }

    public int reloadLeft() {
        return this.entityData.get(RELOAD_LEFT);
    }

    /** 0..1: how fast the feed wheel is turning. */
    public float gunSpin() {
        return this.entityData.get(SPIN);
    }

    public int shotCount() {
        return this.entityData.get(SHOTS);
    }

    /** Authoritative side only. The XO-16 is a held weapon: trigger spins it up, rounds leave at a fixed rate. */
    private void tickWeapon() {
        if (this.level().isClientSide()) {
            return;
        }
        boolean piloted = this.canPilot() && this.getControllingPassenger() instanceof ServerPlayer;
        boolean alone = !this.isVehicle() && !this.simulatedPilot;
        // a Titan on the run cannot shoot: the trigger does nothing until the pilot lets go of the sprint
        boolean running = piloted && this.getControllingPassenger() instanceof ServerPlayer driver
                && driver.getLastClientInput().sprint() && driver.getLastClientInput().forward();
        boolean fire = (piloted && this.pilotFireHeld && !running || alone && this.autoFire != null) && this.strokeLeft() == 0 && !this.vortexUp() && !this.bladeOut();
        boolean burst = this.coreLeft() > 0; // the sword hand is the trigger hand
        int reload = this.entityData.get(RELOAD_LEFT);
        if (this.pilotReloadQueued) {
            this.pilotReloadQueued = false;
            if ((piloted || alone) && reload == 0 && this.strokeLeft() == 0 && !this.bladeOut() && this.ammo() < Xo16.MAGAZINE) {
                if (this.startReload()) {
                    reload = Xo16.RELOAD_TICKS;
                }
            }
        }
        if (reload > 0) {
            reload--;
            this.entityData.set(RELOAD_LEFT, reload);
            this.reloadSounds(Xo16.RELOAD_TICKS - reload);
            if (reload == 0) {
                this.entityData.set(AMMO, Xo16.MAGAZINE);
            }
        }
        float spin = this.gunSpin();
        float target = fire && reload == 0 ? Math.min(1.0F, spin + (burst ? 0.5F : Xo16.SPIN_UP_PER_TICK)) : Math.max(0.0F, spin - Xo16.SPIN_DOWN_PER_TICK);
        if (target != spin) {
            this.entityData.set(SPIN, target);
        }
        if (fire && reload == 0 && spin <= 0.01F && target > spin) {
            this.weaponSound(TitanSounds.SPIN_UP.get(), 1.0F, 1.0F);
        } else if (!fire && spin > 0.5F && target <= 0.5F) {
            this.weaponSound(TitanSounds.SPIN_DOWN.get(), 1.0F, 1.0F);
        }
        if (this.fireCooldown > 0) {
            this.fireCooldown--;
        }
        if (!fire) {
            this.dryFired = false;
        }
        if (fire && reload == 0 && target >= Xo16.SPIN_TO_FIRE && this.fireCooldown == 0) {
            if (this.ammo() > 0) {
                this.fireRound(this.getControllingPassenger() instanceof ServerPlayer p ? p : null);
            } else if (!this.dryFired) {
                this.dryFired = true;
                this.weaponSound(TitanSounds.DRY.get(), 1.0F, 1.0F);
                this.startReload(); // an empty magazine reloads on the next trigger pull
            }
        }
    }

    public int salvoLeft() {
        return this.entityData.get(SALVO_LEFT);
    }

    public int salvoWait() {
        return this.entityData.get(SALVO_WAIT);
    }

    public int strokeLeft() {
        return this.entityData.get(STROKE_LEFT);
    }

    public int strokeWait() {
        return this.entityData.get(STROKE_WAIT);
    }

    /** Authoritative side only: the shoulder missiles and the sword. */
    private void tickArsenal() {
        if (!(this.level() instanceof ServerLevel level)) {
            return;
        }
        ServerPlayer pilot = this.canPilot() && this.getControllingPassenger() instanceof ServerPlayer p ? p : null;
        this.wreck.tick(level);
        this.watch(pilot);
        boolean salvo = this.pilotSalvoQueued, stroke = this.pilotStrokeQueued;
        this.pilotSalvoQueued = this.pilotStrokeQueued = false;
        if (this.salvoWait() > 0) {
            this.entityData.set(SALVO_WAIT, this.salvoWait() - 1);
        }
        if (this.strokeWait() > 0) {
            this.entityData.set(STROKE_WAIT, this.strokeWait() - 1);
        }
        if (salvo && pilot != null && this.salvoLeft() == 0 && this.salvoWait() == 0) {
            this.entityData.set(SALVO_LEFT, Arsenal.SALVO_TICKS);
            this.entityData.set(SALVO_WAIT, Arsenal.SALVO_COOLDOWN);
            this.weaponSound(TitanSounds.SERVO.get(), 1.0F, 0.8F);
        } else if (this.salvoLeft() > 0) {
            this.entityData.set(SALVO_LEFT, this.salvoLeft() - 1);
            int elapsed = Arsenal.SALVO_TICKS - this.salvoLeft();
            if (elapsed == 9) {
                this.weaponSound(TitanSounds.POD_OPEN.get(), 1.0F, 1.0F);
            }
            int shot = elapsed - Arsenal.FIRST_ROCKET;
            if (pilot != null && shot >= 0 && shot % Arsenal.ROCKET_INTERVAL == 0 && shot / Arsenal.ROCKET_INTERVAL < Arsenal.ROCKETS) {
                if (shot == 0) {
                    this.findLocks(pilot);
                }
                this.launchRocket(level, pilot, shot / Arsenal.ROCKET_INTERVAL);
            }
            if (elapsed == 36) {
                this.weaponSound(TitanSounds.SERVO.get(), 0.8F, 1.0F);
            }
        }
        boolean swing = this.autoStroke && !this.isVehicle();
        this.autoStroke = false;
        if (this.bladeOut() && (pilot == null || !this.canPilot())) {
            this.entityData.set(BLADE, false); // the pilot is gone: the blade goes back
        }
        // sword mode: a click is remembered for a moment, and holding the button keeps cutting
        boolean fresh = this.pilotFireHeld && !this.wasFireHeld;
        this.wasFireHeld = this.pilotFireHeld;
        if (this.bladeOut() && fresh) {
            this.strokeBuffer = 8;
        } else if (this.strokeBuffer > 0) {
            this.strokeBuffer--;
        }
        boolean cut = this.bladeOut() && (this.strokeBuffer > 0 || this.pilotFireHeld) && this.bladeReady();
        boolean blade = this.bladeOut();
        boolean idle = this.strokeLeft() == 0 && this.strokeWait() == 0 && this.reloadLeft() == 0;
        if (idle && (blade ? cut || stroke && pilot != null && this.bladeReady() : stroke && pilot != null || swing)) {
            this.strokeBuffer = 0;
            if (blade) {
                this.entityData.set(STROKES, this.strokeCount() + 1);
            }
            this.entityData.set(STROKE_LEFT, this.strokeTotal());
            this.entityData.set(STROKE_WAIT, blade ? Arsenal.BLADE_COOLDOWN : Arsenal.STROKE_COOLDOWN);
            this.entityData.set(BLOCK, false);
            this.weaponSound(TitanSounds.SERVO.get(), 0.7F, 1.25F);
        } else if (this.strokeLeft() > 0) {
            this.entityData.set(STROKE_LEFT, this.strokeLeft() - 1);
            int elapsed = this.strokeTotal() - this.strokeLeft();
            if (blade) {
                if (elapsed == 2) {
                    this.weaponSound(TitanSounds.SWORD_SWING.get(), 1.9F, 0.8F + this.random.nextFloat() * 0.1F);
                } else if (elapsed == Arsenal.BLADE_STRIKE_TICK) {
                    this.strike(level, pilot);
                }
            } else {
                switch (elapsed) {
                    case 2 -> this.weaponSound(TitanSounds.SWORD_DRAW.get(), 1.0F, 1.0F);
                    case 4 -> this.weaponSound(TitanSounds.SWORD_SWING.get(), 1.6F, 0.95F + this.random.nextFloat() * 0.1F);
                    case Arsenal.STRIKE_TICK -> this.strike(level, pilot);
                    case 22 -> this.weaponSound(TitanSounds.MAG_IN.get(), 0.8F, 0.75F);
                    default -> { }
                }
            }
        }
        boolean guard = blade && this.pilotBlockHeld && this.bladeReady() && this.strokeLeft() == 0 && pilot != null;
        if (guard != this.blocking()) {
            this.entityData.set(BLOCK, guard);
            if (guard) {
                this.weaponSound(TitanSounds.SERVO.get(), 0.9F, 0.7F);
            }
        }
    }

    /** Everything hostile near the crosshair, best aligned first. The missiles share the targets between them. */
    private void findLocks(ServerPlayer pilot) {
        this.locks.clear();
        Vec3 eye = pilot.getEyePosition(), look = pilot.getLookAngle();
        BlockHitResult ground = this.level().clip(new ClipContext(eye, eye.add(look.scale(Arsenal.LOCK_RANGE)),
                ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, this));
        this.salvoAim = ground.getLocation();
        double cone = Math.cos(Math.toRadians(Arsenal.LOCK_CONE));
        for (LivingEntity e : this.level().getEntitiesOfClass(LivingEntity.class, this.getBoundingBox().inflate(Arsenal.LOCK_RANGE))) {
            Vec3 to = e.getBoundingBox().getCenter().subtract(eye);
            if (e != this && e != pilot && e.isAlive() && !e.isSpectator() && !(e instanceof net.minecraft.world.entity.decoration.ArmorStand)
                    && to.length() < Arsenal.LOCK_RANGE && to.normalize().dot(look) > cone && pilot.hasLineOfSight(e)) {
                this.locks.add(e);
            }
        }
        this.locks.sort(java.util.Comparator.comparingDouble(e -> -e.getBoundingBox().getCenter().subtract(eye).normalize().dot(look)));
        while (this.locks.size() > Arsenal.ROCKETS) {
            this.locks.removeLast();
        }
    }

    private void launchRocket(ServerLevel level, ServerPlayer pilot, int tube) {
        double yaw = Math.toRadians(this.getYRot());
        Vec3 forward = new Vec3(-Math.sin(yaw), 0, Math.cos(yaw)), left = new Vec3(Math.cos(yaw), 0, Math.sin(yaw));
        Vec3 from = this.position().add(left.scale(Arsenal.POD_X + (tube % 3 - 1) * 0.11)).add(0, Arsenal.POD_Y + (tube < 3 ? 0.11 : -0.11), 0)
                .add(forward.scale(Arsenal.POD_Z));
        TitanRocket rocket = new TitanRocket(com.titans.TitansMod.ROCKET.get(), level);
        rocket.setPos(from);
        Vec3 look = pilot.getLookAngle();
        Vec3 out = new Vec3(look.x, Math.max(look.y, -0.25) + 0.24, look.z)
                .add((this.random.nextDouble() - 0.5) * 0.16, (this.random.nextDouble() - 0.3) * 0.12, (this.random.nextDouble() - 0.5) * 0.16).normalize();
        Entity target = this.locks.isEmpty() ? null : this.locks.get(tube % this.locks.size());
        Vec3 spread = new Vec3(this.random.nextDouble() - 0.5, 0, this.random.nextDouble() - 0.5).scale(target == null ? 4.5 : 0);
        rocket.launch(pilot, target, this.salvoAim.add(spread), out.scale(0.85).add(this.getDeltaMovement()));
        level.addFreshEntity(rocket);
        level.playSound(null, from.x, from.y, from.z, TitanSounds.ROCKET_LAUNCH.get(), SoundSource.NEUTRAL, 2.0F, 0.93F + this.random.nextFloat() * 0.14F);
        level.sendParticles(net.minecraft.core.particles.ParticleTypes.CAMPFIRE_COSY_SMOKE, from.x - forward.x * 1.4, from.y, from.z - forward.z * 1.4,
                4, 0.15, 0.1, 0.15, 0.02);
    }

    /** One cut from right to left through everything in front. */
    private void strike(ServerLevel level, @Nullable ServerPlayer pilot) {
        double yaw = Math.toRadians(this.getYRot());
        Vec3 forward = new Vec3(-Math.sin(yaw), 0, Math.cos(yaw)), left = new Vec3(Math.cos(yaw), 0, Math.sin(yaw));
        double arc = Math.cos(Math.toRadians(Arsenal.SWORD_ARC));
        boolean hit = false;
        this.wreck.cut(level, pilot, forward, Arsenal.SWORD_REACH - 1.0, arc);
        for (Entity e : level.getEntities(this, this.getBoundingBox().inflate(Arsenal.SWORD_REACH, 1.5, Arsenal.SWORD_REACH))) {
            if (e == pilot || pilot == null && !(e instanceof net.minecraft.world.entity.monster.Enemy) || e instanceof TitanRocket || !e.isAlive() || !e.isAttackable()) {
                continue;
            }
            Vec3 to = new Vec3(e.getX() - this.getX(), 0, e.getZ() - this.getZ());
            double distance = Math.max(0, to.length() - e.getBbWidth() / 2);
            if (distance > Arsenal.SWORD_REACH || distance > 1.5 && to.normalize().dot(forward) < arc) {
                continue;
            }
            if (e instanceof LivingEntity living) {
                living.damageCooldownTime = 0;
            }
            float weight = this.bladeOut() ? 1.3F : 1.0F;
            if (e.hurtServer(level, pilot != null ? level.damageSources().playerAttack(pilot) : level.damageSources().mobAttack(this), (float) cfg(TitanConfig.SWORD_DAMAGE) * weight)) {
                hit = true;
                this.kit.dealt(e, (float) cfg(TitanConfig.SWORD_DAMAGE) * weight);
                if (pilot != null) {
                    com.titans.network.TitanAdvancements.grant(pilot, "slice");
                    if (e instanceof LivingEntity struck && struck.isDeadOrDying()) {
                        this.radio(pilot, "target_down", 160);
                    }
                }
                Vec3 push = left.scale(0.9 * weight).add(forward.scale(0.7 * weight));
                e.setDeltaMovement(e.getDeltaMovement().scale(0.3).add(push.x, 0.45, push.z));
                e.needsSync = true;
                level.sendParticles(net.minecraft.core.particles.ParticleTypes.CRIT, e.getX(), e.getY(0.6), e.getZ(), 14, 0.4, 0.5, 0.4, 0.5);
            }
        }
        if (hit) {
            this.weaponSound(TitanSounds.SWORD_HIT.get(), 1.8F, 0.95F + this.random.nextFloat() * 0.1F);
        }
    }

    /** Starts a reload. With drums required, the pilot's inventory pays for it. */
    private boolean startReload() {
        if (cfg(TitanConfig.REQUIRE_AMMO) && this.getControllingPassenger() instanceof ServerPlayer pilot && !pilot.hasInfiniteMaterials()) {
            boolean found = false;
            for (int slot = 0; slot < pilot.getInventory().getContainerSize() && !found; slot++) {
                net.minecraft.world.item.ItemStack stack = pilot.getInventory().getItem(slot);
                if (stack.is(com.titans.TitansMod.DRUM.get())) {
                    stack.shrink(1);
                    found = true;
                }
            }
            if (!found) {
                pilot.sendSystemMessage(Component.translatable("hud.titans.no_drums"), true);
                this.radio(pilot, "no_drums", 100);
                return false;
            }
        }
        this.entityData.set(RELOAD_LEFT, Xo16.RELOAD_TICKS);
        this.fireCooldown = 0;
        return true;
    }

    private void reloadSounds(int elapsed) {
        // The beats of Xo16Rig, in ticks: unlatch, rip, the old drum hits the ground, the hand lifts a new one, seated,
        // slapped tight, charging handle back, bolt home.
        switch (elapsed) {
            case 6 -> this.weaponSound(TitanSounds.MAG_RELEASE.get(), 1.0F, 1.0F);
            case 9 -> this.weaponSound(TitanSounds.SERVO.get(), 0.6F, 1.3F);
            case 18 -> this.weaponSound(TitanSounds.SERVO.get(), 0.7F, 1.0F);
            case 22 -> this.weaponSound(TitanSounds.MAG_DROP.get(), 0.7F, 0.85F);
            case 30 -> this.weaponSound(TitanSounds.MAG_IN.get(), 1.0F, 1.0F);
            case 33 -> this.weaponSound(TitanSounds.MAG_RELEASE.get(), 0.9F, 0.7F);
            case 42 -> this.weaponSound(TitanSounds.CHARGE_PULL.get(), 1.0F, 1.0F);
            case 49 -> this.weaponSound(TitanSounds.CHARGE_RELEASE.get(), 1.0F, 1.0F);
            default -> { }
        }
    }

    void weaponSound(SoundEvent sound, float volume, float pitch) {
        this.level().playSound(null, this.getX(), this.getY() + COCKPIT_UP, this.getZ(), sound, SoundSource.NEUTRAL, volume, pitch);
    }

    private void fireRound(@Nullable ServerPlayer pilot) {
        boolean burst = this.coreLeft() > 0;
        if (!burst) {
            this.entityData.set(AMMO, this.ammo() - 1);
        }
        this.entityData.set(SHOTS, this.shotCount() + 1);
        this.fireCooldown = burst ? 1 : Xo16.FIRE_INTERVAL;
        this.shoot(pilot, burst ? 0.6F : 1, (float) cfg(TitanConfig.GUN_DAMAGE), TitanSounds.SHOT.get());
    }

    /** One of the rounds the vortex caught, on its way back. */
    void throwBack(ServerPlayer pilot) {
        this.shoot(pilot, 3.2F, Arsenal.VORTEX_ROUND, TitanSounds.VORTEX_CATCH.get());
    }

    private void shoot(@Nullable ServerPlayer pilot, float scatter, float damage, SoundEvent sound) {
        ServerLevel level = (ServerLevel) this.level();
        // Aim from the pilot's eye through the crosshair, with a little spread that grows while the titan moves.
        Vec3 eye = pilot != null ? pilot.getEyePosition() : this.position().add(0, 6.4, 0);
        float spread = Mth.lerp((float) Math.clamp(this.horizontalSpeed() / 8.0, 0.0, 1.0), Xo16.SPREAD, Xo16.SPREAD_MOVING) * scatter;
        RandomSource random = level.getRandom();
        Vec3 dir = pilot != null ? pilot.getLookAngle() : this.autoFire;
        Vec3 up = Math.abs(dir.y) > 0.99 ? new Vec3(1, 0, 0) : new Vec3(0, 1, 0);
        Vec3 right = dir.cross(up).normalize();
        Vec3 above = right.cross(dir).normalize();
        double tan = Math.tan(Math.toRadians(spread));
        double angle = random.nextDouble() * Math.PI * 2;
        double radius = Math.sqrt(random.nextDouble()) * tan;
        dir = dir.add(right.scale(Math.cos(angle) * radius)).add(above.scale(Math.sin(angle) * radius)).normalize();
        Vec3 end = eye.add(dir.scale(Xo16.RANGE));

        BlockHitResult block = level.clip(new ClipContext(eye, end, ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, this));
        Vec3 stop = block.getType() == HitResult.Type.MISS ? end : block.getLocation();
        AABB sweep = new AABB(eye, stop).inflate(1.0);
        EntityHitResult entityHit = ProjectileUtil.getEntityHitResult(this, eye, stop, sweep,
                e -> e != this && e != pilot && e.isPickable() && !e.isSpectator(), Xo16.RANGE * Xo16.RANGE);
        byte kind = 0;
        Vec3 hit = stop;
        if (entityHit != null) {
            hit = entityHit.getLocation();
            kind = 2;
            Entity victim = entityHit.getEntity();
            DamageSource source = pilot != null ? level.damageSources().playerAttack(pilot) : level.damageSources().mobAttack(this);
            if (victim instanceof LivingEntity living) {
                living.hurtServer(level, source, damage);
                living.damageCooldownTime = 0; // a chaingun lands every round
                if (living.isDeadOrDying()) {
                    this.radio(pilot, "target_down", 160);
                }
            } else {
                victim.hurtServer(level, source, damage);
            }
            this.kit.dealt(victim, damage);
        } else if (block.getType() != HitResult.Type.MISS) {
            kind = 1;
            this.wreck.chip(level, pilot, block.getBlockPos(), 1.0F);
        }
        Vec3 normal = kind == 1 ? Vec3.atLowerCornerOf(block.getDirection().getUnitVec3i()) : dir.scale(-1);
        try {
            PacketDistributor.sendToPlayersTrackingEntityAndSelf(this,
                    new TitanPayloads.ShotFx(this.getId(), hit.toVector3f(), normal.toVector3f(), kind));
        } catch (UnsupportedOperationException cannotReceive) {
            // a connection that has not negotiated the channel (a test double) simply misses the effect
        }
        if (this.shotCount() % 2 == 0 && kind != 0) {
            // an impact tick at the target, every other round so a burst does not flood the sound engine
            SoundEvent impact = kind == 2 ? SoundEvents.PLAYER_ATTACK_CRIT : SoundEvents.ANVIL_LAND;
            level.playSound(null, hit.x, hit.y, hit.z, impact, SoundSource.NEUTRAL, kind == 2 ? 0.7F : 0.35F, kind == 2 ? 1.5F : 1.8F + random.nextFloat() * 0.3F);
        }
        level.playSound(null, this.getX(), this.getY() + 6.0, this.getZ(), sound, SoundSource.NEUTRAL,
                1.6F, 0.94F + random.nextFloat() * 0.12F);
    }

    private void tickDash() {
        if (this.glideTicks > 0) {
            this.glideTicks--;
        }
        this.dashLeanO = this.dashLean;
        this.dashLean = Math.max(0.0F, this.dashLean - 0.12F);
        int max = cfg(TitanConfig.DASH_CHARGES);
        if (this.dashCharges < 0) {
            this.dashCharges = max;
        }
        if (this.dashRechargeDelay > 0) {
            this.dashRechargeDelay--;
        } else if (this.dashCharges < max) {
            this.dashCharges = Math.min(max, this.dashCharges + 1.0F / cfg(TitanConfig.DASH_RECHARGE_TICKS));
        }
    }

    public int maxDashCharges() {
        return cfg(TitanConfig.DASH_CHARGES);
    }

    public float getDashCharges() {
        return Math.max(this.dashCharges, 0.0F);
    }

    /** Legs chase the torso at a fixed turn rate, and get dragged when the twist exceeds the limit. */
    private void updateLegs() {
        this.yBodyRotO = this.yBodyRot;
        float torso = this.getYRot();
        float diff = Mth.wrapDegrees(torso - this.yBodyRot);
        double hs = this.travelled.horizontalDistance() * 20.0;
        float rate = (float) cfg(TitanConfig.LEG_TURN_RATE);
        float maxTwist = (float) cfg(TitanConfig.MAX_TORSO_TWIST);
        // idle: let the torso twist freely within a deadzone; moving: legs line up with the torso
        // once a turn starts, the Titan steps all the way round instead of dragging its feet along the edge
        if (hs > 0.5 || Math.abs(diff) < 2.0F) {
            this.turningInPlace = false;
        } else if (Math.abs(diff) > 25.0F) {
            this.turningInPlace = true;
        }
        if (hs > 0.5 || this.turningInPlace) {
            float step = Math.clamp(diff, -rate, rate);
            this.yBodyRot += step;
        }
        diff = Mth.wrapDegrees(torso - this.yBodyRot);
        if (Math.abs(diff) > maxTwist) {
            this.yBodyRot = torso - Math.copySign(maxTwist, diff);
        }
    }

    @Override
    protected void tickHeadTurn(float yBodyRotT) {
        // vanilla would derive body yaw from movement; legs are driven by updateLegs() instead
    }

    /** Where it was at the end of the last tick, and how far it has come since: see {@link #measureTravel}. */
    private Vec3 lastAt;
    private Vec3 travelled = Vec3.ZERO;

    /**
     * How far it moved this tick. A real pilot's client moves the Titan by packets that arrive before the tick starts, so on
     * the server {@code getX() - xo} is always zero then: with it no footstep lands, nothing is run down and no tree falls.
     */
    private void measureTravel() {
        Vec3 at = this.position();
        Vec3 step = this.lastAt == null ? Vec3.ZERO : at.subtract(this.lastAt);
        this.lastAt = at;
        if (step.lengthSqr() > 16) {
            step = Vec3.ZERO; // teleported
        }
        if (this.level().isClientSide() || this.canSimulateMovement()) {
            this.travelled = new Vec3(this.getX() - this.xo, this.getY() - this.yo, this.getZ() - this.zo);
        } else {
            // packets come in ones, twos and none: even the steps out without losing any distance
            this.travelled = new Vec3(Mth.lerp(0.5, this.travelled.x, step.x), step.y, Mth.lerp(0.5, this.travelled.z, step.z));
        }
    }

    /** Blocks moved in the last tick, whoever is doing the moving. */
    public Vec3 travelled() {
        return this.travelled;
    }

    private double horizontalSpeed() {
        double dx = this.getX() - this.xo, dz = this.getZ() - this.zo;
        return Math.sqrt(dx * dx + dz * dz) * 20.0;
    }

    /** Distance-driven walk cycle. Every stride length travelled on the ground = one footfall. */
    private void updateGait() {
        this.gaitPhaseO = this.gaitPhase;
        this.gaitAmountO = this.gaitAmount;
        this.speedNormO = this.speedNorm;

        double dx = this.travelled.x, dz = this.travelled.z;
        double dist = Math.sqrt(dx * dx + dz * dz);
        double speed = dist * 20.0;
        double sprint = cfg(TitanConfig.SPRINT_SPEED);
        this.speedNorm = Mth.lerp(0.35F, this.speedNorm, (float) Math.clamp(speed / sprint, 0.0, 1.5));

        if (!this.canSimulateMovement()) {
            // other players' machines are not told about dashes; the burst of speed gives it away
            this.dashLean = Math.max(this.dashLean, (float) Math.clamp((speed / sprint - 1.15) / 0.5, 0.0, 1.0));
        }
        // travel direction as the legs see it
        this.moveXO = this.moveX;
        this.moveZO = this.moveZ;
        this.hipYawO = this.hipYaw;
        this.strideO = this.stride;
        this.airborneO = this.airborne;
        this.crouchO = this.crouch;
        double yaw = Math.toRadians(this.yBodyRot);
        float localX = 0, localZ = 0;
        if (speed > 0.4) {
            localX = (float) ((dx * Math.cos(yaw) + dz * Math.sin(yaw)) / dist);
            localZ = (float) ((-dx * Math.sin(yaw) + dz * Math.cos(yaw)) / dist);
        }
        if (speed > 0.4 || this.gaitAmount < 0.1F) {
            this.moveX = Mth.lerp(0.35F, this.moveX, localX);
            this.moveZ = Mth.lerp(0.35F, this.moveZ, localZ);
        }
        float heading = (float) Math.toDegrees(Math.atan2(localX, localZ));
        if (Math.abs(heading) > 100.0F) {
            heading -= Math.copySign(180.0F, heading); // backing up: the hips face away from the travel
        }
        this.hipYaw = Mth.lerp(0.22F, this.hipYaw, Math.clamp(heading, -35.0F, 35.0F));
        boolean ground = this.onGround();
        this.airborne = Mth.lerp(ground ? 0.55F : 0.2F, this.airborne, ground ? 0.0F : 1.0F);
        this.crouchVel += -0.07F * this.crouch - 0.38F * this.crouchVel;
        this.crouch = Math.clamp(this.crouch + this.crouchVel, -0.12F, 1.1F);

        // stride lengthens with speed, like a real gait; sideways and backward steps are shorter
        double stride = cfg(TitanConfig.STRIDE_LENGTH) * (1.0 + 0.45 * Math.clamp(speed / sprint, 0.0, 1.0))
                * (1.0 - 0.42 * this.moveX * this.moveX) * (this.moveZ < 0 ? 1.0 + 0.28 * this.moveZ : 1.0);
        this.stride = (float) stride;
        // turning on the spot is stepping too
        float turned = Math.abs(Mth.wrapDegrees(this.yBodyRot - this.yBodyRotO));
        boolean pivoting = ground && speed < 0.4 && turned > 0.5F;

        if (ground && dist > 1.0E-4 && this.glideTicks <= 0) {
            this.strideAccum += dist / stride;
        }
        if (pivoting) {
            this.strideAccum += turned / 38.0;
        }
        // settle step: stopping mid-stride plants the trailing foot
        if (ground && !pivoting && speed < 0.4 && this.strideAccum > 0.4) {
            this.strideAccum = Math.min(1.0, this.strideAccum + 0.12); // brisk, but the foot is seen to land
        }
        while (this.strideAccum >= 1.0) {
            this.strideAccum -= 1.0;
            this.stepCount++;
            this.footfall((float) Math.clamp(0.35 + 0.65 * speed / sprint, 0.25, 1.2));
        }
        if (!pivoting && speed < 0.4 && this.strideAccum <= 0.4) {
            this.strideAccum *= 0.8; // drift back to standing
        }

        this.gaitPhase = (float) (Math.PI * (this.stepCount + this.strideAccum));
        float targetAmount = pivoting ? 0.55F : ground ? (float) Math.clamp(speed / cfg(TitanConfig.WALK_SPEED), 0.0, 1.0) : 0.3F;
        this.gaitAmount = Mth.lerp(0.25F, this.gaitAmount, targetAmount);

        // landing
        this.peakFall = Math.max(this.peakFall, (float) -this.travelled.y * 20.0F);
        if (ground && !this.wasOnGround && this.peakFall > 3.0F) {
            this.crouchVel += Math.clamp(this.peakFall * 0.034F, 0.1F, 0.55F);
        }
        if (ground && this.wasOnGround) {
            this.peakFall = 0;
        }
        if (ground && !this.wasOnGround) {
            double impact = Math.max(0.0, -this.lastVerticalSpeedForLanding());
            if (impact > 4.0) {
                this.onLanded(impact);
            }
        }
        this.wasOnGround = ground;
    }

    private double lastVerticalSpeedForLanding() {
        // Authoritative side knows its own velocity; observers estimate from position history.
        return this.canSimulateMovement() ? this.lastVerticalSpeed : this.travelled.y * 20.0 - 6.0;
    }

    private void footfall(float intensity) {
        if (!this.level().isClientSide()) {
            this.life.stomp((ServerLevel) this.level(), this.stepCount % 2 == 0, intensity);
            float pitch = 0.42F + this.random.nextFloat() * 0.08F;
            this.level().playSound(null, this.getX(), this.getY(), this.getZ(),
                    SoundEvents.IRON_GOLEM_STEP, SoundSource.NEUTRAL, 2.5F * intensity, pitch);
            this.level().playSound(null, this.getX(), this.getY(), this.getZ(),
                    TitanSounds.TITAN_STEP.get(), SoundSource.NEUTRAL, 1.4F * intensity, 0.92F + this.random.nextFloat() * 0.16F);
        } else if (pilotFeedback != null) {
            pilotFeedback.onFootfall(this, intensity);
        }
    }

    private void onLanded(double impactSpeed) {
        if (!this.level().isClientSide()) {
            float vol = (float) Math.clamp(impactSpeed / 10.0, 0.5, 3.0);
            this.level().playSound(null, this.getX(), this.getY(), this.getZ(),
                    SoundEvents.ANVIL_LAND, SoundSource.NEUTRAL, vol * 0.6F, 0.45F);
            this.level().playSound(null, this.getX(), this.getY(), this.getZ(),
                    SoundEvents.IRON_GOLEM_STEP, SoundSource.NEUTRAL, vol * 2.0F, 0.35F);
        } else if (pilotFeedback != null) {
            pilotFeedback.onLand(this, impactSpeed);
        }
    }

    // ------------------------------------------------------------------ misc entity behaviour

    @Override
    public boolean hurtServer(ServerLevel level, DamageSource source, float damage) {
        if (source.is(DamageTypeTags.IS_FALL) || source.is(DamageTypes.IN_WALL) || source.is(DamageTypes.DROWN)
                || source.is(DamageTypes.CRAMMING)) {
            return false;
        }
        // the pilot can't hurt their own titan
        if (source.getEntity() != null && this.hasPassenger(source.getEntity())) {
            return false;
        }
        if (this.kit.absorbs(level, source)) {
            return false;
        }
        damage = this.bladeBlock(level, source, damage);
        if (this.state() == TitanState.DROPPING || source.is(DamageTypes.IN_FIRE) || source.is(DamageTypes.CACTUS) || source.is(DamageTypes.SWEET_BERRY_BUSH)) {
            return false;
        }
        if (!source.is(DamageTypeTags.BYPASSES_INVULNERABILITY) && this.life.dooms(damage)) {
            super.hurtServer(level, source, 0.5F);
            this.life.doom();
            return true;
        }
        return super.hurtServer(level, source, damage);
    }

    /** Power fails, it folds to its knees, and then the reactor goes. */
    public static final int DEATH_TICKS = 34;

    @Override
    protected void tickDeath() {
        this.deathTime++;
        if (this.level() instanceof ServerLevel level) {
            if (this.deathTime == 1 && this.getControllingPassenger() instanceof ServerPlayer pilot) {
                this.life.eject(pilot);
            }
            if (this.deathTime == 1) {
                this.weaponSound(TitanSounds.SPIN_DOWN.get(), 2.0F, 0.5F);
            }
            if (this.deathTime >= DEATH_TICKS && !this.isRemoved()) {
                this.life.explode(level);
                this.remove(RemovalReason.KILLED);
            }
        }
    }

    @Override
    public boolean causeFallDamage(double fallDistance, float damageModifier, DamageSource damageSource) {
        return false;
    }

    /** Solid like a boat: players and mobs can stand on it and are blocked by it. The pilot is excluded by canCollideWith. */
    @Override
    public boolean canBeCollidedWith(@Nullable Entity other) {
        return this.isAlive();
    }

    @Override
    public boolean isPushable() {
        return false;
    }

    @Override
    public boolean canBreatheUnderwater() {
        return true;
    }

    @Override
    public boolean isAffectedByPotions() {
        return false;
    }

    @Override
    public HumanoidArm getMainArm() {
        return HumanoidArm.RIGHT;
    }

    @Override
    public boolean shouldShowName() {
        return false;
    }
}
