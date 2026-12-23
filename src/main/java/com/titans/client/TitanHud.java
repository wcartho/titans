package com.titans.client;

import java.util.Set;
import net.minecraft.resources.Identifier;
import net.neoforged.neoforge.client.event.RenderHudLayerEvent;
import net.neoforged.neoforge.client.gui.VanillaHudLayers;

/** Clears the ordinary player instruments while the first-person cabin is active. */
final class TitanHud {
    private static final Set<Identifier> REPLACED = Set.of(
            VanillaHudLayers.CROSSHAIR, VanillaHudLayers.HOTBAR, VanillaHudLayers.PLAYER_HEALTH,
            VanillaHudLayers.ARMOR_LEVEL, VanillaHudLayers.FOOD_LEVEL, VanillaHudLayers.VEHICLE_HEALTH,
            VanillaHudLayers.CONTEXTUAL_INFO_BAR_BACKGROUND, VanillaHudLayers.CONTEXTUAL_INFO_BAR,
            VanillaHudLayers.EXPERIENCE_LEVEL, VanillaHudLayers.SELECTED_ITEM_NAME, VanillaHudLayers.OVERLAY_MESSAGE);

    private TitanHud() {}

    static void hideVanillaLayers(RenderHudLayerEvent.Pre event) {
        if (TitanCamera.pilotedTitan() != null && REPLACED.contains(event.getName())) {
            event.setCanceled(true);
        }
    }

}
