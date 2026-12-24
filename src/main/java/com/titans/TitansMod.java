package com.titans;

import com.mojang.logging.LogUtils;
import com.titans.entity.TitanEntity;
import com.titans.network.TitanEvents;
import com.titans.network.TitanPayloads;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.MobCategory;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.fml.ModContainer;
import net.neoforged.fml.common.Mod;
import net.neoforged.fml.config.ModConfig;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.entity.EntityAttributeCreationEvent;
import net.neoforged.neoforge.registries.DeferredHolder;
import net.neoforged.neoforge.registries.DeferredRegister;
import org.slf4j.Logger;

@Mod(TitansMod.MODID)
public class TitansMod {
    public static final String MODID = "titans";
    public static final Logger LOGGER = LogUtils.getLogger();

    public static final DeferredRegister.Entities ENTITIES = DeferredRegister.createEntities(MODID);

    public static final DeferredHolder<EntityType<?>, EntityType<TitanEntity>> TITAN = ENTITIES.registerEntityType(
            "titan", TitanEntity::new, MobCategory.MISC,
            b -> b.sized(TitanEntity.WIDTH, TitanEntity.HEIGHT)
                    .eyeHeight(6.4F)
                    .clientTrackingRange(16)
                    .updateInterval(1)
                    .fireImmune());

    public static final DeferredHolder<EntityType<?>, EntityType<com.titans.entity.TitanRocket>> ROCKET = ENTITIES.registerEntityType(
            "rocket", com.titans.entity.TitanRocket::new, MobCategory.MISC,
            b -> b.sized(0.35F, 0.35F).clientTrackingRange(12).updateInterval(1).fireImmune());

    public static final DeferredHolder<EntityType<?>, EntityType<com.titans.entity.TitanFallingTree>> TREE = ENTITIES.registerEntityType(
            "falling_tree", com.titans.entity.TitanFallingTree::new, MobCategory.MISC,
            b -> b.sized(0.5F, 0.5F).clientTrackingRange(10).updateInterval(20).fireImmune());

    public static final DeferredRegister.Items ITEMS = DeferredRegister.createItems(MODID);
    public static final net.neoforged.neoforge.registries.DeferredItem<TitanBeaconItem> BEACON = ITEMS.registerItem("titan_beacon", TitanBeaconItem::new,
            p -> p.stacksTo(1).rarity(net.minecraft.world.item.Rarity.EPIC));

    /** What the pilot can feed the Titan: a battery refits its systems, plating mends its armour, a drum reloads the XO-16. */
    public static final net.neoforged.neoforge.registries.DeferredItem<net.minecraft.world.item.Item> BATTERY = ITEMS.registerSimpleItem("titan_battery",
            p -> p.stacksTo(4).rarity(net.minecraft.world.item.Rarity.UNCOMMON));
    public static final net.neoforged.neoforge.registries.DeferredItem<net.minecraft.world.item.Item> PLATING = ITEMS.registerSimpleItem("titan_plating",
            p -> p.stacksTo(16));
    public static final net.neoforged.neoforge.registries.DeferredItem<net.minecraft.world.item.Item> DRUM = ITEMS.registerSimpleItem("xo16_drum",
            p -> p.stacksTo(16));

    public static final net.neoforged.neoforge.registries.DeferredRegister<net.neoforged.neoforge.attachment.AttachmentType<?>> ATTACHMENTS =
            net.neoforged.neoforge.registries.DeferredRegister.create(net.neoforged.neoforge.registries.NeoForgeRegistries.ATTACHMENT_TYPES, MODID);
    /** The game time at which a player's next Titan is ready to be called. */
    public static final java.util.function.Supplier<net.neoforged.neoforge.attachment.AttachmentType<Long>> READY_AT = ATTACHMENTS.register("titan_ready_at",
            () -> net.neoforged.neoforge.attachment.AttachmentType.builder(() -> 0L).serialize(com.mojang.serialization.Codec.LONG.fieldOf("t")).copyOnDeath().build());

    public TitansMod(IEventBus modBus, ModContainer container) {
        ENTITIES.register(modBus);
        ITEMS.register(modBus);
        ATTACHMENTS.register(modBus);
        modBus.addListener(TitansMod::onCreativeTab);
        com.titans.weapon.TitanSounds.SOUNDS.register(modBus);
        modBus.addListener(TitansMod::onAttributes);
        modBus.addListener(TitanPayloads::register);
        TitanGameTests.FUNCTIONS.register(modBus);
        modBus.addListener(TitanGameTests::onRegister);
        container.registerConfig(ModConfig.Type.SYNCED, TitanConfig.SPEC);
        NeoForge.EVENT_BUS.register(TitanEvents.class);
        LOGGER.info("Titans loaded");
    }

    private static void onCreativeTab(net.neoforged.neoforge.event.BuildCreativeModeTabContentsEvent event) {
        if (event.getTabKey() == net.minecraft.world.item.CreativeModeTabs.COMBAT || event.getTabKey() == net.minecraft.world.item.CreativeModeTabs.TOOLS_AND_UTILITIES) {
            event.accept(BEACON.get());
            event.accept(BATTERY.get());
            event.accept(PLATING.get());
            event.accept(DRUM.get());
        }
    }

    private static void onAttributes(EntityAttributeCreationEvent event) {
        event.put(TITAN.get(), TitanEntity.createAttributes().build());
    }
}
