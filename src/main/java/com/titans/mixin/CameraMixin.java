package com.titans.mixin;

import com.titans.client.TitanCamera;
import com.titans.entity.TitanAccess;
import net.minecraft.util.Mth;
import net.minecraft.client.Camera;
import net.minecraft.world.phys.Vec3;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * Vanilla has no event for moving the camera position, only its angles. This adds the cockpit's
 * vertical bob after vanilla places the camera. It does nothing unless the local player is
 * piloting a titan in first person.
 */
@Mixin(Camera.class)
public abstract class CameraMixin {
    @Shadow
    private boolean detached;

    @Shadow
    public abstract Vec3 position();

    @Shadow
    protected abstract void setPosition(Vec3 position);

    @Inject(method = "alignWithEntity", at = @At("TAIL"))
    private void titans$cockpitBob(float partialTicks, CallbackInfo ci) {
        TitanCamera cam = TitanCamera.INSTANCE;
        if (!this.detached && cam.active()) {
            var titan = TitanCamera.pilotedTitan();
            float impact = titan != null && titan.access() == TitanAccess.BOOTING
                    ? TitanCamera.latchImpact(titan.accessElapsed(partialTicks)) : 0;
            float yaw = titan != null ? titan.getYRot(partialTicks) * Mth.DEG_TO_RAD : 0;
            this.setPosition(this.position().add(Mth.sin(yaw) * impact * 0.14,
                    cam.yOffset() - impact * 0.17, -Mth.cos(yaw) * impact * 0.14));
        }
    }
}
