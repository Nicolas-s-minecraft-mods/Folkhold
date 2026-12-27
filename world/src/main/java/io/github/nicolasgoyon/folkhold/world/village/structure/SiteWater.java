package io.github.nicolasgoyon.folkhold.world.village.structure;

import io.github.nicolasgoyon.folkhold.core.data.TagSavedData;
import io.github.nicolasgoyon.folkhold.core.sim.village.VillageSite;
import io.github.nicolasgoyon.folkhold.world.FolkholdWorld;
import io.github.nicolasgoyon.folkhold.world.config.WorldConfig;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.saveddata.SavedData;
import net.neoforged.neoforge.event.level.LevelEvent;
import net.neoforged.neoforge.event.server.ServerStoppedEvent;

/**
 * The water rule of the heart of the faction villages, with the world flag (see
 * {@link VillageSite#check(int, int, int, java.util.function.IntBinaryOperator, java.util.function.IntBinaryOperator,
 * int, int)}).
 *
 * <ul>
 *   <li>The site check refuses a site with too much water or lava around the middle of the plaza. The heart does not
 *       move to another position: the village does not start.</li>
 *   <li>Only a world that this version of the mod creates has the rule: the overworld keeps a flag from its creation.
 *       In a world of an earlier version, the villages and the settlements of the discovery stay as they are.</li>
 *   <li>The option {@code heartWaterPercent} gives the largest part of the wet points of the fine grid (radius 8).
 *       The option {@code heartWaterWidePercent} gives the largest part of the wet points of the wide grid (radius
 *       32). The value 100 turns off a limit.</li>
 * </ul>
 */
public final class SiteWater {
    private static final String FILE_ID = "folkhold_village_site_water";

    /** True when the overworld of the server has the flag of the rule. Written on the server thread. */
    private static volatile boolean enabled;

    private SiteWater() {
    }

    /** True if the site check of the current world has the water rule. */
    public static boolean enabled() {
        return enabled;
    }

    /**
     * Sets the flag of the rule of the current world, for the tests and the measures. The caller sets the flag back in
     * the same tick: the generation of the other tests reads it.
     *
     * @param rule true for a world with the rule
     */
    public static void setEnabled(boolean rule) {
        enabled = rule;
    }

    /**
     * The largest part of the wet points of the fine grid of the site check in the current world, in percent: the
     * option {@code heartWaterPercent}, or {@link VillageSite#NO_WET_LIMIT} in a world with no rule.
     */
    public static int maxWetPercent() {
        if (!enabled) {
            return VillageSite.NO_WET_LIMIT;
        }
        return WorldConfig.SPEC.isLoaded() ? WorldConfig.HEART_WATER_PERCENT.get() : VillageSite.MAX_WET_PERCENT;
    }

    /**
     * The largest part of the wet points of the wide grid of the site check in the current world, in percent: the
     * option {@code heartWaterWidePercent}, or {@link VillageSite#NO_WET_LIMIT} in a world with no rule.
     */
    public static int maxWideWetPercent() {
        if (!enabled) {
            return VillageSite.NO_WET_LIMIT;
        }
        return WorldConfig.SPEC.isLoaded() ? WorldConfig.HEART_WATER_WIDE_PERCENT.get()
                : VillageSite.MAX_WIDE_WET_PERCENT;
    }

    /** Reads the flag of the rule when the overworld loads. A new world gets the flag. */
    public static void onLevelLoad(LevelEvent.Load event) {
        if (event.getLevel() instanceof ServerLevel level && level.dimension() == Level.OVERWORLD) {
            boolean created = !level.getServer().getWorldData().overworldData().isInitialized();
            enabled = TagSavedData.get(level,
                    TagSavedData.type(FolkholdWorld.MOD_ID, FILE_ID, () -> new Flag(created), Flag::load,
                            Flag::save)).rule;
        }
    }

    /** Clears the flag. */
    public static void onServerStopped(ServerStoppedEvent event) {
        enabled = false;
    }

    /** The flag of the rule in the overworld data ({@code folkhold_village_site_water.dat}). */
    private static final class Flag extends SavedData {
        private final boolean rule;

        Flag(boolean rule) {
            this.rule = rule;
            setDirty();
        }

        static Flag load(CompoundTag tag, HolderLookup.Provider registries) {
            Flag flag = new Flag(tag.getBooleanOr("Rule", false));
            flag.setDirty(false);
            return flag;
        }

        CompoundTag save(CompoundTag tag, HolderLookup.Provider registries) {
            tag.putBoolean("Rule", rule);
            return tag;
        }
    }
}
