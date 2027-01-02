package io.github.nicolasgoyon.folkhold.world.registry;

import io.github.nicolasgoyon.folkhold.world.FolkholdWorld;
import net.minecraft.world.item.CreativeModeTabs;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.SpawnEggItem;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.event.BuildCreativeModeTabContentsEvent;
import net.neoforged.neoforge.registries.DeferredItem;
import net.neoforged.neoforge.registries.DeferredRegister;

/** Items of the world mod. */
public final class ModItems {
    private static final DeferredRegister.Items ITEMS = DeferredRegister.createItems(FolkholdWorld.MOD_ID);

    public static final DeferredItem<SpawnEggItem> GUARD_SPAWN_EGG = ITEMS.registerItem("guard_spawn_egg",
            SpawnEggItem::new, properties -> properties.spawnEgg(ModEntities.GUARD.get()));

    public static final DeferredItem<SpawnEggItem> ARCHER_SPAWN_EGG = ITEMS.registerItem("archer_spawn_egg",
            SpawnEggItem::new, properties -> properties.spawnEgg(ModEntities.ARCHER.get()));

    public static final DeferredItem<SpawnEggItem> CAPTAIN_SPAWN_EGG = ITEMS.registerItem("captain_spawn_egg",
            SpawnEggItem::new, properties -> properties.spawnEgg(ModEntities.CAPTAIN.get()));

    public static final DeferredItem<SpawnEggItem> HEALER_SPAWN_EGG = ITEMS.registerItem("healer_spawn_egg",
            SpawnEggItem::new, properties -> properties.spawnEgg(ModEntities.HEALER.get()));

    public static final DeferredItem<SpawnEggItem> FACTION_GOLEM_SPAWN_EGG = ITEMS.registerItem(
            "faction_golem_spawn_egg", SpawnEggItem::new,
            properties -> properties.spawnEgg(ModEntities.FACTION_GOLEM.get()));

    public static final DeferredItem<SpawnEggItem> RIDER_SPAWN_EGG = ITEMS.registerItem("rider_spawn_egg",
            SpawnEggItem::new, properties -> properties.spawnEgg(ModEntities.RIDER.get()));

    /** The flour of the millers: 2 flours make 1 bread, and the bakers use it first. */
    public static final DeferredItem<Item> FLOUR = ITEMS.registerSimpleItem("flour");

    private ModItems() {
    }

    public static void register(IEventBus modEventBus) {
        ITEMS.register(modEventBus);
        modEventBus.addListener(ModItems::onBuildCreativeTabs);
    }

    private static void onBuildCreativeTabs(BuildCreativeModeTabContentsEvent event) {
        if (event.getTabKey() == CreativeModeTabs.INGREDIENTS) {
            event.accept(FLOUR.get());
        }
        if (event.getTabKey() == CreativeModeTabs.SPAWN_EGGS) {
            event.accept(GUARD_SPAWN_EGG.get());
            event.accept(ARCHER_SPAWN_EGG.get());
            event.accept(CAPTAIN_SPAWN_EGG.get());
            event.accept(HEALER_SPAWN_EGG.get());
            event.accept(FACTION_GOLEM_SPAWN_EGG.get());
            event.accept(RIDER_SPAWN_EGG.get());
        }
    }
}
