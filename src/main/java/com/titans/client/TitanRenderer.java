package com.titans.client;

import com.mojang.blaze3d.vertex.PoseStack;
import com.titans.TitanConfig;
import com.titans.TitansMod;
import com.titans.entity.TitanEntity;
import java.io.IOException;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.entity.LivingEntityRenderer;
import net.minecraft.client.renderer.rendertype.RenderType;
import net.minecraft.resources.Identifier;
import net.minecraft.util.Mth;

public class TitanRenderer extends LivingEntityRenderer<TitanEntity, TitanRenderState, TitanModel> {
    private static final Identifier TEXTURE = Identifier.fromNamespaceAndPath(TitansMod.MODID, "textures/entity/titan.png");
    private static final float MODEL_SCALE = 4.0F;

    private final TitanMeshLayer mesh;

    public TitanRenderer(EntityRendererProvider.Context context) {
        super(context, new TitanModel(context.bakeLayer(TitanModel.LAYER)), 2.2F);
        TitanMeshLayer loaded;
        try {
            loaded = TitanMeshLayer.load(this, context.getResourceManager());
            this.addLayer(loaded);
        } catch (IOException e) {
            TitansMod.LOGGER.error("Could not load Titan GLB, using the fallback model", e);
            loaded = null;
        }
        this.mesh = loaded;
    }

    @Override
    public TitanRenderState createRenderState() {
        return new TitanRenderState();
    }

    @Override
    public void extractRenderState(TitanEntity titan, TitanRenderState s, float pt) {
        super.extractRenderState(titan, s, pt);
        // legs drive the whole-body yaw; torso twist is applied inside the model
        float legs = Mth.rotLerp(pt, titan.yBodyRotO, titan.yBodyRot);
        float torso = titan.getYRot(pt);
        s.bodyRot = legs;
        s.torsoTwist = -Mth.wrapDegrees(torso - legs);
        s.aimPitch = titan.getXRot(pt);
        s.gait = Mth.lerp(pt, titan.gaitPhaseO, titan.gaitPhase);
        s.gaitAmount = Mth.lerp(pt, titan.gaitAmountO, titan.gaitAmount);
        s.speedNorm = Mth.lerp(pt, titan.speedNormO, titan.speedNorm);
        s.dashLean = Mth.lerp(pt, titan.dashLeanO, titan.dashLean);
        Minecraft mc = Minecraft.getInstance();
        float accessProgress = titan.accessProgress(pt);
        s.occupied = titan.isVehicle();
        s.titan = titan;
        s.partial = pt;
        s.gun = TitanGunFx.of(titan);
        s.gun.update(titan, pt);
        s.gunReady = s.gun.ready;
        s.reloadSeconds = s.gun.reloadClock;
        s.hatchOpen = titan.access().hatch(accessProgress);
        s.pilotView = mc.player != null && mc.player.getVehicle() == titan && mc.options.getCameraType().isFirstPerson()
                && titan.access().inside(accessProgress)
                && titan.access().viewSeal(accessProgress) > 0.91F;

        TitanRig.Input in = s.rig;
        in.gait = s.gait;
        in.gaitAmount = s.gaitAmount;
        in.stride = Mth.lerp(pt, titan.strideO, titan.stride);
        double walk = TitanConfig.SPEC.isLoaded() ? TitanConfig.WALK_SPEED.get() / TitanConfig.SPRINT_SPEED.get() : 0.62;
        float run = (float) Math.clamp((s.speedNorm - walk) / (1.0 - walk), 0.0, 1.0);
        in.run = run * run * (3 - 2 * run);
        in.moveX = Mth.lerp(pt, titan.moveXO, titan.moveX);
        in.moveZ = Mth.lerp(pt, titan.moveZO, titan.moveZ);
        in.hipYaw = Mth.lerp(pt, titan.hipYawO, titan.hipYaw);
        in.torsoTwist = s.torsoTwist;
        in.aimPitch = s.aimPitch;
        in.dash = s.dashLean;
        in.dashX = in.moveX;
        in.dashZ = in.moveZ;
        in.air = Mth.lerp(pt, titan.airborneO, titan.airborne);
        in.crouch = Mth.lerp(pt, titan.crouchO, titan.crouch);
        in.age = s.ageInTicks;
        in.hatchOpen = s.hatchOpen;
        in.occupied = s.occupied;
        // The cabin camera expects the torso where the seat is, so the outside posture is left out for its own pilot.
        TitanGunFx fx = s.gun;
        in.external = s.pilotView ? 0 : fx.external;
        in.hasGun = true;
        in.ready = fx.ready * (1 - s.hatchOpen);
        in.sprint = fx.sprint;
        in.reloadBlend = fx.reloadBlend;
        in.reloadSeconds = s.reloadSeconds;
        in.targetDistance = fx.targetDistance;
        in.kick = fx.kick;
        in.climb = fx.climb;
        in.drift = fx.drift;
        in.lagYaw = fx.lagYaw;
        in.lagPitch = fx.lagPitch;
        in.rock = fx.rock;
        in.bob = fx.bob;
        in.land = fx.land;
        in.flash = fx.flash;
        in.swordSeconds = fx.strokeClock;
        in.blade = fx.blade;
        in.guard = fx.guard;
        in.bladeKind = titan.strokeCount();
        in.sideRest = fx.sideRest;
        in.startRest = fx.startRest;
        in.parry = titan.parrySeconds(pt);
        in.parrySide = titan.parrySide();
        in.vortex = Xo16Rig.ease(fx.vortex);
        s.caught = titan.vortexCaught();
        in.kneel = fx.kneel;
        in.collapse = fx.collapse;
        in.flinchPitch = fx.flinchPitch;
        in.flinchRoll = fx.flinchRoll;
        in.lookYaw = fx.lookYaw;
        in.lookPitch = fx.lookPitch;
        in.act = titan.isVehicle() || titan.armed() ? 0 : titan.act();
        in.actSeconds = titan.actSeconds(pt);
        s.scorch = TitanDamage.scorch(titan);
        s.fires = TitanDamage.fires(titan);
        s.dropping = titan.state() == com.titans.entity.TitanState.DROPPING;
        s.deathTime = 0; // a Titan folds up where it stands: no vanilla topple, no red flash
        s.hasRedOverlay = false;
        float salvo = fx.salvoClock;
        in.podRaised = salvo < 0 ? 0 : Math.min(Xo16Rig.ease(salvo / 0.55F), 1 - Xo16Rig.ease((salvo - 1.85F) / 0.6F));
        in.podOpen = salvo < 0 ? 0 : Math.min(Math.clamp((salvo - 0.42F) / 0.25F, 0.0F, 1.0F), 1 - Math.clamp((salvo - 1.62F) / 0.25F, 0.0F, 1.0F));
        in.trigger = titan.reloadLeft() > 0 ? 0 : Math.clamp(titan.gunSpin() * 2.5F, 0.0F, 1.0F);
    }

    @Override
    protected void scale(TitanRenderState state, PoseStack poseStack) {
        if (this.mesh == null) {
            poseStack.scale(MODEL_SCALE, MODEL_SCALE, MODEL_SCALE);
        }
    }

    @Override
    protected RenderType getRenderType(TitanRenderState state, boolean visible, boolean transparent, boolean glowing) {
        return this.mesh == null || state.isInvisible ? super.getRenderType(state, visible, transparent, glowing) : null;
    }

    @Override
    public Identifier getTextureLocation(TitanRenderState state) {
        return TEXTURE;
    }

    @Override
    protected boolean shouldShowName(TitanEntity entity, double distanceToCameraSq) {
        return false;
    }
}
