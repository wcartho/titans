package com.titans.client;

import com.titans.TitansMod;
import com.titans.entity.TitanAccess;
import com.titans.entity.TitanEntity;
import com.titans.entity.TitanState;
import com.titans.weapon.Arsenal;
import com.titans.weapon.Xo16;
import java.util.Locale;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.util.Mth;
import net.neoforged.neoforge.client.event.RegisterHudLayersEvent;

/** The pilot's instruments, in the corners of the screen: hull and heading above, weapons bottom right, other systems bottom left. */
public final class TitanScreenHud {
    private static final Identifier LAYER = Identifier.fromNamespaceAndPath(TitansMod.MODID, "pilot_instruments");
    private static final int AMBER = 0xFFD59F53, SIGNAL = 0xFF7EEBD3, WHITE = 0xFFE6F2F4, DIM = 0xFF8FA6AA, ALARM = 0xFFFF7B5C;
    private static final int TRACK = 0xA0102028, RIM = 0xB02A555D;
    private static final int MARGIN = 8, BAR = 96;

    private TitanScreenHud() {}

    // ---- BT on the radio: a line at a time, with a chirp
    private static String radioKey;
    private static long radioAt;

    /** A line from BT: shown in the top left for a few seconds. */
    public static void radio(String key) {
        Minecraft mc = Minecraft.getInstance();
        mc.execute(() -> {
            radioKey = key;
            radioAt = System.nanoTime();
            mc.getSoundManager().play(net.minecraft.client.resources.sounds.SimpleSoundInstance.forUI(net.minecraft.core.Holder.direct(com.titans.weapon.TitanSounds.RADIO_BEEP.get()), 1.0F, 1.0F));
        });
    }

    static void register(RegisterHudLayersEvent event) {
        event.registerAboveAll(LAYER, TitanScreenHud::render);
    }

    private static void render(GuiGraphicsExtractor g) {
        TitanEntity titan = TitanCamera.pilotedTitan();
        Minecraft mc = Minecraft.getInstance();
        if (titan == null || mc.gui.hud.isHidden()) {
            return;
        }
        float pt = mc.getDeltaTracker().getGameTimeDeltaPartialTick(false);
        Font font = mc.font;
        TitanAccess access = titan.access();
        if (access == TitanAccess.BOARDING || access == TitanAccess.EXITING) {
            return;
        }
        if (access == TitanAccess.BOOTING) {
            float elapsed = titan.accessElapsed(pt);
            if (elapsed >= com.titans.entity.TitanAccess.VIEW_FEED_TICK) {
                String phase = elapsed >= TitanAccess.ALIGN_TICK ? "hud.titans.aligning"
                        : elapsed >= TitanAccess.LINK_POWER_TICK ? "hud.titans.linking" : "hud.titans.power_bus";
                g.text(font, Component.translatable(phase), MARGIN, MARGIN, AMBER, true);
            }
            return;
        }
        int w = g.guiWidth(), h = g.guiHeight();
        float hull = Math.clamp(titan.getHealth() / titan.getMaxHealth(), 0, 1);
        int hullColor = hull < 0.3F ? 0xFFFFB66D : 0xFFC8F4FA;

        // top left: hull and heading
        g.text(font, Component.translatable("hud.titans.hull").append(Component.literal("  " + Math.round(hull * 100) + "%")), MARGIN, MARGIN, hullColor, true);
        bar(g, MARGIN, MARGIN + 11, BAR + 24, 4, hull, hullColor);
        int heading = Math.floorMod(Math.round(Mth.wrapDegrees(titan.getYRot(pt))) + 180, 360);
        g.text(font, Component.literal(String.format(Locale.ROOT, "HDG %03d°", heading)), MARGIN, MARGIN + 20, WHITE, true);
        structure(g, font, MARGIN, MARGIN + 34, hull, titan.state() == TitanState.DOOMED, titan.tickCount);
        radioLine(g, font, MARGIN, MARGIN + 86);

        // top right: dash charges
        int max = titan.maxDashCharges();
        float charge = titan.getDashCharges();
        Component dash = Component.translatable("hud.titans.dash").append(Component.literal("  " + (int) charge + "/" + max));
        int right = w - MARGIN;
        g.text(font, dash, right - font.width(dash), MARGIN, SIGNAL, true);
        int seg = (BAR + 24) / max;
        for (int i = 0; i < max; i++) {
            bar(g, right - (BAR + 24) + i * seg, MARGIN + 11, seg - 3, 4, Math.clamp(charge - i, 0, 1), 0xFF83DED2);
        }

        if (titan.state() == TitanState.DOOMED) {
            boolean blink = (titan.tickCount / 5) % 2 == 0;
            g.centeredText(font, Component.translatable("hud.titans.critical"), w / 2, MARGIN, blink ? 0xFFFF4B33 : 0xFFFFB08A);
            g.centeredText(font, Component.translatable("hud.titans.eject", TitansClient.DISEMBARK.getTranslatedKeyMessage()), w / 2, MARGIN + 12, blink ? 0xFFFFE0B0 : ALARM);
        }

        // bottom right: the weapons
        int y = h - MARGIN - 12;
        y = system(g, right, y, "hud.titans.sword", TitansClient.SWORD, titan.strokeLeft() > 0, 1 - (titan.strokeWait() - pt) / Arsenal.STROKE_COOLDOWN);
        y = system(g, right, y, "hud.titans.missiles", TitansClient.MISSILES, titan.salvoLeft() > 0, 1 - (titan.salvoWait() - pt) / Arsenal.SALVO_COOLDOWN);
        ammo(g, right, y, titan, pt);
        if (titan.bladeOut()) {
            Component mode = Component.translatable("hud.titans.blade_mode", TitansClient.GUN.getTranslatedKeyMessage());
            g.text(font, mode, right - font.width(mode), y - 34, 0xFFFFD27A, true);
        }

        // bottom left: the other systems
        int left = MARGIN;
        y = h - MARGIN - 12;
        y = systemLeft(g, left, y, "hud.titans.core", TitansClient.CORE, titan.coreLeft() > 0,
                titan.coreLeft() > 0 ? titan.coreLeft() / (float) Arsenal.CORE_TICKS : titan.coreCharge());
        y = systemLeft(g, left, y, "hud.titans.smoke", TitansClient.SMOKE, false, 1 - (titan.smokeWait() - pt) / Arsenal.SMOKE_COOLDOWN);
        systemLeft(g, left, y, "hud.titans.vortex", mc.options.keyUse, titan.vortexUp(), titan.vortexEnergy());
        float exitHeld = TitansClient.exitHoldProgress();
        if (exitHeld > 0) {
            bar(g, w / 2 - 40, h - 40, 80, 4, exitHeld, AMBER);
        }
    }

    /** The Titan as a small schematic: green while it is sound, the limbs going amber and red as the armour goes. */
    private static void structure(GuiGraphicsExtractor g, Font font, int x, int y, float hull, boolean doomed, int tick) {
        boolean blink = doomed && (tick / 4) % 2 == 0;
        int core = blink ? 0xFFFF4B33 : colour(hull, 0.30F, 0.60F);
        int arms = blink ? 0xFFFF4B33 : colour(hull, 0.22F, 0.45F);
        int legs = blink ? 0xFFFF4B33 : colour(hull, 0.12F, 0.30F);
        g.fill(x + 9, y, x + 15, y + 5, core);                 // head
        g.fill(x + 6, y + 6, x + 18, y + 20, core);            // torso
        g.fill(x + 1, y + 6, x + 5, y + 19, arms);             // arms
        g.fill(x + 19, y + 6, x + 23, y + 19, arms);
        g.fill(x + 7, y + 21, x + 11, y + 36, legs);           // legs
        g.fill(x + 13, y + 21, x + 17, y + 36, legs);
        g.text(font, Component.translatable("hud.titans.structure"), x + 28, y + 2, DIM, true);
        g.text(font, Component.literal(hull < 0.12F ? "!!" : hull < 0.30F ? "CRITICAL" : hull < 0.60F ? "DAMAGED" : "SOUND"), x + 28, y + 14,
                blink || hull < 0.30F ? 0xFFFF7B5C : hull < 0.60F ? AMBER : SIGNAL, true);
    }

    private static int colour(float hull, float red, float amber) {
        return hull < red ? 0xFFFF4B33 : hull < amber ? 0xFFFFB66D : 0xFF83DED2;
    }

    /** What BT last said, fading after a few seconds. */
    private static void radioLine(GuiGraphicsExtractor g, Font font, int x, int y) {
        if (radioKey == null) {
            return;
        }
        float seconds = (System.nanoTime() - radioAt) / 1.0E9F;
        if (seconds > 6.0F) {
            radioKey = null;
            return;
        }
        int alpha = Math.round(255 * Math.clamp(6.0F - seconds, 0.0F, 1.0F));
        g.text(font, Component.translatable("radio.titans." + radioKey), x, y, (alpha << 24) | 0x7EEBD3, true);
    }

    private static void ammo(GuiGraphicsExtractor g, int right, int y, TitanEntity titan, float pt) {
        Font font = Minecraft.getInstance().font;
        int ammo = titan.ammo(), reload = titan.reloadLeft();
        float reloadProgress = reload > 0 ? 1.0F - (reload - pt) / Xo16.RELOAD_TICKS : 0;
        boolean empty = ammo == 0 && reload == 0;
        int color = empty ? ALARM : reload > 0 ? AMBER : WHITE;
        Component line = reload > 0 ? Component.translatable("hud.titans.reloading")
                : empty ? Component.translatable("hud.titans.empty")
                : Component.translatable("hud.titans.ammo").append(Component.literal("  " + ammo + "/" + Xo16.MAGAZINE));
        g.text(font, line, right - font.width(line), y - 14, color, true);
        int lit = reload > 0 ? Math.round(reloadProgress * Xo16.MAGAZINE) : ammo;
        int step = (BAR + 24) / Xo16.MAGAZINE;
        for (int i = 0; i < Xo16.MAGAZINE; i++) {
            int x = right - (BAR + 24) + i * step;
            g.fill(x, y, x + Math.max(1, step - 1), y + 5, i < lit ? color : 0x60204048);
        }
        if (titan.gunSpin() > 0.01F) {
            bar(g, right - (BAR + 24), y + 7, BAR + 24, 2, titan.gunSpin(), SIGNAL);
        }
    }

    /** A system that recharges: its name and key when ready, a filling bar while it is not. Returns the next line up. */
    private static int system(GuiGraphicsExtractor g, int right, int y, String name, KeyMapping key, boolean busy, float charge) {
        Font font = Minecraft.getInstance().font;
        boolean ready = charge >= 1 && !busy;
        int color = busy ? AMBER : ready ? WHITE : DIM;
        Component text = Component.translatable(name).append(Component.literal("  "))
                .append(ready ? Component.literal("[").append(keyName(key)).append("]") : Component.literal(busy ? "" : Math.round(Math.clamp(charge, 0.0F, 1.0F) * 100) + "%"));
        bar(g, right - (BAR + 24), y, BAR + 24, 3, Math.clamp(charge, 0.0F, 1.0F), busy ? AMBER : ready ? 0xFF83DED2 : 0xFF6E8E92);
        g.text(font, text, right - font.width(text), y - 11, color, true);
        return y - 26;
    }

    private static int systemLeft(GuiGraphicsExtractor g, int left, int y, String name, KeyMapping key, boolean busy, float charge) {
        Font font = Minecraft.getInstance().font;
        boolean ready = charge >= 1 && !busy;
        int color = busy ? AMBER : ready ? WHITE : DIM;
        Component text = Component.translatable(name).append(Component.literal("  "))
                .append(ready ? Component.literal("[").append(keyName(key)).append("]") : Component.literal(busy ? "" : Math.round(Math.clamp(charge, 0.0F, 1.0F) * 100) + "%"));
        bar(g, left, y, BAR + 24, 3, Math.clamp(charge, 0.0F, 1.0F), busy ? AMBER : ready ? 0xFF83DED2 : 0xFF6E8E92);
        g.text(font, text, left, y - 11, color, true);
        return y - 26;
    }

    private static Component keyName(KeyMapping key) {
        Component name = key.getTranslatedKeyMessage();
        if (name.getString().length() <= 4) {
            return name;
        }
        return Component.literal(switch (key.saveString()) {
            case "key.mouse.left" -> "LMB";
            case "key.mouse.right" -> "RMB";
            case "key.mouse.middle" -> "MMB";
            default -> name.getString().substring(0, 4);
        });
    }

    private static void bar(GuiGraphicsExtractor g, int x, int y, int width, int height, float value, int color) {
        g.fill(x - 1, y - 1, x + width + 1, y + height + 1, RIM);
        g.fill(x, y, x + width, y + height, TRACK);
        if (value > 0) {
            g.fill(x, y, x + Math.max(1, Math.round(width * Math.min(1, value))), y + height, color);
        }
    }
}
