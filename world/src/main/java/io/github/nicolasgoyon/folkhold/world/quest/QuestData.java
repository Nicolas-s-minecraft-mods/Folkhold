package io.github.nicolasgoyon.folkhold.world.quest;

import com.google.gson.JsonParseException;
import com.google.gson.JsonParser;
import com.mojang.serialization.JsonOps;
import io.github.nicolasgoyon.folkhold.core.data.TagSavedData;
import io.github.nicolasgoyon.folkhold.core.sim.quest.Quest;
import io.github.nicolasgoyon.folkhold.core.sim.quest.QuestKind;
import io.github.nicolasgoyon.folkhold.core.sim.quest.QuestState;
import io.github.nicolasgoyon.folkhold.core.sim.quest.Quests;
import io.github.nicolasgoyon.folkhold.core.sim.quest.RewardItem;
import io.github.nicolasgoyon.folkhold.core.sim.reputation.ReputationTier;
import io.github.nicolasgoyon.folkhold.world.FolkholdWorld;
import java.util.ArrayList;
import java.util.Iterator;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import javax.annotation.Nullable;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.UUIDUtil;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.ComponentSerialization;
import net.minecraft.server.MinecraftServer;
import net.minecraft.world.level.saveddata.SavedData;
import net.minecraft.world.level.saveddata.SavedDataType;

/**
 * The quests of a world: the offers of the villages, the quests of the players, and the rewards that wait for a
 * player who was not in the game when a quest completed. Saved in the Overworld data ({@code folkhold_quests.dat}).
 */
public final class QuestData extends SavedData {
    private static final String FILE_ID = "folkhold_quests";
    private static final SavedDataType<QuestData> TYPE =
            TagSavedData.type(FolkholdWorld.MOD_ID, FILE_ID, QuestData::new, QuestData::load, QuestData::save);
    /**
     * The version of the saved format. {@code load} reads the tag of an earlier version (a tag with no version is
     * version 0) and the data saves with the current version. A tag of a later version loads with a warning.
     */
    static final int VERSION = 1;

    private final Quests quests = new Quests();
    private final List<Reward> pendingRewards = new ArrayList<>();

    /**
     * The reward of a completed quest.
     *
     * @param playerId     the player
     * @param factionId    the faction that pays the emeralds
     * @param settlementId the village of the quest
     * @param emeralds     the emeralds, before the limit of the treasury
     * @param reputation   the reputation
     * @param name         the text of the quest
     * @param experience   the experience points
     * @param items        the items (see {@link RewardItem})
     */
    public record Reward(UUID playerId, String factionId, String settlementId, long emeralds, int reputation,
            Component name, int experience, List<RewardItem> items) {
        public Reward {
            items = List.copyOf(items);
        }
    }

    private QuestData() {
    }

    public static QuestData get(MinecraftServer server) {
        return TagSavedData.get(server, TYPE);
    }

    /**
     * The quests. Call {@link #setDirty()} after a change.
     *
     * @return the registry
     */
    public Quests quests() {
        return quests;
    }

    /**
     * Keeps a reward for a player who is not in the game. The player gets it at the next login.
     *
     * @param reward the reward
     */
    public void addPendingReward(Reward reward) {
        pendingRewards.add(reward);
        setDirty();
    }

    /**
     * Takes the rewards that wait for a player.
     *
     * @param playerId the player
     * @return the rewards, in the order of the completions. The data does not keep them any more.
     */
    public List<Reward> takePendingRewards(UUID playerId) {
        List<Reward> taken = new ArrayList<>();
        Iterator<Reward> iterator = pendingRewards.iterator();
        while (iterator.hasNext()) {
            Reward reward = iterator.next();
            if (reward.playerId().equals(playerId)) {
                taken.add(reward);
                iterator.remove();
            }
        }
        if (!taken.isEmpty()) {
            setDirty();
        }
        return taken;
    }

    /** The number of rewards that wait for a player. */
    public int pendingRewardCount() {
        return pendingRewards.size();
    }

    /**
     * Replaces the id of a village in all quests.
     *
     * @param oldId the current id of the village
     * @param newId the new id
     */
    public void renameSettlement(String oldId, String newId) {
        quests.renameSettlement(oldId, newId);
        setDirty();
    }

    public CompoundTag save(CompoundTag tag, HolderLookup.Provider registries) {
        tag.putInt("Version", VERSION);
        ListTag list = new ListTag();
        for (Quest quest : quests.all()) {
            CompoundTag entry = new CompoundTag();
            entry.putString("Id", quest.id());
            entry.putString("Kind", quest.kind().serializedName());
            entry.putString("Settlement", quest.settlementId());
            entry.putString("Faction", quest.factionId());
            entry.putString("Target", quest.target());
            entry.putInt("Count", quest.count());
            entry.putLong("RewardEmeralds", quest.rewardEmeralds());
            entry.putInt("RewardReputation", quest.rewardReputation());
            entry.putString("MinTier", quest.minTier().serializedName());
            entry.putLong("OfferEnd", quest.offerEnd());
            entry.putLong("Duration", quest.duration());
            entry.putString("State", quest.state().serializedName());
            if (quest.playerId() != null) {
                entry.store("Player", UUIDUtil.CODEC, quest.playerId());
            }
            entry.putLong("Deadline", quest.deadline());
            if (quest.rewardExperience() > 0) {
                entry.putInt("RewardExperience", quest.rewardExperience());
            }
            if (!quest.rewardItems().isEmpty()) {
                entry.put("RewardItems", saveItems(quest.rewardItems()));
            }
            if (!quest.startItems().isEmpty()) {
                entry.put("StartItems", saveItems(quest.startItems()));
            }
            if (quest.failureReputation() > 0) {
                entry.putInt("FailureReputation", quest.failureReputation());
            }
            if (quest.progress() > 0) {
                entry.putInt("Progress", quest.progress());
            }
            if (!quest.giverJob().isEmpty()) {
                entry.putString("GiverJob", quest.giverJob());
            }
            if (!quest.text().isEmpty()) {
                entry.putString("Text", quest.text());
            }
            if (quest.difficulty() > 0) {
                entry.putInt("Difficulty", quest.difficulty());
            }
            if (!quest.definitionId().isEmpty()) {
                entry.putString("Definition", quest.definitionId());
            }
            list.add(entry);
        }
        tag.put("Quests", list);
        ListTag rewards = new ListTag();
        for (Reward reward : pendingRewards) {
            CompoundTag entry = new CompoundTag();
            entry.store("Player", UUIDUtil.CODEC, reward.playerId());
            entry.putString("Faction", reward.factionId());
            entry.putString("Settlement", reward.settlementId());
            entry.putLong("Emeralds", reward.emeralds());
            entry.putInt("Reputation", reward.reputation());
            entry.putString("Name", toJson(reward.name(), registries));
            if (reward.experience() > 0) {
                entry.putInt("Experience", reward.experience());
            }
            if (!reward.items().isEmpty()) {
                entry.put("Items", saveItems(reward.items()));
            }
            rewards.add(entry);
        }
        tag.put("PendingRewards", rewards);
        return tag;
    }

    /**
     * Reads the data from a tag. {@link #save(CompoundTag, HolderLookup.Provider)} writes this tag.
     *
     * @param tag        the tag
     * @param registries the registries
     * @return the data
     */
    public static QuestData load(CompoundTag tag, HolderLookup.Provider registries) {
        QuestData data = new QuestData();
        int version = tag.getIntOr("Version", 0);
        if (version > VERSION) {
            FolkholdWorld.LOGGER.warn("{} has the format version {}, this version of the mod reads version {}",
                    FILE_ID, version, VERSION);
        }
        ListTag list = tag.getListOrEmpty("Quests");
        for (int i = 0; i < list.size(); i++) {
            CompoundTag entry = list.getCompoundOrEmpty(i);
            String id = entry.getStringOr("Id", "");
            Optional<QuestKind> kind = QuestKind.fromSerializedName(entry.getStringOr("Kind", ""));
            if (kind.isEmpty()) {
                FolkholdWorld.LOGGER.warn("Unknown kind '{}' for the quest {}: the quest is dropped",
                        entry.getStringOr("Kind", ""), id);
                continue;
            }
            QuestState state = QuestState.fromSerializedName(entry.getStringOr("State", "")).orElseGet(() -> {
                FolkholdWorld.LOGGER.warn("Unknown state '{}' for the quest {}: the quest is expired",
                        entry.getStringOr("State", ""), id);
                return QuestState.EXPIRED;
            });
            ReputationTier minTier = ReputationTier.fromSerializedName(entry.getStringOr("MinTier", ""))
                    .orElse(ReputationTier.NEUTRAL);
            Quest quest = new Quest(id, kind.get(), entry.getStringOr("Settlement", ""), entry.getStringOr("Faction", ""),
                    entry.getStringOr("Target", ""), entry.getIntOr("Count", 0), entry.getLongOr("RewardEmeralds", 0L),
                    entry.getIntOr("RewardReputation", 0), minTier, entry.getLongOr("OfferEnd", 0L), entry.getLongOr("Duration", 0L),
                    entry.getStringOr("Definition", ""));
            quest.restore(state, entry.read("Player", UUIDUtil.CODEC).isPresent() ? entry.read("Player", UUIDUtil.CODEC).orElseThrow() : null,
                    entry.getLongOr("Deadline", 0L));
            quest.setReward(Math.max(0, quest.rewardEmeralds()), Math.max(0, entry.getIntOr("RewardExperience", 0)),
                    loadItems(entry.getListOrEmpty("RewardItems")));
            quest.setRisk(loadItems(entry.getListOrEmpty("StartItems")),
                    Math.max(0, entry.getIntOr("FailureReputation", 0)));
            quest.setProgress(entry.getIntOr("Progress", 0));
            quest.setGiver(entry.getStringOr("GiverJob", ""), entry.getStringOr("Text", ""));
            quest.setDifficulty(entry.getIntOr("Difficulty", 0));
            if (data.quests.byId(quest.id()).isEmpty()) {
                data.quests.add(quest);
            }
        }
        ListTag rewards = tag.getListOrEmpty("PendingRewards");
        for (int i = 0; i < rewards.size(); i++) {
            CompoundTag entry = rewards.getCompoundOrEmpty(i);
            if (!entry.read("Player", UUIDUtil.CODEC).isPresent()) {
                continue;
            }
            Component name = fromJson(entry.getStringOr("Name", ""), registries);
            data.pendingRewards.add(new Reward(entry.read("Player", UUIDUtil.CODEC).orElseThrow(), entry.getStringOr("Faction", ""),
                    entry.getStringOr("Settlement", ""), entry.getLongOr("Emeralds", 0L), entry.getIntOr("Reputation", 0),
                    name == null ? Component.empty() : name, Math.max(0, entry.getIntOr("Experience", 0)),
                    loadItems(entry.getListOrEmpty("Items"))));
        }
        return data;
    }

    /** Writes the items of a reward: the item id, the count, and the key {@code FromStock} for goods. */
    private static ListTag saveItems(List<RewardItem> items) {
        ListTag list = new ListTag();
        for (RewardItem item : items) {
            CompoundTag entry = new CompoundTag();
            entry.putString("Item", item.item());
            entry.putInt("Count", item.count());
            if (item.fromStock()) {
                entry.putBoolean("FromStock", true);
            }
            list.add(entry);
        }
        return list;
    }

    /** Reads the items of a reward. An entry with no item or no count is skipped. */
    private static List<RewardItem> loadItems(ListTag list) {
        List<RewardItem> items = new ArrayList<>();
        for (int i = 0; i < list.size(); i++) {
            CompoundTag entry = list.getCompoundOrEmpty(i);
            String item = entry.getStringOr("Item", "");
            int count = entry.getIntOr("Count", 0);
            if (!item.isBlank() && count > 0) {
                items.add(new RewardItem(item, count, entry.getBooleanOr("FromStock", false)));
            }
        }
        return items;
    }

    /** The JSON text of a component. */
    private static String toJson(Component component, HolderLookup.Provider registries) {
        return ComponentSerialization.CODEC.encodeStart(registries.createSerializationContext(JsonOps.INSTANCE),
                component).getOrThrow().toString();
    }

    /** The component of a JSON text, or null when the text is not a valid component. */
    @Nullable
    private static Component fromJson(String json, HolderLookup.Provider registries) {
        try {
            return ComponentSerialization.CODEC.parse(registries.createSerializationContext(JsonOps.INSTANCE),
                    JsonParser.parseString(json)).result().orElse(null);
        } catch (JsonParseException e) {
            return null;
        }
    }
}
