package com.titans.client;

import com.mojang.blaze3d.platform.InputConstants;
import com.titans.TitansMod;
import com.titans.entity.TitanAccess;
import com.titans.entity.TitanEntity;
import com.titans.network.TitanPayloads;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.resources.Identifier;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.player.Player;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.fml.common.Mod;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.client.event.EntityRenderersEvent;
import net.neoforged.neoforge.client.event.InputEvent;
import net.neoforged.neoforge.client.event.RegisterKeyMappingsEvent;
import net.neoforged.neoforge.client.event.RenderPlayerEvent;
import net.neoforged.neoforge.client.event.ViewportEvent;
import net.neoforged.neoforge.client.network.ClientPacketDistributor;
import net.neoforged.neoforge.client.registries.DependentDeferredRegister;
import net.neoforged.neoforge.common.NeoForge;

@Mod(value = TitansMod.MODID, dist = Dist.CLIENT)
public class TitansClient {
    public static final KeyMapping.Category CATEGORY =
            new KeyMapping.Category(Identifier.fromNamespaceAndPath(TitansMod.MODID, "titans"));
    public static final KeyMapping RELOAD =
            new KeyMapping("key.titans.reload", InputConstants.KEY_R, CATEGORY);
    public static final KeyMapping MISSILES =
            new KeyMapping("key.titans.missiles", InputConstants.KEY_G, CATEGORY);
    public static final KeyMapping SMOKE =
            new KeyMapping("key.titans.smoke", InputConstants.KEY_X, CATEGORY);
    public static final KeyMapping CORE =
            new KeyMapping("key.titans.core", InputConstants.KEY_B, CATEGORY);
    private static boolean shieldWasHeld;
    public static final KeyMapping SWORD =
            new KeyMapping("key.titans.sword", InputConstants.KEY_C, CATEGORY);
    public static final KeyMapping BLADE =
            new KeyMapping("key.titans.blade", InputConstants.KEY_2, CATEGORY);
    public static final KeyMapping GUN =
            new KeyMapping("key.titans.gun", InputConstants.KEY_1, CATEGORY);
    public static final KeyMapping ORDERS =
            new KeyMapping("key.titans.orders", InputConstants.KEY_Z, CATEGORY);
    public static final KeyMapping DISEMBARK =
            new KeyMapping("key.titans.disembark", InputConstants.KEY_V, CATEGORY);

    private static final DependentDeferredRegister.EntityRenderers RENDERERS =
            DependentDeferredRegister.createEntityRenderers(TitansMod.MODID);

    static {
        RENDERERS.registerRenderer(TitansMod.TITAN, TitanRenderer::new);
        RENDERERS.registerRenderer(TitansMod.ROCKET, TitanRocketRenderer::new);
        RENDERERS.registerRenderer(TitansMod.TREE, FallingTreeRenderer::new);
    }

    /** Ticks the disembark key has been held. Leaving a titan is deliberate: hold, don't tap. */
    private static final int DISEMBARK_HOLD_TICKS = 10;
    private static int disembarkHeld;
    private static boolean jumpWasDown;
    private static boolean triggerHeld;

    public TitansClient(IEventBus modBus) {
        RENDERERS.register(modBus);
        modBus.addListener(TitansClient::onLayers);
        modBus.addListener(TitanScreenHud::register);
        modBus.addListener(TitansClient::onKeys);

        NeoForge.EVENT_BUS.addListener(TitansClient::onClientTick);
        NeoForge.EVENT_BUS.addListener(TitansClient::onCameraAngles);
        NeoForge.EVENT_BUS.addListener(TitansClient::onFov);
        NeoForge.EVENT_BUS.addListener(TitansClient::onFovModifier);
        NeoForge.EVENT_BUS.addListener(TitanPilotAnimation::renderHands);
        NeoForge.EVENT_BUS.addListener(TitanHud::hideVanillaLayers);
        NeoForge.EVENT_BUS.addListener(TitansClient::onRenderPlayer);
        NeoForge.EVENT_BUS.addListener(TitansClient::onInteractionKey);

        TitanEntity.pilotFeedback = TitanCamera.INSTANCE;
    }

    private static void onLayers(EntityRenderersEvent.RegisterLayerDefinitions event) {
        event.registerLayerDefinition(TitanModel.LAYER, TitanModel::createLayer);
    }

    private static void onKeys(RegisterKeyMappingsEvent event) {
        event.registerCategory(CATEGORY);
        event.register(DISEMBARK);
        event.register(RELOAD);
        event.register(MISSILES);
        event.register(SWORD);
        event.register(BLADE);
        event.register(GUN);
        event.register(ORDERS);
        event.register(SMOKE);
        event.register(CORE);
    }

    /** Pilot input -> titan. Only the pilot's client simulates the titan, so this is where input lives. */
    private static void onClientTick(ClientTickEvent.Post event) {
        Minecraft mc = Minecraft.getInstance();
        if (TitansAutotest.enabled()) {
            TitansAutotest.onTick(mc);
        }
        LocalPlayer player = mc.player;
        // the next order (follow, hold, hunt) for the Titan being driven or the nearest of ours, from inside or out
        while (ORDERS.consumeClick()) {
            if (player != null && mc.gui.screen() == null) {
                ClientPacketDistributor.sendToServer(new TitanPayloads.Special((byte) 9));
            }
        }
        if (player == null || !(player.getVehicle() instanceof TitanEntity titan)) {
            if (triggerHeld) {
                triggerHeld = false;
                ClientPacketDistributor.sendToServer(new TitanPayloads.Trigger(false));
            }
            shieldWasHeld = false;
            hadControl = false;
            TitanCamera.INSTANCE.observe(null);
            disembarkHeld = 0;
            jumpWasDown = false;
            return;
        }

        TitanCamera.INSTANCE.observe(titan);
        if (!titan.canPilot()) {
            disembarkHeld = 0;
            jumpWasDown = mc.options.keyJump.isDown();
            if (titan.access() == TitanAccess.BOOTING
                    || (titan.access() == TitanAccess.BOARDING && titan.accessProgress(0) > 0.72F)) {
                player.setYRot(titan.getYRot());
                player.setXRot(0);
            }
            return;
        }

        if (!hadControl) {
            hadControl = true;
        }
        titan.pilotSprint = mc.options.keySprint.isDown();

        // Titans don't jump. The jump key fires the thrusters instead.
        boolean jumpDown = mc.options.keyJump.isDown();
        if (jumpDown && !jumpWasDown && mc.gui.screen() == null) {
            if (titan.getDashCharges() >= 1.0F) {
                titan.pilotDashQueued = true;
                mc.level.playLocalSound(titan.getX(), titan.getY() + 3.0, titan.getZ(),
                        com.titans.weapon.TitanSounds.THRUSTER.get(), SoundSource.NEUTRAL, 1.5F, 1.0F, false);
                ClientPacketDistributor.sendToServer(TitanPayloads.DashFx.INSTANCE);
            } else {
                // out of charges: dry click
                mc.level.playLocalSound(titan.getX(), titan.getY() + 5.0, titan.getZ(),
                        SoundEvents.DISPENSER_FAIL, SoundSource.NEUTRAL, 0.6F, 0.6F, false);
            }
        }
        jumpWasDown = jumpDown;

        // weapon: hold the attack button to fire, R to reload
        boolean sprinting = titan.pilotSprint && mc.options.keyUp.isDown();
        boolean trigger = titan.canPilot() && mc.gui.screen() == null && mc.options.keyAttack.isDown() && (titan.bladeOut() || !sprinting);
        if (trigger != triggerHeld) {
            triggerHeld = trigger;
            ClientPacketDistributor.sendToServer(new TitanPayloads.Trigger(trigger));
        }
        while (RELOAD.consumeClick()) {
            if (titan.canPilot()) {
                ClientPacketDistributor.sendToServer(TitanPayloads.Reload.INSTANCE);
            }
        }

        while (MISSILES.consumeClick()) {
            ClientPacketDistributor.sendToServer(new TitanPayloads.Special((byte) 0));
        }
        boolean shield = mc.gui.screen() == null && mc.options.keyUse.isDown();
        if (shield != shieldWasHeld) {
            shieldWasHeld = shield;
            ClientPacketDistributor.sendToServer(new TitanPayloads.Special((byte) (shield ? 5 : 6)));
        }
        while (SMOKE.consumeClick()) {
            ClientPacketDistributor.sendToServer(new TitanPayloads.Special((byte) 3));
        }
        while (CORE.consumeClick()) {
            ClientPacketDistributor.sendToServer(new TitanPayloads.Special((byte) 4));
        }
        while (BLADE.consumeClick()) {
            ClientPacketDistributor.sendToServer(new TitanPayloads.Special((byte) 7));
        }
        while (GUN.consumeClick()) {
            ClientPacketDistributor.sendToServer(new TitanPayloads.Special((byte) 8));
        }
        while (SWORD.consumeClick()) {
            ClientPacketDistributor.sendToServer(new TitanPayloads.Special((byte) 1));
        }

        if (DISEMBARK.isDown() && mc.gui.screen() == null) {
            if (++disembarkHeld == DISEMBARK_HOLD_TICKS) {
                // with sneak held it is the ejection handle, whatever the Titan is doing
                ClientPacketDistributor.sendToServer(mc.options.keyShift.isDown() ? new TitanPayloads.Special((byte) 2) : TitanPayloads.Disembark.INSTANCE);
            }
        } else {
            disembarkHeld = 0;
        }
    }

    static float exitHoldProgress() {
        return Math.clamp((float) disembarkHeld / DISEMBARK_HOLD_TICKS, 0, 1);
    }

    private static boolean hadControl;

    private static void onCameraAngles(ViewportEvent.ComputeCameraAngles event) {
        TitanCamera cam = TitanCamera.INSTANCE;
        cam.frame((float) event.getPartialTick());
        TitanEntity titan = TitanCamera.pilotedTitan();
        if (titan == null) {
            event.setPitch(event.getPitch() + cam.groundPitch());
            event.setRoll(event.getRoll() + cam.groundRoll());
            return;
        }
        if (titan.canPilot()) {
            event.setPitch(event.getPitch() + cam.pitchOffset());
            event.setRoll(event.getRoll() + cam.rollOffset());
            return;
        }

        float pt = (float) event.getPartialTick();
        float progress = titan.accessProgress(pt);
        float facing = titan.getYRot(pt);
        if (titan.access() == TitanAccess.BOOTING) {
            event.setYaw(facing);
            float impact = TitanCamera.latchImpact(titan.accessElapsed(pt));
            event.setPitch(4.1F * impact);
            event.setRoll(-1.4F * impact);
            return;
        }
        if (titan.access() == TitanAccess.BOARDING) {
            var anchor = titan.passengerAnchor(pt);
            float towardHatch = facing + (float) Math.toDegrees(Math.atan2(anchor.x(), -anchor.z()));
            float turn = TitanAccess.ease(progress, 0.38F, 0.72F);
            event.setYaw(Mth.rotLerp(turn, towardHatch, facing));
            float lookUp = -25 * (1 - TitanAccess.ease(progress, 0.25F, 0.69F));
            lookUp += 5 * Mth.sin(titan.access().viewSeal(progress) * Mth.PI);
            event.setPitch(lookUp);
            event.setRoll(3.4F * Mth.sin(progress * Mth.PI) * (1 - turn));
        } else {
            float lean = Mth.sin(progress * Mth.PI);
            event.setYaw(Mth.rotLerp(TitanAccess.ease(progress, 0.04F, 0.35F), event.getYaw(), facing));
            event.setPitch(Mth.lerp(TitanAccess.ease(progress, 0.02F, 0.28F), event.getPitch(), 19 * lean));
            event.setRoll(-2.4F * lean);
        }
    }

    /** The pilot's own flying, speed effects or item use must not zoom the cabin. */
    private static void onFovModifier(net.neoforged.neoforge.client.event.ComputeFovModifierEvent event) {
        if (event.getPlayer().getVehicle() instanceof TitanEntity) {
            event.setNewFovModifier(1.0F);
        }
    }

    private static void onFov(ViewportEvent.ComputeFov event) {
        if (TitanCamera.INSTANCE.active()) {
            event.setFOV(event.getFOV() + TitanCamera.INSTANCE.fovOffset());
        }
    }

    private static void onRenderPlayer(RenderPlayerEvent.Pre<?> event) {
        var level = Minecraft.getInstance().level;
        if (level != null && level.getEntity(event.getRenderState().id) instanceof Player player
                && player.getVehicle() instanceof TitanEntity titan
                && titan.access().inside(titan.accessProgress(event.getPartialTick()))) {
            event.setCanceled(true);
        }
    }

    /** No mining or placing blocks from the cockpit. Weapons take these buttons over in the combat phase. */
    private static void onInteractionKey(InputEvent.InteractionKeyMappingTriggered event) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.player != null && mc.player.getVehicle() instanceof TitanEntity) {
            event.setSwingHand(false);
            event.setCanceled(true);
        }
    }
}
