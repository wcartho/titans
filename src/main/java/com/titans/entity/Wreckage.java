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
        if (state.isAir() || !state.getFluidState().isEmpty() || state.hasBlockEntity()) {
            return false;
        }
        float hardness = state.getDestroySpeed(level, pos);
        return hardness >= 0 && hardness <= most;
    }

    private boolean allowed(ServerLevel level, @Nullable ServerPlayer pilot, BlockPos pos) {
        return pilot == null || level.mayInteract(pilot, pos);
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
            return;
        }
        this.wear.put(pos.immutable(), new Wear(taken, now));
        level.destroyBlockProgress(this.titan.getId(), pos, (int) (taken / need * 10));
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
