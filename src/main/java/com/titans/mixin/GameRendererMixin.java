package com.titans.mixin;

import com.titans.client.TitanCockpit;
import net.minecraft.client.renderer.GameRenderer;
import net.minecraft.client.renderer.SubmitNodeStorage;
import net.minecraft.client.renderer.state.OptionsRenderState;
import net.minecraft.client.renderer.state.level.CameraRenderState;
import net.minecraft.client.renderer.state.level.PlayerRenderState;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(GameRenderer.class)
abstract class GameRendererMixin {
    @Shadow @Final private SubmitNodeStorage handAndScreenSubmitNodeStorage;

    @Inject(method = "render3dHud", at = @At("HEAD"))
    private void titans$captureOutside(CameraRenderState camera, PlayerRenderState player,
                                       OptionsRenderState options, boolean needDepth, CallbackInfo callback) {
        TitanCockpit.capture(camera.cameraEntityPartialTicks);
    }

    @Inject(method = "render3dHud", at = @At(value = "INVOKE", target =
            "Lnet/minecraft/client/renderer/ScreenEffectRenderer;submit(FLnet/minecraft/client/renderer/SubmitNodeCollector;Lnet/minecraft/client/renderer/state/level/PlayerRenderState;Lnet/minecraft/client/renderer/state/level/CameraRenderState;Z)V"))
    private void titans$submitCabin(CameraRenderState camera, PlayerRenderState player,
                                    OptionsRenderState options, boolean needDepth, CallbackInfo callback) {
        TitanCockpit.submit(this.handAndScreenSubmitNodeStorage, camera);
    }

    @Inject(method = "close", at = @At("HEAD"))
    private void titans$releaseOutside(CallbackInfo callback) {
        TitanCockpit.release();
    }
}
