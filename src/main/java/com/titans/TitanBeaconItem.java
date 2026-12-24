package com.titans;

import com.titans.entity.TitanEntity;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;

/** Calls a Titan down from orbit onto the spot the player is looking at. */
public class TitanBeaconItem extends Item {
    private static final double RANGE = 72;
    private static final int ALTITUDE = 170;

    public TitanBeaconItem(Properties properties) {
        super(properties);
    }

    @Override
    public InteractionResult use(Level level, Player player, InteractionHand hand) {
        if (!(level instanceof ServerLevel server)) {
            return InteractionResult.SUCCESS;
        }
        long ready = player.getData(TitansMod.READY_AT);
        if (!player.hasInfiniteMaterials() && ready > server.getGameTime()) {
            if (player instanceof ServerPlayer sp) {
                sp.sendSystemMessage(Component.translatable("item.titans.titan_beacon.rebuilding", (ready - server.getGameTime() + 19) / 20), true);
            }
            return InteractionResult.FAIL;
        }
        Vec3 eye = player.getEyePosition();
        BlockHitResult hit = level.clip(new ClipContext(eye, eye.add(player.getLookAngle().scale(RANGE)), ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, player));
        if (hit.getType() == HitResult.Type.MISS) {
            return this.refuse(player, "item.titans.titan_beacon.no_target");
        }
        // stand on top of whatever was pointed at
        BlockPos pos = hit.getBlockPos();
        double x = hit.getLocation().x, z = hit.getLocation().z;
        while (!level.getBlockState(pos.above()).getCollisionShape(level, pos.above()).isEmpty() && pos.getY() < hit.getBlockPos().getY() + 4) {
            pos = pos.above();
        }
        double y = pos.getY() + Math.max(0, level.getBlockState(pos).getCollisionShape(level, pos).max(net.minecraft.core.Direction.Axis.Y));
        double half = TitanEntity.WIDTH / 2.0;
        AABB shaft = new AABB(x - half, y + 0.05, z - half, x + half, y + ALTITUDE, z + half);
        if (level.getBlockCollisions(null, shaft).iterator().hasNext()) {
            return this.refuse(player, "item.titans.titan_beacon.blocked");
        }
        TitanEntity titan = new TitanEntity(TitansMod.TITAN.get(), level);
        titan.setPos(x, y + ALTITUDE, z);
        titan.setYRot((float) Math.toDegrees(Math.atan2(-(player.getX() - x), player.getZ() - z)));
        titan.yBodyRot = titan.yHeadRot = titan.getYRot();
        titan.beginDrop(player);
        server.addFreshEntity(titan);
        server.playSound(null, player.getX(), player.getY(), player.getZ(), SoundEvents.BEACON_ACTIVATE, SoundSource.PLAYERS, 1.0F, 1.6F);
        if (player instanceof ServerPlayer sp) {
            sp.sendSystemMessage(Component.translatable("item.titans.titan_beacon.inbound"), true);
            com.titans.network.TitanAdvancements.grant(sp, "standby");
        }
        player.getCooldowns().addCooldown(player.getItemInHand(hand), player.hasInfiniteMaterials() ? 40 : 2400);
        return InteractionResult.SUCCESS_SERVER;
    }

    private InteractionResult refuse(Player player, String key) {
        if (player instanceof ServerPlayer sp) {
            sp.sendSystemMessage(Component.translatable(key), true);
        }
        return InteractionResult.FAIL;
    }
}
