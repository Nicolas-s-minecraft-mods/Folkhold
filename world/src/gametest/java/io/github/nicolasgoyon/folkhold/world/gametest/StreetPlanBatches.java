package io.github.nicolasgoyon.folkhold.world.gametest;

import io.github.nicolasgoyon.folkhold.core.gametest.GameTestRegistrar;
import io.github.nicolasgoyon.folkhold.core.sim.village.PlanVersion;
import io.github.nicolasgoyon.folkhold.world.FolkholdWorld;
import io.github.nicolasgoyon.folkhold.world.village.structure.VillagePlanVersion;
import java.util.List;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.fml.event.lifecycle.FMLConstructModEvent;

/**
 * The batches of the tests of the plan of street pieces, with its first wall and its ring districts: they run in a
 * world of the plan version before {@link PlanVersion#FREE_OUTLINE}.
 */
@EventBusSubscriber(modid = FolkholdWorld.MOD_ID)
public final class StreetPlanBatches {
    private static final List<String> BATCHES = List.of(
            "fortified_village_clearing", "fortified_village_plots", "fortified_village_trees",
            "fortified_village_wall", "market_plots", "old_world_ring_holds",
            "old_world_rings", "plan_buildings_reach", "plot_classes_capital", "plot_classes_city",
            "plot_classes_reach", "plot_classes_town", "plot_classes_village", "plot_terrain_cache",
            "plot_terrain_cliff",
            "plot_terrain_ground", "plot_terrain_heart_shift", "ring_plans", "ring_wall", "site_water",
            "street_holes_band", "village_generate_command_heart", "village_generate_command_rings",
            "village_growth_sunreach",
            "village_lava_cover", "village_measure_sunreach", "village_plan_base", "village_plan_maritime",
            "village_plan_sunreach", "village_plan_valeholm", "village_ring_districts", "village_ring_terrain",
            "village_rings", "village_rings_city", "village_street_blocks", "village_streets", "wall_towers_archers",
            "wall_towers_measure");

    private StreetPlanBatches() {
    }

    /** Gives the setup to the batches. */
    @SubscribeEvent
    public static void onConstruct(FMLConstructModEvent event) {
        BATCHES.forEach(batch -> GameTestRegistrar.setUp(batch, () -> {
            int version = VillagePlanVersion.current();
            VillagePlanVersion.set(PlanVersion.FREE_OUTLINE - 1);
            return () -> VillagePlanVersion.set(version);
        }));
    }
}
