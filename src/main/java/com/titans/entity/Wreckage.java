package com.titans.entity;

import com.titans.TitanConfig;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.Iterator;
import java.util.List;
import java.util.Map;
import org.jspecify.annotations.Nullable;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.tags.BlockTags;
import net.minecraft.world.level.gamerules.GameRules;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;

/**
 * What a Titan's weapons do to the world: the sword cuts through whatever is soft enough in its arc and fells trees, and the
 * XO-16's rounds wear a block down, cracking it, until it gives. Nothing with an inventory, nothing hard, nothing when mob griefing
 * is off or the pilot may not build there.
 */
final class Wreckage {
    /** Furniture and fittings a Titan leaves alone: beds, doors and the like, whoever built them (data/titans/tags/block/titan_proof.json). */
    static final net.minecraft.tags.TagKey<net.minecraft.world.level.block.Block> PROOF = net.minecraft.tags.TagKey.create(net.minecraft.core.registries.Registries.BLOCK,
            net.minecraft.resources.Identifier.fromNamespaceAndPath("titans", "titan_proof"));
    private static final float SWORD_HARDNESS = 3.5F;
    private static final float GUN_HARDNESS = 2.5F;
    private static final int MOST_PER_CUT = 48;
    /** Rounds a block of hardness 1 takes. */
    private static final float ROUNDS_PER_HARDNESS = 6.0F;
    private static final int FORGET_TICKS = 50;

    private record Wear(float taken, long last) {}

    private final TitanEntity titan;
    private final Map<BlockPos, Wear> wear = new HashMap<>();

    Wreckage(TitanEntity titan) {
        this.titan = titan;
    }

    private static boolean griefing(ServerLevel level) {
        return level.getGameRules().get(GameRules.MOB_GRIEFING);
    }

    private static boolean soft(ServerLevel level, BlockPos pos, BlockState state, float most) {
        if (state.isAir() || !state.getFluidState().isEmpty() || state.hasBlockEntity() || state.is(PROOF)) {
            return false;
        }
        float hardness = state.getDestroySpeed(level, pos);
        return hardness >= 0 && hardness <= most;
    }

    /** Anything inside a generated structure (a village, an outpost, a temple) is left alone when so configured. */
    private static boolean sheltered(ServerLevel level, BlockPos pos) {
        if (!TitanEntity.cfg(TitanConfig.PROTECT_STRUCTURES)) {
            return false;
        }
        net.minecraft.world.level.levelgen.structure.StructureStart start = level.structureManager().getStructureWithPieceAt(pos, holder -> true);
        return start != null && !start.getPieces().isEmpty();
    }

    private boolean allowed(ServerLevel level, @Nullable ServerPlayer pilot, BlockPos pos) {
        return !sheltered(level, pos) && (pilot == null || level.mayInteract(pilot, pos));
    }

    /** One cut of the sword: everything soft in front within reach goes, nearest first; logs topple as trees. */
    void cut(ServerLevel level, @Nullable ServerPlayer pilot, Vec3 forward, double reach, double arcCos) {
        if (!TitanEntity.cfg(TitanConfig.SWORD_BREAKS_BLOCKS) || !griefing(level)) {
            return;
        }
        Vec3 from = this.titan.position();
        BlockPos low = BlockPos.containing(from.x - reach, from.y + 0.2, from.z - reach), high = BlockPos.containing(from.x + reach, from.y + 7.0, from.z + reach);
        List<BlockPos> hits = new ArrayList<>();
        for (BlockPos pos : BlockPos.betweenClosed(low, high)) {
            double dx = pos.getX() + 0.5 - from.x, dz = pos.getZ() + 0.5 - from.z, flat = Math.sqrt(dx * dx + dz * dz);
            if (flat > reach || flat > 1.8 && (dx * forward.x + dz * forward.z) / flat < arcCos || flat <= 1.8 && dx * forward.x + dz * forward.z < 0) {
                continue;
            }
            BlockState state = level.getBlockState(pos);
            if (state.is(BlockTags.LOGS) || soft(level, pos, state, SWORD_HARDNESS)) {
                hits.add(pos.immutable());
            }
        }
        hits.sort(java.util.Comparator.comparingDouble(p -> p.distToCenterSqr(from.x, from.y + 2.0, from.z)));
        int broken = 0, felled = 0;
        for (BlockPos pos : hits) {
            if (broken >= MOST_PER_CUT) {
                break;
            }
            BlockState state = level.getBlockState(pos);
            if (state.isAir() || !this.allowed(level, pilot, pos)) {
                continue;
            }
            if (state.is(BlockTags.LOGS)) {
                if (felled < 2 && TitanEntity.cfg(TitanConfig.FELL_TREES) && TitanFallingTree.fell(level, pos, forward)) {
                    felled++;
                    broken += 6;
                    continue;
                }
                if (!soft(level, pos, state, SWORD_HARDNESS)) {
                    continue;
                }
            }
            level.destroyBlock(pos, state.getDestroySpeed(level, pos) > 0.8F || level.getRandom().nextInt(3) == 0, this.titan);
            broken++;
        }
        if (pilot != null && (broken > 0 || felled > 0)) {
            com.titans.network.TitanAdvancements.grant(pilot, felled > 0 ? "timber" : "wrecking");
        }
    }

    /** A round strikes a block: it cracks a little more, and goes when it has taken all it can. */
    void chip(ServerLevel level, @Nullable ServerPlayer pilot, BlockPos pos, float rounds) {
        if (!TitanEntity.cfg(TitanConfig.GUN_BREAKS_BLOCKS) || !griefing(level)) {
            return;
        }
        BlockState state = level.getBlockState(pos);
        if (!soft(level, pos, state, GUN_HARDNESS) || !this.allowed(level, pilot, pos)) {
            return;
        }
        float need = Math.max(1.0F, state.getDestroySpeed(level, pos) * ROUNDS_PER_HARDNESS);
        long now = level.getGameTime();
        Wear before = this.wear.get(pos);
        float taken = (before == null ? 0 : before.taken) + rounds;
        if (taken >= need) {
            this.wear.remove(pos);
            level.destroyBlockProgress(this.titan.getId(), pos, -1);
            level.destroyBlock(pos, false, this.titan);
            if (pilot != null) {
                com.titans.network.TitanAdvancements.grant(pilot, "wrecking");
            }
            return;
        }
        this.wear.put(pos.immutable(), new Wear(taken, now));
        level.destroyBlockProgress(this.titan.getId(), pos, (int) (taken / need * 10));
    }

    /** A Titan arrives from orbit: a ring crater around its feet, and everything soft within the blast goes. */
    void slam(ServerLevel level, double radius) {
        if (!TitanEntity.cfg(TitanConfig.TITANFALL_BREAKS_BLOCKS) || !griefing(level)) {
            return;
        }
        BlockPos centre = this.titan.blockPosition();
        int r = (int) Math.ceil(radius), broken = 0;
        for (int dx = -r; dx <= r; dx++) {
            for (int dz = -r; dz <= r; dz++) {
                double d = Math.sqrt(dx * dx + dz * dz);
                if (d > radius || broken > 700) {
                    continue;
                }
                // the crater is a ring: the Titan's own footprint stays where it stands, the ground falls away toward the rim
                if (sheltered(level, centre.offset(dx, 0, dz)) || sheltered(level, centre.offset(dx, 3, dz)) || sheltered(level, centre.offset(dx, -1, dz))) {
                    continue;
                }
                int deep = d < 2.8 ? 0 : (int) Math.round(2.0 * (1 - (d - 2.8) / Math.max(0.5, radius - 2.8)));
                for (int dy = -deep; dy <= 9; dy++) {
                    BlockPos pos = centre.offset(dx, dy, dz);
                    BlockState state = level.getBlockState(pos);
                    if (!state.isAir() && (state.is(BlockTags.LOGS) || soft(level, pos, state, SWORD_HARDNESS)) && (dy > 0 || d >= 2.8)) {
                        level.setBlock(pos, net.minecraft.world.level.block.Blocks.AIR.defaultBlockState(),
                                net.minecraft.world.level.block.Block.UPDATE_CLIENTS | net.minecraft.world.level.block.Block.UPDATE_KNOWN_SHAPE);
                        broken++;
                        if (broken % 9 == 0) {
                            level.sendParticles(new net.minecraft.core.particles.BlockParticleOption(net.minecraft.core.particles.ParticleTypes.BLOCK, state),
                                    pos.getX() + 0.5, pos.getY() + 0.5, pos.getZ() + 0.5, 6, 0.4, 0.4, 0.4, 0.15);
                        }
                    }
                }
            }
        }
    }

    /** A foot comes down on plants: they are crushed. */
    void crush(ServerLevel level, Vec3 foot) {
        if (!TitanEntity.cfg(TitanConfig.TITANFALL_BREAKS_BLOCKS) || !griefing(level)) {
            return;
        }
        int broken = 0;
        for (BlockPos pos : BlockPos.betweenClosed(BlockPos.containing(foot.x - 1.1, foot.y + 0.05, foot.z - 1.1), BlockPos.containing(foot.x + 1.1, foot.y + 0.9, foot.z + 1.1))) {
            BlockState state = level.getBlockState(pos);
            if (broken < 10 && !state.isAir() && !sheltered(level, pos) && state.getDestroySpeed(level, pos) == 0 && state.getFluidState().isEmpty() && !state.hasBlockEntity()) {
                level.destroyBlock(pos, false, this.titan);
                broken++;
            }
        }
    }

    /** Cracks left alone for a moment mend. */
    void tick(ServerLevel level) {
        if (this.wear.isEmpty() || level.getGameTime() % 10 != 0) {
            return;
        }
        Iterator<Map.Entry<BlockPos, Wear>> it = this.wear.entrySet().iterator();
        while (it.hasNext()) {
            Map.Entry<BlockPos, Wear> e = it.next();
            if (level.getGameTime() - e.getValue().last > FORGET_TICKS) {
                level.destroyBlockProgress(this.titan.getId(), e.getKey(), -1);
                it.remove();
            }
        }
    }
}
