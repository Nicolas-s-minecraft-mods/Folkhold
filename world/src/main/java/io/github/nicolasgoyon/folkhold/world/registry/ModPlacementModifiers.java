package io.github.nicolasgoyon.folkhold.world.registry;

import io.github.nicolasgoyon.folkhold.world.FolkholdWorld;
import io.github.nicolasgoyon.folkhold.world.village.structure.AwayFromVillagesFilter;
import net.minecraft.core.registries.Registries;
import net.minecraft.world.level.levelgen.placement.PlacementModifierType;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.registries.DeferredHolder;
import net.neoforged.neoforge.registries.DeferredRegister;

/**
 * Placement modifier types of the features of the world mod.
 */
public final class ModPlacementModifiers {
    private static final DeferredRegister<PlacementModifierType<?>> MODIFIERS =
            DeferredRegister.create(Registries.PLACEMENT_MODIFIER_TYPE, FolkholdWorld.MOD_ID);

    /** No position in a faction village or beside it ({@link AwayFromVillagesFilter}). */
    public static final DeferredHolder<PlacementModifierType<?>, PlacementModifierType<AwayFromVillagesFilter>>
            AWAY_FROM_VILLAGES = MODIFIERS.<PlacementModifierType<AwayFromVillagesFilter>>register(
                    "away_from_villages", () -> () -> AwayFromVillagesFilter.CODEC);

    private ModPlacementModifiers() {
    }

    public static void register(IEventBus modEventBus) {
        MODIFIERS.register(modEventBus);
    }
}
