package io.github.nicolasgoyon.folkhold.world.faction;

import io.github.nicolasgoyon.folkhold.core.data.TagSavedData;
import io.github.nicolasgoyon.folkhold.core.sim.reputation.PlayerReputation;
import io.github.nicolasgoyon.folkhold.world.FolkholdWorld;
import java.util.HashMap;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.UUIDUtil;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.server.MinecraftServer;
import net.minecraft.world.level.saveddata.SavedData;
import net.minecraft.world.level.saveddata.SavedDataType;

/**
 * Reputation of each player, by player UUID. Saved in the Overworld data ({@code folkhold_reputation.dat}).
 */
public final class ReputationData extends SavedData {
    private static final String FILE_ID = "folkhold_reputation";
    private static final SavedDataType<ReputationData> TYPE =
            TagSavedData.type(FolkholdWorld.MOD_ID, FILE_ID, ReputationData::new, ReputationData::load,
                    ReputationData::save);
    /** Grows at each change of the data. The caches of the units compare it to the version of their value. */
    private static long version;

    private final Map<UUID, PlayerReputation> players = new HashMap<>();

    private ReputationData() {
    }

    public static ReputationData get(MinecraftServer server) {
        return TagSavedData.get(server, TYPE);
    }

    /**
     * The version of the data: a number that grows at each change (see {@link #setDirty()}). A cached value with
     * another version is stale.
     */
    public static long version() {
        return version;
    }

    /** Marks the data for a save and makes the cached values stale (see {@link #version()}). */
    @Override
    public void setDirty() {
        super.setDirty();
        version++;
    }

    /**
     * The reputation of a player. A new player gets an empty reputation (start values).
     *
     * <p>Call {@link #setDirty()} after a change.
     */
    public PlayerReputation get(UUID player) {
        return players.computeIfAbsent(player, id -> new PlayerReputation());
    }

    public CompoundTag save(CompoundTag tag, HolderLookup.Provider registries) {
        ListTag list = new ListTag();
        for (Map.Entry<UUID, PlayerReputation> entry : players.entrySet()) {
            CompoundTag playerTag = new CompoundTag();
            playerTag.store("Player", UUIDUtil.CODEC, entry.getKey());
            CompoundTag factions = new CompoundTag();
            entry.getValue().factionValues().forEach(factions::putInt);
            playerTag.put("Factions", factions);
            CompoundTag villages = new CompoundTag();
            entry.getValue().villageValues().forEach(villages::putInt);
            playerTag.put("Villages", villages);
            list.add(playerTag);
        }
        tag.put("Players", list);
        return tag;
    }

    private static ReputationData load(CompoundTag tag, HolderLookup.Provider registries) {
        ReputationData data = new ReputationData();
        ListTag list = tag.getListOrEmpty("Players");
        for (int i = 0; i < list.size(); i++) {
            CompoundTag playerTag = list.getCompoundOrEmpty(i);
            Optional<UUID> player = playerTag.read("Player", UUIDUtil.CODEC);
            if (player.isEmpty()) {
                continue;
            }
            PlayerReputation reputation = new PlayerReputation();
            CompoundTag factions = playerTag.getCompoundOrEmpty("Factions");
            for (String key : factions.keySet()) {
                reputation.setFaction(key, factions.getIntOr(key, 0));
            }
            CompoundTag villages = playerTag.getCompoundOrEmpty("Villages");
            for (String key : villages.keySet()) {
                reputation.setVillage(key, villages.getIntOr(key, 0));
            }
            data.players.put(player.get(), reputation);
        }
        return data;
    }
}
