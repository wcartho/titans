package com.titans.entity;

import com.titans.TitansMod;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.BlockParticleOption;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.tags.BlockTags;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.storage.ValueInput;
import net.minecraft.world.level.storage.ValueOutput;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.entity.IEntityWithComplexSpawn;

/** A tree snapped off at the trunk: it topples as one piece away from the Titan and breaks up where it lands. */
public class TitanFallingTree extends Entity implements IEntityWithComplexSpawn {
    /** One block of the tree, relative to the break. */
    public record Piece(BlockPos at, BlockState state) {}

    private static final int REST = 8;
    /** Enough for a giant jungle tree or two whose branches touch; a building of logs is bigger. */
    static final int MOST_LOGS = 400;

    public final List<Piece> pieces = new ArrayList<>();
    /** Direction it falls in, unit length. */
    public Vec3 way = new Vec3(1, 0, 0);
    /** Lean from upright, radians, and its speed. */
    public float lean = 0.03F, leanO = 0.03F;
    private float speed = 0.012F;
    private int height = 4;
    private int down;

    public TitanFallingTree(EntityType<?> type, Level level) {
        super(type, level);
        this.noPhysics = true;
    }

    /** Leaves that grew there, not ones a player put up. */
    static boolean grown(BlockState state) {
        return state.is(BlockTags.LEAVES) && !state.getValueOrElse(net.minecraft.world.level.block.LeavesBlock.PERSISTENT, false);
    }

    /** Fells the tree this log belongs to. Built things without leaves, and bushes, are left alone. */
    static boolean fell(ServerLevel level, BlockPos hit, Vec3 way) {
        List<BlockPos> leaves = new ArrayList<>();
        Set<BlockPos> logs = TitanLife.connectedTree(level, hit, leaves);
        if (leaves.size() < 6 || logs.size() >= MOST_LOGS) {
            return false;
        }
        TitanFallingTree tree = new TitanFallingTree(TitansMod.TREE.get(), level);
        tree.way = way;
        for (BlockPos p : logs) {
            if (p.getY() >= hit.getY()) {
                tree.pieces.add(new Piece(p.subtract(hit), level.getBlockState(p)));
                tree.height = Math.max(tree.height, p.getY() - hit.getY() + 1);
            }
        }
        for (BlockPos p : leaves) {
            if (p.getY() >= hit.getY()) {
                tree.pieces.add(new Piece(p.subtract(hit), level.getBlockState(p)));
            }
        }
        for (Piece piece : tree.pieces) {
            level.setBlock(hit.offset(piece.at), Blocks.AIR.defaultBlockState(), Block.UPDATE_CLIENTS | Block.UPDATE_KNOWN_SHAPE);
        }
        tree.setPos(hit.getX() + 0.5, hit.getY(), hit.getZ() + 0.5);
        level.addFreshEntity(tree);
        level.playSound(null, hit, SoundEvents.ZOMBIE_BREAK_WOODEN_DOOR, SoundSource.BLOCKS, 1.6F, 0.6F);
        level.sendParticles(new BlockParticleOption(ParticleTypes.BLOCK, tree.pieces.getFirst().state),
                hit.getX() + 0.5, hit.getY() + 0.5, hit.getZ() + 0.5, 50, 0.4, 0.4, 0.4, 0.2);
        return true;
    }

    @Override
    public void tick() {
        super.tick();
        this.leanO = this.lean;
        float flat = (float) Math.PI / 2;
        if (this.lean < flat) {
            // an inverted pendulum: slow to start, then all at once
            this.speed += 0.030F * (float) Math.sin(this.lean) * (8.0F / (this.height + 4));
            this.speed += 0.0012F;
            this.lean = Math.min(flat, this.lean + this.speed);
            if (this.lean >= flat && this.level() instanceof ServerLevel level) {
                this.crash(level);
            }
        } else if (++this.down > REST && this.level() instanceof ServerLevel level) {
            this.breakUp(level);
        }
    }

    /** Where a piece is after the tree has leaned over. */
    public Vec3 place(BlockPos at, float lean) {
        Vec3 p = new Vec3(at.getX(), at.getY() + 0.5, at.getZ());
        double along = p.x * this.way.x + p.z * this.way.z;
        double cos = Math.cos(lean), sin = Math.sin(lean);
        double forward = along * cos + p.y * sin, up = -along * sin + p.y * cos;
        return new Vec3(p.x + this.way.x * (forward - along), up, p.z + this.way.z * (forward - along));
    }

    private void crash(ServerLevel level) {
        Vec3 end = this.position().add(this.way.scale(this.height));
        level.playSound(null, end.x, end.y, end.z, SoundEvents.GENERIC_EXPLODE.value(), SoundSource.BLOCKS, 1.2F, 0.5F);
        level.playSound(null, end.x, end.y, end.z, SoundEvents.ZOMBIE_ATTACK_WOODEN_DOOR, SoundSource.BLOCKS, 2.5F, 0.5F);
        AABB trunk = new AABB(this.position(), end).inflate(1.2, 1.5, 1.2);
        for (LivingEntity e : level.getEntitiesOfClass(LivingEntity.class, trunk, e -> !(e instanceof TitanEntity) && !e.isPassenger())) {
            e.hurtServer(level, level.damageSources().fallingBlock(this), 9);
        }
        for (Piece piece : this.pieces) {
            if (this.random.nextInt(4) == 0) {
                Vec3 p = this.position().add(this.place(piece.at, this.lean));
                level.sendParticles(new BlockParticleOption(ParticleTypes.BLOCK, piece.state), p.x, p.y, p.z, 6, 0.5, 0.3, 0.5, 0.1);
            }
        }
    }

    private void breakUp(ServerLevel level) {
        for (Piece piece : this.pieces) {
            Vec3 p = this.position().add(this.place(piece.at, this.lean));
            if (piece.state.is(BlockTags.LOGS) || this.random.nextInt(3) == 0) {
                Block.dropResources(piece.state, level, BlockPos.containing(p.x, p.y + 0.5, p.z));
            }
            if (this.random.nextInt(3) == 0) {
                level.sendParticles(new BlockParticleOption(ParticleTypes.BLOCK, piece.state), p.x, p.y, p.z, 5, 0.4, 0.3, 0.4, 0.05);
            }
        }
        this.discard();
    }

    @Override
    protected void defineSynchedData(SynchedEntityData.Builder builder) {
    }

    @Override
    public boolean hurtServer(ServerLevel level, DamageSource source, float damage) {
        return false;
    }

    @Override
    protected void readAdditionalSaveData(ValueInput in) {
    }

    @Override
    protected void addAdditionalSaveData(ValueOutput out) {
    }

    @Override
    public boolean shouldBeSaved() {
        return false;
    }

    @Override
    public boolean shouldRenderAtSqrDistance(double distance) {
        return distance < 128 * 128;
    }

    @Override
    public void writeSpawnData(RegistryFriendlyByteBuf buf) {
        buf.writeDouble(this.way.x);
        buf.writeDouble(this.way.z);
        buf.writeVarInt(this.height);
        buf.writeVarInt(this.pieces.size());
        for (Piece p : this.pieces) {
            buf.writeBlockPos(p.at);
            buf.writeVarInt(Block.getId(p.state));
        }
    }

    @Override
    public void readSpawnData(RegistryFriendlyByteBuf buf) {
        this.way = new Vec3(buf.readDouble(), 0, buf.readDouble());
        this.height = buf.readVarInt();
        int n = buf.readVarInt();
        for (int i = 0; i < n; i++) {
            this.pieces.add(new Piece(buf.readBlockPos(), Block.stateById(buf.readVarInt())));
        }
    }
}
