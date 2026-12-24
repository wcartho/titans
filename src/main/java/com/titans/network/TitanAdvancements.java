package com.titans.network;

import net.minecraft.advancements.AdvancementHolder;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerPlayer;

/** The advancements of the mod: each is a "never" criterion that the game awards itself when the thing is done. */
public final class TitanAdvancements {
    private TitanAdvancements() {}

    public static void grant(ServerPlayer player, String name) {
        if (player == null || player.level().getServer() == null) {
            return;
        }
        AdvancementHolder holder = player.level().getServer().getAdvancements().get(Identifier.fromNamespaceAndPath("titans", name));
        if (holder != null && !player.getAdvancements().getOrStartProgress(holder).isDone()) {
            player.getAdvancements().award(holder, "done");
        }
    }
}
