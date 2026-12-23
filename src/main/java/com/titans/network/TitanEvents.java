package com.titans.network;

import com.titans.entity.TitanEntity;
import java.util.Collections;
import java.util.Set;
import java.util.UUID;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.tags.DamageTypeTags;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Player;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.neoforge.event.entity.EntityMountEvent;
import net.neoforged.neoforge.event.entity.living.LivingIncomingDamageEvent;

/** Server-side rules that keep the pilot inside the titan. Registered on the game event bus. */
public final class TitanEvents {
    private static final Set<UUID> ALLOWED = Collections.newSetFromMap(new java.util.concurrent.ConcurrentHashMap<>());

    private TitanEvents() {}

    public static void dismount(ServerPlayer player) {
        ALLOWED.add(player.getUUID());
        try {
            player.stopRiding();
        } finally {
            ALLOWED.remove(player.getUUID());
        }
    }

    /** Vanilla dismounts on sneak. In a titan, sneak does nothing; you leave by holding the disembark key. */
    @SubscribeEvent
    public static void onMount(EntityMountEvent event) {
        if (!event.isDismounting() || !(event.getEntityBeingMounted() instanceof TitanEntity titan)) {
            return;
        }
        Entity rider = event.getEntityMounting();
        if (!(rider instanceof ServerPlayer player)) {
            return;
        }
        if (ALLOWED.remove(player.getUUID())) {
            return;
        }
        boolean forced = !titan.isAlive() || titan.isRemoved() || !player.isAlive() || player.isRemoved() || player.hasDisconnected();
        if (!forced && player.isShiftKeyDown()) {
            event.setCanceled(true);
        }
    }

    /** The pilot is sealed in the cockpit. Titan damage modelling comes in the combat phase. */
    @SubscribeEvent
    public static void onDamage(LivingIncomingDamageEvent event) {
        if (event.getEntity() instanceof Player player && player.getVehicle() instanceof TitanEntity
                && !event.getSource().is(DamageTypeTags.BYPASSES_INVULNERABILITY)) {
            event.setCanceled(true);
        }
    }
}
