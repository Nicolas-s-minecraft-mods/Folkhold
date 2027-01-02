package io.github.nicolasgoyon.folkhold.world.workshop;

import io.github.nicolasgoyon.folkhold.core.data.TagSavedData;
import io.github.nicolasgoyon.folkhold.world.FolkholdWorld;
import java.util.Collection;
import java.util.Collections;
import java.util.Optional;
import java.util.TreeMap;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;
import net.minecraft.resources.Identifier;
import net.minecraft.server.MinecraftServer;
import net.minecraft.world.level.saveddata.SavedData;
import net.minecraft.world.level.saveddata.SavedDataType;

/** The plots of the building workshop, by index. Saved in the workshop world. */
public final class WorkshopData extends SavedData {
    private static final String FILE_ID = "folkhold_world_building_workshop";
    private static final SavedDataType<WorkshopData> TYPE =
            TagSavedData.type(FolkholdWorld.MOD_ID, FILE_ID, WorkshopData::new, WorkshopData::load, WorkshopData::save);

    private final TreeMap<Integer, Plot> plots = new TreeMap<>();
    private boolean ready;

    WorkshopData() {
    }

    /** The data of the server. Makes it when the world has none. */
    public static WorkshopData get(MinecraftServer server) {
        return TagSavedData.get(server, TYPE);
    }

    /** True if the workshop has the rules of its world. */
    boolean isReady() {
        return ready;
    }

    void setReady() {
        ready = true;
        setDirty();
    }

    /** All the plots, in the order of the indexes. */
    public Collection<Plot> plots() {
        return Collections.unmodifiableCollection(plots.values());
    }

    public Optional<Plot> plot(int index) {
        return Optional.ofNullable(plots.get(index));
    }

    /** The plot of a building. */
    public Optional<Plot> find(Identifier id) {
        return plots.values().stream().filter(plot -> plot.definition().id().equals(id)).findFirst();
    }

    /** The first index after all the plots. */
    int nextIndex() {
        return plots.isEmpty() ? 0 : plots.lastKey() + 1;
    }

    void put(Plot plot) {
        plots.put(plot.index(), plot);
        setDirty();
    }

    void remove(int index) {
        plots.remove(index);
        setDirty();
    }

    public CompoundTag save(CompoundTag tag, HolderLookup.Provider registries) {
        ListTag list = new ListTag();
        plots.values().forEach(plot -> list.add(plot.save()));
        tag.put("Plots", list);
        tag.putBoolean("Ready", ready);
        return tag;
    }

    private static WorkshopData load(CompoundTag tag, HolderLookup.Provider registries) {
        WorkshopData data = new WorkshopData();
        for (Tag element : tag.getListOrEmpty("Plots")) {
            try {
                Plot plot = Plot.load((CompoundTag) element);
                data.plots.put(plot.index(), plot);
            } catch (RuntimeException e) {
                FolkholdWorld.LOGGER.error("[Folkhold] building workshop: cannot read a plot: {}", e.getMessage());
            }
        }
        data.ready = tag.getBooleanOr("Ready", false);
        return data;
    }
}
