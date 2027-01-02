package io.github.nicolasgoyon.folkhold.world.construction;

import io.github.nicolasgoyon.folkhold.core.data.TagSavedData;
import io.github.nicolasgoyon.folkhold.world.FolkholdWorld;
import io.github.nicolasgoyon.folkhold.world.village.VillageReference;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import javax.annotation.Nullable;
import net.minecraft.core.BlockPos;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.block.Mirror;
import net.minecraft.world.level.block.Rotation;
import net.minecraft.world.level.saveddata.SavedData;
import net.minecraft.world.level.saveddata.SavedDataType;

/**
 * The construction sites of the builders in one level (see {@link BuilderSite}), in the order of the work. Saved
 * in the data of the level ({@code folkhold_builder_sites.dat}).
 */
public final class BuilderSiteData extends SavedData {
    private static final String FILE_ID = "folkhold_builder_sites";
    private static final SavedDataType<BuilderSiteData> TYPE =
            TagSavedData.type(FolkholdWorld.MOD_ID, FILE_ID, BuilderSiteData::new, BuilderSiteData::load,
                    BuilderSiteData::save);

    private final List<BuilderSite> sites = new ArrayList<>();
    private int nextId = 1;

    private BuilderSiteData() {
    }

    /** The sites of a level. The method makes the data when the level has no sites. */
    static BuilderSiteData get(ServerLevel level) {
        return TagSavedData.get(level, TYPE);
    }

    /** The sites of a level, or null when the level never had sites. */
    @Nullable
    static BuilderSiteData find(ServerLevel level) {
        return TagSavedData.find(level, TYPE);
    }

    /** The sites, in the order of the work: the sites of one village come one after the other. */
    List<BuilderSite> sites() {
        return Collections.unmodifiableList(sites);
    }

    /** Adds a site after the other sites. */
    BuilderSite add(Identifier template, BlockPos origin, Rotation rotation, Mirror mirror, BlockPos heart,
            @Nullable UUID operator) {
        BuilderSite site = new BuilderSite(nextId++, template, origin, rotation, mirror, heart, operator);
        sites.add(site);
        setDirty();
        return site;
    }

    /**
     * Adds a site that also clears the blocks above its template, before the other sites of the village (see
     * {@link BuilderSites#startReplacement}).
     */
    BuilderSite addReplacement(Identifier template, BlockPos origin, Rotation rotation, BlockPos heart,
            int clearAbove) {
        BuilderSite site = BuilderSite.replacement(nextId++, template, origin, rotation, heart, clearAbove);
        int index = sites.stream().filter(other -> other.heart().equals(heart)).findFirst().map(sites::indexOf)
                .orElse(sites.size());
        sites.add(index, site);
        setDirty();
        return site;
    }

    /** Adds a repair site after the other sites (see {@link BuilderSite#repair}). */
    BuilderSite addRepair(BlockPos heart, VillageReference reference, Set<BlockPos> positions) {
        BuilderSite site = BuilderSite.repair(nextId++, heart, reference, positions);
        sites.add(site);
        setDirty();
        return site;
    }

    /** Adds a repair site directly before another site: the builders do the repair first. */
    BuilderSite addRepairBefore(BuilderSite next, BlockPos heart, VillageReference reference,
            Set<BlockPos> positions) {
        BuilderSite site = BuilderSite.repair(nextId++, heart, reference, positions);
        sites.add(Math.max(0, sites.indexOf(next)), site);
        setDirty();
        return site;
    }

    void remove(BuilderSite site) {
        if (sites.remove(site)) {
            setDirty();
        }
    }

    public CompoundTag save(CompoundTag tag, HolderLookup.Provider registries) {
        ListTag list = new ListTag();
        for (BuilderSite site : sites) {
            list.add(site.save());
        }
        tag.put("Sites", list);
        tag.putInt("NextId", nextId);
        return tag;
    }

    private static BuilderSiteData load(CompoundTag tag, HolderLookup.Provider registries) {
        BuilderSiteData data = new BuilderSiteData();
        ListTag list = tag.getListOrEmpty("Sites");
        for (int i = 0; i < list.size(); i++) {
            BuilderSite.load(list.getCompoundOrEmpty(i)).ifPresent(data.sites::add);
        }
        int maxId = data.sites.stream().mapToInt(BuilderSite::id).max().orElse(0);
        data.nextId = Math.max(tag.getIntOr("NextId", 0), maxId + 1);
        return data;
    }
}
