package com.titans;

import com.titans.entity.TitanAccess;
import com.titans.entity.TitanEntity;
import java.util.function.Consumer;
import net.minecraft.core.Holder;
import net.minecraft.core.registries.Registries;
import net.minecraft.gametest.framework.FunctionGameTestInstance;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.gametest.framework.TestData;
import net.minecraft.gametest.framework.TestEnvironmentDefinition;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.event.RegisterGameTestsEvent;
import net.neoforged.neoforge.registries.DeferredRegister;

/**
 * Headless checks that run on a real server via `./gradlew runGameTestServer`.
 * They drive TitanEntity.travel() directly (a real client would do this for the pilot), so the
 * movement numbers can be verified and logged without a window.
 */
public final class TitanGameTests {
    private static final Identifier EMPTY = Identifier.withDefaultNamespace("empty");
    private static final int SIZE = 24;

    private static ResourceKey<Consumer<GameTestHelper>> fn(String name) {
        return ResourceKey.create(Registries.TEST_FUNCTION, Identifier.fromNamespaceAndPath(TitansMod.MODID, name));
    }

    /** Built-in registry: test functions must be registered through RegisterEvent, not loaders (those run before mods load). */
    public static final DeferredRegister<Consumer<GameTestHelper>> FUNCTIONS =
            DeferredRegister.create(Registries.TEST_FUNCTION, TitansMod.MODID);

    static {
        FUNCTIONS.register("spawn_settle", () -> TitanGameTests::spawnSettle);
        FUNCTIONS.register("movement_curve", () -> TitanGameTests::movementCurve);
        FUNCTIONS.register("embark_rules", () -> TitanGameTests::embarkRules);
        FUNCTIONS.register("weapon", () -> TitanGameTests::weapon);
        FUNCTIONS.register("arsenal", () -> TitanGameTests::arsenal);
        FUNCTIONS.register("kit", () -> TitanGameTests::kit);
        FUNCTIONS.register("condition", () -> TitanGameTests::condition);
        FUNCTIONS.register("titanfall", () -> TitanGameTests::titanfall);
        FUNCTIONS.register("trees", () -> TitanGameTests::trees);
        FUNCTIONS.register("blade", () -> TitanGameTests::blade);
        FUNCTIONS.register("progress", () -> TitanGameTests::progress);
        FUNCTIONS.register("drums", () -> TitanGameTests::drums);
        FUNCTIONS.register("piloted_trees", () -> TitanGameTests::pilotedTrees);
        FUNCTIONS.register("autotitan", () -> TitanGameTests::autotitan);
    }

    public static void onRegister(RegisterGameTestsEvent event) {
        Holder<TestEnvironmentDefinition<?>> env = event.registerEnvironment(
                Identifier.fromNamespaceAndPath(TitansMod.MODID, "default"), new TestEnvironmentDefinition.AllOf());
        Holder<TestEnvironmentDefinition<?>> conditionAlone = event.registerEnvironment(
                Identifier.fromNamespaceAndPath(TitansMod.MODID, "condition_alone"), new TestEnvironmentDefinition.AllOf());
        Holder<TestEnvironmentDefinition<?>> titanfallAlone = event.registerEnvironment(
                Identifier.fromNamespaceAndPath(TitansMod.MODID, "titanfall_alone"), new TestEnvironmentDefinition.AllOf());
        Holder<TestEnvironmentDefinition<?>> autotitanAlone = event.registerEnvironment(
                Identifier.fromNamespaceAndPath(TitansMod.MODID, "autotitan_alone"), new TestEnvironmentDefinition.AllOf());
        Holder<TestEnvironmentDefinition<?>> arsenalAlone = event.registerEnvironment(
                Identifier.fromNamespaceAndPath(TitansMod.MODID, "arsenal_alone"), new TestEnvironmentDefinition.AllOf());
        Holder<TestEnvironmentDefinition<?>> kitAlone = event.registerEnvironment(
                Identifier.fromNamespaceAndPath(TitansMod.MODID, "kit_alone"), new TestEnvironmentDefinition.AllOf());
        event.registerTest(Identifier.fromNamespaceAndPath(TitansMod.MODID, "spawn_settle"),
                new FunctionGameTestInstance(fn("spawn_settle"), new TestData<>(env, EMPTY, 200, 0, true)));
        event.registerTest(Identifier.fromNamespaceAndPath(TitansMod.MODID, "embark_rules"),
                new FunctionGameTestInstance(fn("embark_rules"), new TestData<>(env, EMPTY, 140, 0, true)));
        event.registerTest(Identifier.fromNamespaceAndPath(TitansMod.MODID, "weapon"),
                new FunctionGameTestInstance(fn("weapon"), new TestData<>(env, EMPTY, 400, 0, true)));
        event.registerTest(Identifier.fromNamespaceAndPath(TitansMod.MODID, "arsenal"),
                new FunctionGameTestInstance(fn("arsenal"), new TestData<>(arsenalAlone, EMPTY, 400, 0, true)));
        event.registerTest(Identifier.fromNamespaceAndPath(TitansMod.MODID, "kit"),
                new FunctionGameTestInstance(fn("kit"), new TestData<>(kitAlone, EMPTY, 400, 0, true)));
        event.registerTest(Identifier.fromNamespaceAndPath(TitansMod.MODID, "condition"),
                new FunctionGameTestInstance(fn("condition"), new TestData<>(conditionAlone, EMPTY, 400, 0, true)));
        event.registerTest(Identifier.fromNamespaceAndPath(TitansMod.MODID, "titanfall"),
                new FunctionGameTestInstance(fn("titanfall"), new TestData<>(titanfallAlone, EMPTY, 400, 0, true)));
        event.registerTest(Identifier.fromNamespaceAndPath(TitansMod.MODID, "blade"),
                new FunctionGameTestInstance(fn("blade"), new TestData<>(env, EMPTY, 300, 0, true)));
        event.registerTest(Identifier.fromNamespaceAndPath(TitansMod.MODID, "drums"),
                new FunctionGameTestInstance(fn("drums"), new TestData<>(env, EMPTY, 400, 0, true)));
        event.registerTest(Identifier.fromNamespaceAndPath(TitansMod.MODID, "progress"),
                new FunctionGameTestInstance(fn("progress"), new TestData<>(env, EMPTY, 300, 0, true)));
        event.registerTest(Identifier.fromNamespaceAndPath(TitansMod.MODID, "piloted_trees"),
                new FunctionGameTestInstance(fn("piloted_trees"), new TestData<>(env, EMPTY, 500, 0, true)));
        event.registerTest(Identifier.fromNamespaceAndPath(TitansMod.MODID, "trees"),
                new FunctionGameTestInstance(fn("trees"), new TestData<>(env, EMPTY, 400, 0, true)));
        event.registerTest(Identifier.fromNamespaceAndPath(TitansMod.MODID, "autotitan"),
                new FunctionGameTestInstance(fn("autotitan"), new TestData<>(autotitanAlone, EMPTY, 400, 0, true)));
        event.registerTest(Identifier.fromNamespaceAndPath(TitansMod.MODID, "movement_curve"),
                new FunctionGameTestInstance(fn("movement_curve"), new TestData<>(env, EMPTY, 500, 0, true)));
    }

    private static void floor(GameTestHelper helper) {
        for (int x = 0; x < SIZE; x++) {
            for (int z = 0; z < SIZE; z++) {
                helper.setBlock(x, 0, z, Blocks.STONE);
            }
        }
    }

    private static void spawnSettle(GameTestHelper helper) {
        floor(helper);
        TitanEntity titan = helper.spawn(TitansMod.TITAN.get(), 12, 4, 12);
        // The test server has no players so the chunk is never entity-ticking; tick the titan ourselves.
        var settle = helper.startSequence();
        settle.thenExecuteFor(40, titan::tick);
        settle.thenExecute(() -> {
            TitansMod.LOGGER.info("[titans-test] settle: tickCount={} removed={} y={} onGround={} dm={} flags noPhysics={} effAi={} canSim={} entityTicking={} chunkLoaded={} pos={}",
                    titan.tickCount, titan.isRemoved(), titan.getY(), titan.onGround(), titan.getDeltaMovement(), titan.noPhysics, titan.isEffectiveAi(), titan.isLocalInstanceAuthoritative(), helper.getLevel().isPositionEntityTicking(titan.blockPosition()), helper.getLevel().hasChunkAt(titan.blockPosition()), titan.position());
            helper.assertTrue(titan.onGround(), net.minecraft.network.chat.Component.literal("titan should land"));
            helper.assertTrue(titan.getHealth() >= 499.0F, net.minecraft.network.chat.Component.literal("titan health " + titan.getHealth() + " of " + titan.getMaxHealth() + " last damage " + titan.getLastDamageSource()));
            helper.assertTrue(titan.getBoundingBox().getYsize() > 7.5, net.minecraft.network.chat.Component.literal("titan is big"));
        });
        settle.thenSucceed();
    }

    private static void weapon(GameTestHelper helper) {
        floor(helper);
        TitanEntity titan = helper.spawn(TitansMod.TITAN.get(), 12, 1, 4);
        net.minecraft.server.level.ServerPlayer pilot = helper.makeMockServerPlayerInLevel();
        net.minecraft.world.entity.monster.zombie.Zombie target = helper.spawn(net.minecraft.world.entity.EntityTypes.ZOMBIE, 12, 1, 16);
        target.setNoAi(true);
        float health = target.getHealth();
        var seq = helper.startSequence();
        seq.thenExecute(() -> {
            pilot.setPos(titan.position().add(0, 0, 3));
            titan.interact(pilot, net.minecraft.world.InteractionHand.MAIN_HAND, Vec3.ZERO);
        });
        seq.thenExecuteFor(TitanAccess.BOARDING.ticks + TitanAccess.BOOTING.ticks + 2, titan::tick);
        seq.thenExecute(() -> {
            helper.assertTrue(titan.canPilot() && titan.ammo() == com.titans.weapon.Xo16.MAGAZINE,
                    net.minecraft.network.chat.Component.literal("a ready titan starts with a full magazine"));
            // the cockpit is high above the floor: aim down at the zombie like a pilot would
            Vec3 toTarget = target.position().add(0, 1.0, 0).subtract(pilot.getEyePosition());
            pilot.setYRot((float) (Math.toDegrees(Math.atan2(-toTarget.x, toTarget.z))));
            pilot.setXRot((float) -Math.toDegrees(Math.atan2(toTarget.y, Math.sqrt(toTarget.x * toTarget.x + toTarget.z * toTarget.z))));
            titan.pilotFireHeld = true;
        });
        seq.thenExecuteFor(30, titan::tick);
        seq.thenExecute(() -> {
            TitansMod.LOGGER.info("[titans-test] weapon: ammo={} spin={} shots={} targetHealth={}",
                    titan.ammo(), titan.gunSpin(), titan.shotCount(), target.getHealth());
            helper.assertTrue(titan.gunSpin() >= 0.99F, net.minecraft.network.chat.Component.literal("the feed wheel spins up while the trigger is held"));
            helper.assertTrue(titan.shotCount() >= 8 && titan.ammo() == Math.max(0, com.titans.weapon.Xo16.MAGAZINE - titan.shotCount()),
                    net.minecraft.network.chat.Component.literal("rounds leave at a steady rate and use ammunition"));
            helper.assertTrue(target.getHealth() < health - 18.0F || target.isDeadOrDying(), net.minecraft.network.chat.Component.literal("a held trigger lands round after round on what the pilot aims at"));
            titan.pilotFireHeld = false;
            titan.pilotReloadQueued = true;
        });
        seq.thenExecuteFor(2, titan::tick);
        seq.thenExecute(() -> helper.assertTrue(titan.reloadLeft() > 0, net.minecraft.network.chat.Component.literal("reload starts")));
        seq.thenExecuteFor(com.titans.weapon.Xo16.RELOAD_TICKS + 2, titan::tick);
        seq.thenExecute(() -> {
            helper.assertTrue(titan.ammo() == com.titans.weapon.Xo16.MAGAZINE && titan.reloadLeft() == 0,
                    net.minecraft.network.chat.Component.literal("reload refills the magazine"));
            target.discard();
            net.minecraft.core.BlockPos wall = new net.minecraft.core.BlockPos(12, 1, 22);
            helper.setBlock(wall, net.minecraft.world.level.block.Blocks.DIRT);
            Vec3 toWall = Vec3.atCenterOf(helper.absolutePos(wall)).subtract(pilot.getEyePosition());
            pilot.setYRot((float) (Math.toDegrees(Math.atan2(-toWall.x, toWall.z))));
            pilot.setXRot((float) -Math.toDegrees(Math.atan2(toWall.y, Math.sqrt(toWall.x * toWall.x + toWall.z * toWall.z))));
            titan.pilotFireHeld = true;
        });
        seq.thenExecuteFor(20, titan::tick);
        seq.thenExecute(() -> {
            helper.assertBlockNotPresent(net.minecraft.world.level.block.Blocks.DIRT, new net.minecraft.core.BlockPos(12, 1, 22));
            titan.pilotFireHeld = false;
        });
        seq.thenSucceed();
    }

    private static void arsenal(GameTestHelper helper) {
        floor(helper);
        TitanEntity titan = helper.spawn(TitansMod.TITAN.get(), 12, 1, 4);
        net.minecraft.server.level.ServerPlayer pilot = helper.makeMockServerPlayerInLevel();
        var near = helper.spawn(net.minecraft.world.entity.EntityTypes.IRON_GOLEM, 12, 1, 10);
        var behind = helper.spawn(net.minecraft.world.entity.EntityTypes.IRON_GOLEM, 12, 1, 0);
        var far = helper.spawn(net.minecraft.world.entity.EntityTypes.IRON_GOLEM, 12, 1, 22);
        near.setNoAi(true);
        behind.setNoAi(true);
        far.setNoAi(true);
        java.util.Set<com.titans.entity.TitanRocket> rockets = new java.util.HashSet<>();
        Runnable tick = () -> {
            titan.tick();
            rockets.addAll(helper.getLevel().getEntitiesOfClass(com.titans.entity.TitanRocket.class, titan.getBoundingBox().inflate(64)));
            for (var rocket : rockets) {
                if (!rocket.isRemoved()) {
                    rocket.tick();
                }
            }
        };
        var seq = helper.startSequence();
        seq.thenExecute(() -> {
            pilot.setPos(titan.position().add(0, 0, 3));
            titan.interact(pilot, net.minecraft.world.InteractionHand.MAIN_HAND, Vec3.ZERO);
        });
        seq.thenExecuteFor(TitanAccess.BOARDING.ticks + TitanAccess.BOOTING.ticks + 2, titan::tick);
        seq.thenExecute(() -> {
            titan.setYRot(0);
            titan.pilotStrokeQueued = true;
            titan.pilotFireHeld = true;
        });
        seq.thenExecuteFor(com.titans.weapon.Arsenal.STRIKE_TICK + 3, tick);
        seq.thenExecute(() -> {
            TitansMod.LOGGER.info("[titans-test] sword: near={} behind={} far={} shots={}", near.getHealth(), behind.getHealth(), far.getHealth(), titan.shotCount());
            helper.assertTrue(near.getHealth() <= near.getMaxHealth() - 40, net.minecraft.network.chat.Component.literal("the sword cuts what stands in front"));
            helper.assertTrue(behind.getHealth() == behind.getMaxHealth() && far.getHealth() == far.getMaxHealth(),
                    net.minecraft.network.chat.Component.literal("and nothing behind or out of reach"));
            helper.assertTrue(titan.shotCount() == 0, net.minecraft.network.chat.Component.literal("the gun cannot fire while the hand is on the sword"));
            titan.pilotFireHeld = false;
            near.discard();
        });
        seq.thenExecuteFor(com.titans.weapon.Arsenal.STROKE_TICKS, tick);
        seq.thenExecute(() -> {
            helper.assertTrue(titan.strokeLeft() == 0, net.minecraft.network.chat.Component.literal("the sword goes back on its clamp"));
            Vec3 to = far.getBoundingBox().getCenter().subtract(pilot.getEyePosition());
            pilot.setYRot((float) Math.toDegrees(Math.atan2(-to.x, to.z)));
            pilot.setXRot((float) -Math.toDegrees(Math.atan2(to.y, Math.sqrt(to.x * to.x + to.z * to.z))));
            titan.pilotSalvoQueued = true;
        });
        seq.thenExecuteFor(com.titans.weapon.Arsenal.SALVO_TICKS + 30, tick);
        seq.thenExecute(() -> {
            TitansMod.LOGGER.info("[titans-test] salvo: rockets={} far={} titan={} pilot={}", rockets.size(), far.getHealth(), titan.getHealth(), pilot.getHealth());
            helper.assertTrue(rockets.size() == com.titans.weapon.Arsenal.ROCKETS, net.minecraft.network.chat.Component.literal("six missiles leave, got " + rockets.size()));
            helper.assertTrue(rockets.stream().allMatch(net.minecraft.world.entity.Entity::isRemoved), net.minecraft.network.chat.Component.literal("every missile finds something"));
            helper.assertTrue(far.getHealth() < far.getMaxHealth() - 30 || far.isDeadOrDying(), net.minecraft.network.chat.Component.literal("the lock is hit, health " + far.getHealth()));
            helper.assertTrue(titan.getHealth() == titan.getMaxHealth() && pilot.getHealth() == pilot.getMaxHealth(),
                    net.minecraft.network.chat.Component.literal("the Titan and its pilot are safe from their own missiles"));
            helper.assertTrue(titan.salvoWait() > 0, net.minecraft.network.chat.Component.literal("the pod reloads"));
        });
        seq.thenSucceed();
    }

    private static void kit(GameTestHelper helper) {
        floor(helper);
        TitanEntity titan = helper.spawn(TitansMod.TITAN.get(), 12, 1, 4);
        net.minecraft.server.level.ServerPlayer pilot = helper.makeMockServerPlayerInLevel();
        var golem = helper.spawn(net.minecraft.world.entity.EntityTypes.IRON_GOLEM, 12, 1, 9);
        golem.setNoAi(true);
        var level = helper.getLevel();
        var seq = helper.startSequence();
        seq.thenExecute(() -> {
            pilot.setPos(titan.position().add(0, 0, 3));
            titan.interact(pilot, net.minecraft.world.InteractionHand.MAIN_HAND, Vec3.ZERO);
        });
        seq.thenExecuteFor(TitanAccess.BOARDING.ticks + TitanAccess.BOOTING.ticks + 2, titan::tick);
        seq.thenExecute(() -> {
            pilot.setYRot(0);
            pilot.setXRot(0);
            titan.pilotShield(true);
        });
        seq.thenExecuteFor(4, titan::tick);
        seq.thenExecute(() -> {
            helper.assertTrue(titan.vortexUp(), why("the vortex opens"));
            var arrow = new net.minecraft.world.entity.projectile.arrow.Arrow(net.minecraft.world.entity.EntityTypes.ARROW, level);
            arrow.setPos(pilot.getEyePosition().add(0, 0, 7));
            arrow.setDeltaMovement(0, 0, -1.5);
            level.addFreshEntity(arrow);
            titan.tick();
            helper.assertTrue(arrow.isRemoved() && titan.vortexCaught() == 1, why("and catches an arrow, holding " + titan.vortexCaught()));
        });
        seq.thenExecuteFor(com.titans.weapon.Arsenal.VORTEX_TICKS, titan::tick);
        seq.thenExecute(() -> {
            helper.assertTrue(!titan.vortexUp(), why("it runs out of power"));
            titan.pilotShield(false);
            titan.pilotKit(3);
        });
        seq.thenExecuteFor(40, titan::tick);
        seq.thenExecute(() -> {
            helper.assertTrue(titan.vortexCaught() == 0, why("what it caught is thrown back"));
            helper.assertTrue(golem.getHealth() < golem.getMaxHealth() - 8, why("electric smoke burns what stands in it, health " + golem.getHealth()));
            helper.assertTrue(titan.getHealth() == titan.getMaxHealth() && pilot.getHealth() == pilot.getMaxHealth(), why("but not the Titan"));
            helper.assertTrue(titan.smokeWait() > 0 && titan.coreCharge() > 0 && titan.coreCharge() < 1, why("the core builds up"));
            titan.pilotKit(4);
            titan.tick();
            helper.assertTrue(titan.coreLeft() == 0, why("and cannot be spent early"));
        });
        seq.thenSucceed();
    }

    private static net.minecraft.network.chat.Component why(String text) {
        return net.minecraft.network.chat.Component.literal(text);
    }

    private static void condition(GameTestHelper helper) {
        floor(helper);
        TitanEntity titan = helper.spawn(TitansMod.TITAN.get(), 12, 1, 12);
        net.minecraft.server.level.ServerPlayer pilot = helper.makeMockServerPlayerInLevel();
        var seq = helper.startSequence();
        seq.thenExecute(() -> {
            pilot.setPos(titan.position().add(0, 0, 3));
            titan.interact(pilot, net.minecraft.world.InteractionHand.MAIN_HAND, Vec3.ZERO);
        });
        seq.thenExecuteFor(TitanAccess.BOARDING.ticks + TitanAccess.BOOTING.ticks + 2, titan::tick);
        seq.thenExecute(() -> {
            var level = helper.getLevel();
            titan.hurtServer(level, level.damageSources().generic(), 5000);
            helper.assertTrue(titan.state() == com.titans.entity.TitanState.DOOMED && titan.isAlive() && titan.getHealth() > 50,
                    why("a killing blow dooms the Titan first, health " + titan.getHealth()));
            helper.assertTrue(pilot.getVehicle() == titan, why("the pilot gets a chance to leave"));
            double before = pilot.getY();
            helper.assertTrue(titan.requestEject(pilot), why("the ejection handle works"));
            helper.assertTrue(pilot.getVehicle() == null && pilot.getY() > titan.getY() + 8 && pilot.getDeltaMovement().y > 2,
                    why("the pilot is thrown clear above the hull, from " + before + " to " + pilot.getY() + " at " + pilot.getDeltaMovement().y));
        });
        seq.thenExecuteFor(28, titan::tick);
        seq.thenExecute(() -> helper.assertTrue(titan.isDeadOrDying() && !titan.isRemoved(), why("the reactor fails after the ejection")));
        seq.thenExecuteFor(TitanEntity.DEATH_TICKS + 4, () -> {
            if (!titan.isRemoved()) {
                titan.tick();
            }
        });
        seq.thenExecute(() -> {
            helper.assertTrue(titan.isRemoved(), why("and the Titan is gone"));
            helper.assertTrue(pilot.isAlive(), why("the pilot survives"));
        });
        seq.thenSucceed();
    }

    private static void titanfall(GameTestHelper helper) {
        floor(helper);
        net.minecraft.server.level.ServerPlayer caller = helper.makeMockServerPlayerInLevel();
        TitanEntity titan = helper.spawn(TitansMod.TITAN.get(), 12, 24, 12);
        TitanEntity.pin(TitanConfig.PROTECT_STRUCTURES, false); // wherever the test lands there may be a generated village
        helper.setBlock(new net.minecraft.core.BlockPos(12, 1, 17), net.minecraft.world.level.block.Blocks.DIRT);
        helper.setBlock(new net.minecraft.core.BlockPos(12, 1, 20), net.minecraft.world.level.block.Blocks.DIRT);
        titan.beginDrop(caller);
        var under = helper.spawn(net.minecraft.world.entity.EntityTypes.HUSK, 12, 1, 13);
        under.setNoAi(true);
        double[] fall = {titan.getY()};
        var seq = helper.startSequence();
        seq.thenExecuteFor(4, titan::tick);
        seq.thenExecute(() -> helper.assertTrue(fall[0] - titan.getY() > 9, why("it comes down fast, fell " + (fall[0] - titan.getY()))));
        seq.thenExecuteFor(8, titan::tick);
        seq.thenExecute(() -> {
            helper.assertTrue(titan.state() == com.titans.entity.TitanState.LANDED && titan.onGround(), why("and lands on its feet, " + titan.state()));
            helper.assertTrue(under.isDeadOrDying(), why("nothing survives directly beneath"));
            helper.assertTrue(titan.getHealth() == titan.getMaxHealth(), why("the fall does not hurt it"));
            helper.assertTrue(titan.isOwnedBy(caller), why("it belongs to whoever called it"));
            helper.assertBlockNotPresent(net.minecraft.world.level.block.Blocks.DIRT, new net.minecraft.core.BlockPos(12, 1, 17));
            helper.assertBlockNotPresent(net.minecraft.world.level.block.Blocks.STONE, new net.minecraft.core.BlockPos(12, 0, 17));
            helper.assertBlockPresent(net.minecraft.world.level.block.Blocks.DIRT, new net.minecraft.core.BlockPos(12, 1, 20));
            TitanEntity.unpinAll();
        });
        seq.thenExecuteFor(com.titans.entity.TitanState.LANDED_TICKS + 2, titan::tick);
        seq.thenExecute(() -> helper.assertTrue(titan.state() == com.titans.entity.TitanState.NORMAL, why("then stands up")));
        seq.thenSucceed();
    }

    private static void trees(GameTestHelper helper) {
        floor(helper);
        for (int y = 1; y <= 6; y++) {
            helper.setBlock(new net.minecraft.core.BlockPos(12, y, 12), net.minecraft.world.level.block.Blocks.OAK_LOG);
        }
        for (int x = 10; x <= 14; x++) {
            for (int z = 10; z <= 14; z++) {
                for (int y = 5; y <= 7; y++) {
                    if (x != 12 || z != 12 || y == 7) {
                        helper.setBlock(new net.minecraft.core.BlockPos(x, y, z), net.minecraft.world.level.block.Blocks.OAK_LEAVES);
                    }
                }
            }
        }
        // a log cabin wall has no leaves and must stand
        for (int y = 1; y <= 3; y++) {
            helper.setBlock(new net.minecraft.core.BlockPos(4, y, 6), net.minecraft.world.level.block.Blocks.OAK_LOG);
        }
        TitanEntity titan = helper.spawn(TitansMod.TITAN.get(), 12, 1, 4);
        titan.simulatedPilot = true;
        titan.setYRot(0);
        titan.simulatedInput = new Vec3(0, 0, 1);
        var seq = helper.startSequence();
        seq.thenExecuteFor(50, titan::tick);
        seq.thenExecute(() -> {
            helper.assertBlockPresent(net.minecraft.world.level.block.Blocks.AIR, new net.minecraft.core.BlockPos(12, 4, 12));
            helper.assertBlockPresent(net.minecraft.world.level.block.Blocks.OAK_LOG, new net.minecraft.core.BlockPos(4, 2, 6));
        });
        seq.thenSucceed();
    }

    /** A real pilot's client moves the Titan by packets before the server ticks it, so the server sees no step of its own. */
    private static void pilotedTrees(GameTestHelper helper) {
        floor(helper);
        for (int y = 1; y <= 6; y++) {
            helper.setBlock(new net.minecraft.core.BlockPos(12, y, 14), net.minecraft.world.level.block.Blocks.OAK_LOG);
        }
        for (int x = 10; x <= 14; x++) {
            for (int z = 12; z <= 16; z++) {
                helper.setBlock(new net.minecraft.core.BlockPos(x, 7, z), net.minecraft.world.level.block.Blocks.OAK_LEAVES);
            }
        }
        TitanEntity titan = helper.spawn(TitansMod.TITAN.get(), 12, 1, 4);
        net.minecraft.server.level.ServerPlayer pilot = helper.makeMockServerPlayerInLevel();
        var cow = helper.spawn(net.minecraft.world.entity.EntityTypes.COW, 12, 1, 9);
        cow.setNoAi(true);
        var seq = helper.startSequence();
        seq.thenExecute(() -> {
            pilot.setPos(titan.position().add(0, 0, 3));
            titan.interact(pilot, net.minecraft.world.InteractionHand.MAIN_HAND, Vec3.ZERO);
        });
        seq.thenExecuteFor(TitanAccess.BOARDING.ticks + TitanAccess.BOOTING.ticks + 2, titan::tick);
        int[] steps = {0};
        seq.thenExecuteFor(48, () -> {
            if (steps[0]++ < 34) {
                titan.setPos(titan.position().add(0, 0, 0.26)); // what the movement packet does
                titan.setOnGround(true);
            }
            titan.setOldPosAndRot();
            titan.tick();
        });
        seq.thenExecute(() -> {
            helper.assertBlockPresent(net.minecraft.world.level.block.Blocks.AIR, new net.minecraft.core.BlockPos(12, 4, 14));
            helper.assertTrue(cow.getHealth() < cow.getMaxHealth() || !cow.isAlive(), why("the pilot's footsteps hurt what is underfoot"));
        });
        seq.thenSucceed();
    }

    private static void blade(GameTestHelper helper) {
        floor(helper);
        TitanEntity titan = helper.spawn(TitansMod.TITAN.get(), 12, 1, 4);
        net.minecraft.server.level.ServerPlayer pilot = helper.makeMockServerPlayerInLevel();
        var near = helper.spawn(net.minecraft.world.entity.EntityTypes.IRON_GOLEM, 12, 1, 10);
        near.setNoAi(true);
        var seq = helper.startSequence();
        seq.thenExecute(() -> {
            pilot.setPos(titan.position().add(0, 0, 3));
            titan.interact(pilot, net.minecraft.world.InteractionHand.MAIN_HAND, Vec3.ZERO);
        });
        seq.thenExecuteFor(TitanAccess.BOARDING.ticks + TitanAccess.BOOTING.ticks + 2, titan::tick);
        seq.thenExecute(() -> {
            titan.setYRot(0);
            helper.setBlock(new net.minecraft.core.BlockPos(12, 1, 8), net.minecraft.world.level.block.Blocks.DIRT);
            helper.setBlock(new net.minecraft.core.BlockPos(13, 2, 8), net.minecraft.world.level.block.Blocks.OAK_PLANKS);
            helper.setBlock(new net.minecraft.core.BlockPos(11, 1, 8), net.minecraft.world.level.block.Blocks.OBSIDIAN);
            helper.setBlock(new net.minecraft.core.BlockPos(12, 1, 20), net.minecraft.world.level.block.Blocks.DIRT);
            titan.pilotBlade(true);
            helper.assertTrue(titan.bladeOut(), why("2 draws the blade"));
            titan.pilotFireHeld = true; // a click in sword mode is a cut, never a shot
        });
        seq.thenExecuteFor(com.titans.weapon.Arsenal.BLADE_DRAW_TICKS - 2, titan::tick);
        seq.thenExecute(() -> helper.assertTrue(near.getHealth() == near.getMaxHealth(), why("nothing is cut while the blade is still coming out")));
        seq.thenExecuteFor(com.titans.weapon.Arsenal.BLADE_STRIKE_TICK + 6, titan::tick);
        seq.thenExecute(() -> {
            helper.assertTrue(near.getHealth() <= near.getMaxHealth() - 55, why("a click cuts hard"));
            helper.assertTrue(titan.shotCount() == 0, why("the gun stays quiet in sword mode"));
            helper.assertBlockPresent(net.minecraft.world.level.block.Blocks.OBSIDIAN, new net.minecraft.core.BlockPos(11, 1, 8));
            helper.assertBlockPresent(net.minecraft.world.level.block.Blocks.DIRT, new net.minecraft.core.BlockPos(12, 1, 20));
            helper.assertBlockNotPresent(net.minecraft.world.level.block.Blocks.DIRT, new net.minecraft.core.BlockPos(12, 1, 8));
            helper.assertBlockNotPresent(net.minecraft.world.level.block.Blocks.OAK_PLANKS, new net.minecraft.core.BlockPos(13, 2, 8));
            titan.pilotFireHeld = false;
        });
        seq.thenExecuteFor(com.titans.weapon.Arsenal.BLADE_STROKE_TICKS + 4, titan::tick);
        seq.thenExecute(() -> {
            titan.pilotShield(true);
            titan.pilotReloadQueued = true;
        });
        seq.thenExecuteFor(4, titan::tick);
        seq.thenExecute(() -> {
            helper.assertTrue(titan.blocking(), why("the right button raises the blade"));
            helper.assertTrue(titan.reloadLeft() == 0, why("no reloading with the blade out"));
            float before = titan.getHealth();
            titan.hurtServer(helper.getLevel(), helper.getLevel().damageSources().mobAttack(near), 20);
            TitansMod.LOGGER.info("[titans-test] block: {} -> {}", before, titan.getHealth());
            helper.assertTrue(before - titan.getHealth() < 6, why("a blow from the front is turned aside"));
            helper.assertTrue(titan.parrySeconds(0) >= 0 && titan.parrySeconds(0) < 0.2F, why("the blade is knocked by the blow"));
            titan.pilotShield(false);
            titan.pilotBlade(false);
        });
        seq.thenExecuteFor(2, titan::tick);
        seq.thenExecute(() -> helper.assertTrue(!titan.bladeOut() && !titan.blocking(), why("1 puts the blade away and the gun is back")));
        seq.thenSucceed();
    }

    /** With drums required, a reload costs one from the pilot's inventory, and none means no reload. */
    private static void drums(GameTestHelper helper) {
        floor(helper);
        TitanEntity titan = helper.spawn(TitansMod.TITAN.get(), 12, 1, 4);
        net.minecraft.server.level.ServerPlayer pilot = helper.makeMockServerPlayerInLevel();
        pilot.setGameMode(net.minecraft.world.level.GameType.SURVIVAL);
        var seq = helper.startSequence();
        seq.thenExecute(() -> {
            pilot.setPos(titan.position().add(0, 0, 3));
            titan.interact(pilot, net.minecraft.world.InteractionHand.MAIN_HAND, Vec3.ZERO);
        });
        seq.thenExecuteFor(TitanAccess.BOARDING.ticks + TitanAccess.BOOTING.ticks + 2, titan::tick);
        seq.thenExecute(() -> {
            TitanEntity.pin(TitanConfig.REQUIRE_AMMO, true);
            pilot.gameMode.changeGameModeForPlayer(net.minecraft.world.level.GameType.SURVIVAL);
            titan.pilotFireHeld = true;
        });
        seq.thenExecuteFor(14, titan::tick);
        seq.thenExecute(() -> {
            titan.pilotFireHeld = false;
            helper.assertTrue(titan.ammo() < com.titans.weapon.Xo16.MAGAZINE, why("some rounds are gone"));
            titan.pilotReloadQueued = true;
        });
        seq.thenExecuteFor(3, titan::tick);
        seq.thenExecute(() -> {
            helper.assertTrue(titan.reloadLeft() == 0, why("no drum in the inventory: no reload, left=" + titan.reloadLeft() + " canPilot=" + titan.canPilot() + " passenger=" + titan.getControllingPassenger() + " creative=" + pilot.isCreative() + " ammo=" + titan.ammo()));
            pilot.getInventory().add(new net.minecraft.world.item.ItemStack(TitansMod.DRUM.get(), 2));
            titan.pilotReloadQueued = true;
        });
        seq.thenExecuteFor(3, titan::tick);
        seq.thenExecute(() -> {
            helper.assertTrue(titan.reloadLeft() > 0, why("with a drum it reloads"));
            int left = 0;
            for (int i = 0; i < pilot.getInventory().getContainerSize(); i++) {
                if (pilot.getInventory().getItem(i).is(TitansMod.DRUM.get())) {
                    left += pilot.getInventory().getItem(i).getCount();
                }
            }
            helper.assertTrue(left == 1, why("and uses one drum, " + left + " left"));
            TitanEntity.unpinAll();
        });
        seq.thenSucceed();
    }

    /** Upkeep, orders, advancements and the wait for the next Titan. */
    private static void progress(GameTestHelper helper) {
        floor(helper);
        TitanEntity titan = helper.spawn(TitansMod.TITAN.get(), 12, 1, 4);
        net.minecraft.server.level.ServerPlayer player = helper.makeMockServerPlayerInLevel();
        player.setGameMode(net.minecraft.world.level.GameType.SURVIVAL);
        var seq = helper.startSequence();
        seq.thenExecute(() -> {
            // every advancement of the mod parsed and is known to the game
            for (String id : new String[] {"root", "standby", "link", "slice", "block", "timber", "wrecking", "vortex", "core", "orders", "repair", "battery", "eject"}) {
                helper.assertTrue(helper.getLevel().getServer().getAdvancements().get(Identifier.fromNamespaceAndPath(TitansMod.MODID, id)) != null, why("advancement " + id + " is loaded"));
            }
            com.titans.network.TitanAdvancements.grant(player, "standby");
            var holder = helper.getLevel().getServer().getAdvancements().get(Identifier.fromNamespaceAndPath(TitansMod.MODID, "standby"));
            helper.assertTrue(player.getAdvancements().getOrStartProgress(holder).isDone(), why("an advancement is awarded"));
            // plating mends, a battery refits
            titan.hurtServer(helper.getLevel(), helper.getLevel().damageSources().generic(), 300);
            float hurt = titan.getHealth();
            helper.assertTrue(hurt < titan.getMaxHealth() - 100, why("the Titan is damaged, " + hurt));
            player.setItemInHand(net.minecraft.world.InteractionHand.MAIN_HAND, new net.minecraft.world.item.ItemStack(TitansMod.PLATING.get(), 2));
            player.setPos(titan.position().add(0, 0, 3));
            titan.interact(player, net.minecraft.world.InteractionHand.MAIN_HAND, Vec3.ZERO);
            helper.assertTrue(titan.getHealth() >= hurt + 240, why("plating mends the armour, " + hurt + " -> " + titan.getHealth()));
            helper.assertTrue(player.getMainHandItem().getCount() == 1, why("and is used up"));
            player.setItemInHand(net.minecraft.world.InteractionHand.MAIN_HAND, new net.minecraft.world.item.ItemStack(TitansMod.BATTERY.get()));
            titan.interact(player, net.minecraft.world.InteractionHand.MAIN_HAND, Vec3.ZERO);
            helper.assertTrue(titan.getDashCharges() >= titan.maxDashCharges() - 0.01F && titan.coreCharge() >= 0.5F, why("a battery refits the dash and the core"));
            helper.assertTrue(player.getMainHandItem().isEmpty(), why("and is used up"));
            // the orders go round: follow, hold, hunt, follow
            helper.assertTrue(titan.orders() == 0, why("it starts out following"));
            titan.cycleOrders(player);
            helper.assertTrue(titan.orders() == 1, why("hold"));
            titan.cycleOrders(player);
            helper.assertTrue(titan.orders() == 2, why("hunt"));
            titan.cycleOrders(player);
            helper.assertTrue(titan.orders() == 0, why("and round again"));
            // a player whose Titan was lost has to wait for the next
            player.setData(TitansMod.READY_AT, helper.getLevel().getGameTime() + 400);
            player.setItemInHand(net.minecraft.world.InteractionHand.MAIN_HAND, new net.minecraft.world.item.ItemStack(TitansMod.BEACON.get()));
            var result = TitansMod.BEACON.get().use(helper.getLevel(), player, net.minecraft.world.InteractionHand.MAIN_HAND);
            helper.assertTrue(result == net.minecraft.world.InteractionResult.FAIL, why("the beacon is refused while the next Titan is built, " + result));
        });
        seq.thenSucceed();
    }

    private static void autotitan(GameTestHelper helper) {
        floor(helper);
        TitanEntity titan = helper.spawn(TitansMod.TITAN.get(), 12, 1, 4);
        var enemy = helper.spawn(net.minecraft.world.entity.EntityTypes.HUSK, 12, 1, 20);
        var cow = helper.spawn(net.minecraft.world.entity.EntityTypes.COW, 6, 1, 14);
        enemy.setNoAi(true);
        cow.setNoAi(true);
        var seq = helper.startSequence();
        seq.thenExecuteFor(12, titan::tick);
        seq.thenExecute(() -> helper.assertTrue(titan.armed(), why("an empty Titan raises its gun at a monster")));
        seq.thenExecuteFor(90, titan::tick);
        seq.thenExecute(() -> {
            helper.assertTrue(enemy.isDeadOrDying(), why("and deals with it, health " + enemy.getHealth() + " shots " + titan.shotCount()));
            helper.assertTrue(cow.getLastHurtByMob() != titan, why("but leaves the cow alone"));
        });
        seq.thenExecuteFor(12, titan::tick);
        seq.thenExecute(() -> helper.assertTrue(!titan.armed(), why("then lowers it")));
        seq.thenSucceed();
    }

    private static double speed(TitanEntity t) {
        Vec3 d = t.getDeltaMovement();
        return Math.sqrt(d.x * d.x + d.z * d.z) * 20.0;
    }

    private static void movementCurve(GameTestHelper helper) {
        floor(helper);
        TitanEntity titan = helper.spawn(TitansMod.TITAN.get(), 12, 1, 4);
        titan.simulatedPilot = true;
        titan.setYRot(0);
        double[] sample = new double[8];
        var seq = helper.startSequence();
        seq.thenExecute(() -> {
            // Run the controlled ticks as a batch. In entity-ticking chunks a live world tick
            // between samples would otherwise advance the Titan a second time.
            for (int tick = 0; tick < 10; tick++) {
                titan.tick();
            }
            titan.pilotSprint = false;
            titan.simulatedInput = new Vec3(0, 0, 1);
            for (int tick = 1; tick <= 60; tick++) {
                titan.tick();
                switch (tick) {
                    case 5 -> sample[0] = speed(titan);
                    case 10 -> sample[1] = speed(titan);
                    case 20 -> sample[2] = speed(titan);
                    case 40 -> sample[3] = speed(titan);
                    case 60 -> sample[4] = speed(titan);
                    default -> { }
                }
            }

            titan.pilotDashQueued = true;
            titan.simulatedInput = Vec3.ZERO;
            float peak = 0;
            for (int tick = 1; tick <= 80; tick++) {
                titan.tick();
                if (tick <= 3) {
                    peak = Math.max(peak, (float) speed(titan));
                }
                switch (tick) {
                    case 10 -> sample[5] = speed(titan);
                    case 30 -> sample[6] = speed(titan);
                    case 80 -> sample[7] = speed(titan);
                    default -> { }
                }
            }
            TitansMod.LOGGER.info("[titans-test] walk ramp b/s  t=0.25s:{} 0.5s:{} 1.0s:{} 2.0s:{} 3.0s:{}",
                    f(sample[0]), f(sample[1]), f(sample[2]), f(sample[3]), f(sample[4]));
            TitansMod.LOGGER.info("[titans-test] dash right after impulse: {} b/s", f(peak));
            TitansMod.LOGGER.info("[titans-test] coast  0.5s:{} 1.5s:{} 4.0s:{} b/s  dashCharges left {}",
                    f(sample[5]), f(sample[6]), f(sample[7]), titan.getDashCharges());
            helper.assertTrue(sample[0] > 1.5 && sample[0] < 4.2, net.minecraft.network.chat.Component.literal("0.25s speed should show a heavy wind-up, was " + sample[0]));
            helper.assertTrue(sample[4] > 4.5 && sample[4] < 6.0, net.minecraft.network.chat.Component.literal("walk top speed ~5.2 b/s, was " + sample[4]));
            helper.assertTrue(peak > 12.0, net.minecraft.network.chat.Component.literal("dash should add big speed, was " + peak));
            helper.assertTrue(sample[7] < 0.5, net.minecraft.network.chat.Component.literal("friction should stop it, was " + sample[7]));
        });
        seq.thenSucceed();
    }

    private static void embarkRules(GameTestHelper helper) {
        floor(helper);
        TitanEntity titan = helper.spawn(TitansMod.TITAN.get(), 12, 1, 12);
        net.minecraft.server.level.ServerPlayer a = helper.makeMockServerPlayerInLevel();
        net.minecraft.server.level.ServerPlayer b = helper.makeMockServerPlayerInLevel();
        var seq = helper.startSequence();
        seq.thenExecuteFor(4, titan::tick);
        seq.thenExecute(() -> {
            a.setPos(titan.position().add(0, 0, 3));
            var r = titan.interact(a, net.minecraft.world.InteractionHand.MAIN_HAND, Vec3.ZERO);
            helper.assertTrue(a.getVehicle() == titan, net.minecraft.network.chat.Component.literal("right-click should embark, result " + r));
            helper.assertTrue(titan.access() == TitanAccess.BOARDING && !titan.canPilot(),
                    net.minecraft.network.chat.Component.literal("boarding reserves the seat before giving the pilot control"));
            helper.assertTrue(!titan.requestExit(a), net.minecraft.network.chat.Component.literal("cannot exit mid-boarding"));
            titan.interact(b, net.minecraft.world.InteractionHand.MAIN_HAND, Vec3.ZERO);
            helper.assertTrue(b.getVehicle() == null, net.minecraft.network.chat.Component.literal("second player must not board"));
            helper.assertTrue(titan.isOwnedBy(a), net.minecraft.network.chat.Component.literal("sitting down makes a player its pilot"));
            helper.assertTrue(titan.canBeCollidedWith(b) && !titan.canCollideWith(a), net.minecraft.network.chat.Component.literal("solid to others, not to its pilot"));
        });
        seq.thenExecuteFor(TitanAccess.BOARDING.ticks + 1, titan::tick);
        seq.thenExecute(() -> {
            helper.assertTrue(titan.access() == TitanAccess.BOOTING && !titan.canPilot() && a.getVehicle() == titan,
                    net.minecraft.network.chat.Component.literal("the hatch closes before the cockpit boots"));
            helper.assertTrue(!titan.requestExit(a), net.minecraft.network.chat.Component.literal("booting holds the seat"));
        });
        seq.thenExecuteFor(TitanAccess.BOOTING.ticks, titan::tick);
        seq.thenExecute(() -> {
            helper.assertTrue(titan.canPilot() && titan.getControllingPassenger() == a,
                    net.minecraft.network.chat.Component.literal("boot completes and grants control"));
            a.setShiftKeyDown(true);
            a.stopRiding();
            helper.assertTrue(a.getVehicle() == titan, net.minecraft.network.chat.Component.literal("sneaking must not eject the pilot"));
            a.setShiftKeyDown(false);
        });
        seq.thenExecute(() -> {
            helper.assertTrue(titan.requestExit(a), net.minecraft.network.chat.Component.literal("stopped titan with a safe landing can exit"));
            helper.assertTrue(titan.access() == TitanAccess.EXITING && a.getVehicle() == titan && !titan.canPilot(),
                    net.minecraft.network.chat.Component.literal("exit holds the seat and locks controls until the descent finishes"));
        });
        seq.thenExecuteFor(TitanAccess.EXITING.ticks + 1, titan::tick);
        seq.thenExecute(() -> {
            helper.assertTrue(a.getVehicle() == null && titan.canPilot(),
                    net.minecraft.network.chat.Component.literal("pilot exits and the seat resets"));
            b.setPos(titan.position().add(0, 0, 3));
            titan.interact(b, net.minecraft.world.InteractionHand.MAIN_HAND, Vec3.ZERO);
            helper.assertTrue(b.getVehicle() == titan, net.minecraft.network.chat.Component.literal("next pilot can board"));
            titan.discard();
            helper.assertTrue(b.getVehicle() == null, net.minecraft.network.chat.Component.literal("pilot freed if the titan is removed mid-boarding"));
        });
        seq.thenSucceed();
    }

    private static String f(double v) {
        return String.format("%.2f", v);
    }

    private TitanGameTests() {}
}
