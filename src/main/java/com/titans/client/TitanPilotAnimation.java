package com.titans.client;

import com.mojang.math.Axis;
import com.titans.entity.TitanAccess;
import com.titans.entity.TitanEntity;
import net.minecraft.client.Minecraft;
import net.minecraft.client.model.player.PlayerModel;
import net.minecraft.client.renderer.entity.state.AvatarRenderState;
import net.minecraft.util.Mth;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.player.Player;
import net.neoforged.neoforge.client.event.RenderHandEvent;

/** Local reach and exterior climb poses share the same access timing as the rider and hatch. */
public final class TitanPilotAnimation {
    private TitanPilotAnimation() {}

    public static void poseClimbingPlayer(PlayerModel model, AvatarRenderState state) {
        var level = Minecraft.getInstance().level;
        if (level == null || !(level.getEntity(state.id) instanceof Player player)
                || !(player.getVehicle() instanceof TitanEntity titan) || titan.canPilot()) {
            return;
        }
        float progress = titan.accessProgress(state.partialTick);
        if (titan.access().inside(progress)) {
            return;
        }
        float reach = reach(titan.access(), progress);
        float step = Mth.sin(progress * Mth.PI * 4) * 0.25F * reach;
        model.body.xRot = 0.19F * reach;
        model.rightArm.xRot = -0.22F - 1.75F * reach + step;
        model.leftArm.xRot = -0.22F - 1.63F * reach - step;
        model.rightArm.zRot = 0.14F;
        model.leftArm.zRot = -0.14F;
        model.rightLeg.xRot = -0.29F - 0.47F * reach + step;
        model.leftLeg.xRot = -0.17F - 0.32F * reach - step;
        model.leftLeg.yRot = 0;
        model.rightLeg.yRot = 0;
        model.leftLeg.zRot = 0;
        model.rightLeg.zRot = 0;
    }

    static void renderHands(RenderHandEvent event) {
        TitanEntity titan = TitanCamera.pilotedTitan();
        if (titan == null) {
            return;
        }
        event.setCanceled(true);
        var avatar = event.getPlayerState().avatarRenderState;
        float progress = titan.accessProgress(event.getPartialTick());
        if (event.getHand() != InteractionHand.MAIN_HAND || avatar == null || titan.canPilot()
                || (titan.access().inside(progress) && titan.access() != TitanAccess.BOARDING)) {
            return;
        }
        float reach = reach(titan.access(), progress);
        if (reach <= 0.02F) {
            return;
        }
        drawHand(event, avatar, true, reach, progress);
        drawHand(event, avatar, false, reach, progress);
    }

    private static float reach(TitanAccess phase, float progress) {
        return switch (phase) {
            case BOARDING -> TitanAccess.ease(progress, 0.09F, 0.28F) * (1 - TitanAccess.ease(progress, 0.67F, 0.85F));
            case EXITING -> TitanAccess.ease(progress, 0.29F, 0.45F) * (1 - TitanAccess.ease(progress, 0.53F, 0.94F));
            case READY, BOOTING -> 0;
        };
    }

    private static void drawHand(RenderHandEvent event, AvatarRenderState avatar, boolean right, float reach, float progress) {
        var renderer = Minecraft.getInstance().getEntityRenderDispatcher().getRenderer(avatar);
        var stack = event.getPoseStack();
        float side = right ? 1 : -1;
        float stagger = 0.07F * side * Mth.sin(progress * Mth.PI * 4);
        stack.pushPose();
        stack.translate(side * (0.43F - 0.1F * reach), -0.94F + 0.67F * reach + stagger, -0.42F);
        stack.rotateDegrees(Axis.YP, side * (7.0F + 8.0F * reach));
        stack.rotateDegrees(Axis.XP, -45.0F - 34.0F * reach);
        stack.translate(side * 0.3125F, -0.125F, 0);
        var texture = avatar.skin.body().texturePath();
        if (right) {
            renderer.submitRightHand(stack, event.getSubmitNodeCollector(), event.getPackedLight(), texture, avatar.showRightSleeve);
        } else {
            renderer.submitLeftHand(stack, event.getSubmitNodeCollector(), event.getPackedLight(), texture, avatar.showLeftSleeve);
        }
        stack.popPose();
    }
}
