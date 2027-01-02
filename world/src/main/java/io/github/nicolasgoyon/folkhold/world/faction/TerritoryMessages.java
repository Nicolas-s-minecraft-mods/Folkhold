package io.github.nicolasgoyon.folkhold.world.faction;

import io.github.nicolasgoyon.folkhold.core.client.ui.UiReputation;
import io.github.nicolasgoyon.folkhold.core.sim.faction.FactionSpec;
import io.github.nicolasgoyon.folkhold.core.sim.reputation.ReputationTier;
import io.github.nicolasgoyon.folkhold.core.sim.settlement.Settlement;
import io.github.nicolasgoyon.folkhold.world.block.VillageHeartBlockEntity;
import io.github.nicolasgoyon.folkhold.world.config.WorldConfig;
import io.github.nicolasgoyon.folkhold.world.journal.Journals;
import io.github.nicolasgoyon.folkhold.world.network.ModNetwork;
import io.github.nicolasgoyon.folkhold.world.network.TerritoryStatusPayload;
import io.github.nicolasgoyon.folkhold.world.network.TerritoryTitlePayload;
import io.github.nicolasgoyon.folkhold.world.pillager.PillagerFaction;
import io.github.nicolasgoyon.folkhold.world.pillager.PillagerTerritories;
import io.github.nicolasgoyon.folkhold.world.settlement.SettlementData;
import io.github.nicolasgoyon.folkhold.world.settlement.SettlementLevels;
import io.github.nicolasgoyon.folkhold.world.settlement.Settlements;
import io.github.nicolasgoyon.folkhold.world.settlement.Territories;
import io.github.nicolasgoyon.folkhold.world.village.VillageHearts;
import io.github.nicolasgoyon.folkhold.world.village.schedule.VillageSchedule;
import java.util.Comparator;
import java.util.HashMap;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import javax.annotation.Nullable;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.network.protocol.game.ClientboundSetSubtitleTextPacket;
import net.minecraft.network.protocol.game.ClientboundSetTitleTextPacket;
import net.minecraft.network.protocol.game.ClientboundSetTitlesAnimationPacket;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.Level;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;
import net.neoforged.neoforge.event.server.ServerStoppedEvent;
import net.neoforged.neoforge.event.tick.PlayerTickEvent;

/**
 * Territory and village information for the players:
 * <ul>
 *   <li><b>territory message</b>: when a player enters the territory of a faction, a banner of the HUD (the vanilla
 *       title for a client with no channel) shows "Lands of" and the faction name in its color, and the reputation
 *       tier of the player with its glyph and color. This is an
 *       early warning before the villages. When a player enters unclaimed land, a title shows "Unclaimed
 *       territory". When a player enters a pillager territory (see {@link PillagerTerritories}), the banner shows
 *       "Lands of the Pillagers" and the tier of the player with the pillagers.</li>
 *   <li><b>village message</b>: when a player comes near a village (see {@link VillageHearts#isNear}): at
 *       {@link WorldConfig#VILLAGE_MESSAGE_RADIUS} blocks from the heart, or at
 *       {@link WorldConfig#VILLAGE_MESSAGE_MARGIN} blocks from the structure area of a large village, the action bar
 *       shows the village name, the faction, the level and tier of the village, the reputation tier
 *       in this village, and what the guards do.</li>
 *   <li><b>journal</b>: the territory discovers its village, and the village message is a visit (see
 *       {@link Journals}).</li>
 *   <li><b>territory status</b>: the server sends the territory, the tier and the nearest village of the
 *       territory (also a village that the game did not generate yet) to the client when they change. Out of the
 *       territories, the village is the village near the player. The status also gives the days to the next market
 *       day of the village (see {@link VillageSchedule#nextMarketDays}). The client shows them in the territory HUD (on
 *       by default, see {@link io.github.nicolasgoyon.folkhold.world.config.ClientConfig#showTerritoryHud}).</li>
 * </ul>
 *
 * <p>The territories are in the overworld only. The settlements claim the territory chunks (see
 * {@link Territories}).
 */
public final class TerritoryMessages {
    private static final int CHECK_INTERVAL = 20;
    /** Title timing, in ticks: fade in, stay, fade out. */
    private static final int TITLE_FADE_IN = 10;
    private static final int TITLE_STAY = 50;
    private static final int TITLE_FADE_OUT = 20;
    private static final String VOWELS = "AEIOUYaeiouyÉéÈèÂâÎîÔôÛû";
    private static final Map<UUID, State> STATES = new HashMap<>();
    /** Territory id of an unclaimed chunk. A faction id is never empty, so it cannot be this value. */
    private static final String UNCLAIMED = "";
    /** Territory id outside the overworld. */
    private static final String OUTSIDE = "-";

    /** What the server knows about one player: the last territory, the last village and the last status. */
    private record State(String territoryId, @Nullable BlockPos village, TerritoryStatusPayload status) {
    }

    private TerritoryMessages() {
    }

    public static void onPlayerTick(PlayerTickEvent.Post event) {
        if (!(event.getEntity() instanceof ServerPlayer player) || player.tickCount % CHECK_INTERVAL != 0) {
            return;
        }
        ServerLevel level = player.level();
        MinecraftServer server = level.getServer();
        boolean overworld = level.dimension() == Level.OVERWORLD;
        Optional<FactionSpec> territory = overworld
                ? Territories.factionAt(server, player.blockPosition())
                : Optional.empty();
        boolean pillagers = overworld && territory.isEmpty()
                && PillagerTerritories.campAt(server, player.blockPosition()).isPresent();
        String territoryId = !overworld ? OUTSIDE
                : territory.map(FactionSpec::id).orElse(pillagers ? PillagerFaction.ID : UNCLAIMED);
        Optional<VillageHeartBlockEntity> village = nearVillage(level, player.blockPosition());
        BlockPos villagePos = village.map(VillageHeartBlockEntity::getBlockPos).orElse(null);
        State previous = STATES.get(player.getUUID());
        if (overworld) {
            Journals.update(player, Territories.settlementAt(server, player.blockPosition()),
                    village.map(heart -> heart.getVillageId().toString()));
        }

        // No title for the first check after the login: the player did not cross a border.
        if (previous != null && !previous.territoryId().equals(territoryId) && overworld) {
            if (territory.isPresent()) {
                showTerritoryTitle(player, territory.get());
            } else if (pillagers) {
                showPillagerTitle(player);
            } else {
                showUnclaimedTitle(player);
            }
        }
        if (village.isPresent() && (previous == null || !village.get().getBlockPos().equals(previous.village()))) {
            showVillageMessage(server, player, village.get());
        }

        TerritoryStatusPayload status = status(player, overworld, territory, pillagers, village);
        if (previous == null || !status.equals(previous.status())) {
            ModNetwork.send(player, status);
        }
        STATES.put(player.getUUID(), new State(territoryId, villagePos, status));
    }

    /**
     * The territory status of a player at its position: the status that the server sends to the client of the player.
     *
     * @param player the player
     * @return the status
     */
    public static TerritoryStatusPayload status(ServerPlayer player) {
        ServerLevel level = player.level();
        if (level.dimension() != Level.OVERWORLD) {
            return TerritoryStatusPayload.NONE;
        }
        MinecraftServer server = level.getServer();
        Optional<FactionSpec> territory = Territories.factionAt(server, player.blockPosition());
        boolean pillagers = territory.isEmpty()
                && PillagerTerritories.campAt(server, player.blockPosition()).isPresent();
        return status(player, true, territory, pillagers, nearVillage(level, player.blockPosition()));
    }

    private static TerritoryStatusPayload status(ServerPlayer player, boolean overworld,
            Optional<FactionSpec> territory, boolean pillagers, Optional<VillageHeartBlockEntity> village) {
        if (!overworld) {
            return TerritoryStatusPayload.NONE;
        }
        return pillagers ? pillagerStatus(player, village)
                : status(player.level().getServer(), player, territory, village);
    }

    /** The heart of the village near a position, for the village message. */
    private static Optional<VillageHeartBlockEntity> nearVillage(ServerLevel level, BlockPos pos) {
        return VillageHearts
                .findNearForMessage(level, pos, WorldConfig.VILLAGE_MESSAGE_RADIUS.get(),
                        WorldConfig.VILLAGE_MESSAGE_MARGIN.get())
                .map(level::getBlockEntity)
                .filter(VillageHeartBlockEntity.class::isInstance)
                .map(VillageHeartBlockEntity.class::cast);
    }

    /** The days to the next market day of the village of a heart, or -1 if the village has no market schedule. */
    private static int marketDays(MinecraftServer server, Optional<VillageHeartBlockEntity> village) {
        return VillageSchedule.nextMarketDays(server.overworld(),
                village.flatMap(heart -> Settlements.of(server, heart)));
    }

    private static void showUnclaimedTitle(ServerPlayer player) {
        showTitle(player, unclaimedName(), null, -1);
    }

    /**
     * Shows the territory title: a banner of the HUD for a client with the channel, else the vanilla title.
     *
     * @param title    the name of the territory
     * @param subtitle the tier of the player, or null
     * @param color    the color of the faction, or -1
     */
    private static void showTitle(ServerPlayer player, Component title, @Nullable Component subtitle, int color) {
        if (ModNetwork.send(player, new TerritoryTitlePayload(title, Optional.ofNullable(subtitle), color))) {
            return;
        }
        player.connection.send(new ClientboundSetTitlesAnimationPacket(TITLE_FADE_IN, TITLE_STAY, TITLE_FADE_OUT));
        player.connection.send(new ClientboundSetSubtitleTextPacket(subtitle == null ? Component.empty() : subtitle));
        player.connection.send(new ClientboundSetTitleTextPacket(title));
    }

    private static Component unclaimedName() {
        return Component.translatable("message.folkhold_world.unclaimed_territory").withStyle(ChatFormatting.GRAY);
    }

    private static void showTerritoryTitle(ServerPlayer player, FactionSpec faction) {
        Component tier = tierLabel(Reputations.tier(player.level().getServer(), player, faction.id()));
        // A second key for a name that starts with a vowel: some languages change the word before it ("d'").
        boolean vowel = !faction.name().isEmpty() && VOWELS.indexOf(faction.name().charAt(0)) >= 0;
        Component title = Component.translatable("message.folkhold_world.territory_title" + (vowel ? ".vowel" : ""),
                faction.name()).withColor(FactionVisuals.textColor(faction.color()));
        showTitle(player, title, Component.translatable("message.folkhold_world.territory_entry", tier),
                faction.color());
    }

    /** Shows the title of a pillager territory: "Lands of the Pillagers" and the tier of the player. */
    private static void showPillagerTitle(ServerPlayer player) {
        Component tier = tierLabel(PillagerFaction.tier(player.level().getServer(), player.getUUID()));
        Component title = Component.translatable("message.folkhold_world.pillager_territory_title")
                .withColor(FactionVisuals.textColor(PillagerFaction.COLOR));
        showTitle(player, title, Component.translatable("message.folkhold_world.territory_entry", tier),
                PillagerFaction.COLOR);
    }

    /** The status in a pillager territory: the faction, the tier of the player, and no village of the faction. */
    private static TerritoryStatusPayload pillagerStatus(ServerPlayer player,
            Optional<VillageHeartBlockEntity> village) {
        return new TerritoryStatusPayload(Optional.of(PillagerFaction.name()), PillagerFaction.COLOR,
                Optional.of(PillagerFaction.tier(player.level().getServer(), player.getUUID()).serializedName()),
                village.map(VillageHeartBlockEntity::getVillageName).map(Component::literal),
                village.map(VillageHeartBlockEntity::getBlockPos), marketDays(player.level().getServer(), village));
    }

    private static void showVillageMessage(MinecraftServer server, ServerPlayer player, VillageHeartBlockEntity heart) {
        FactionVisuals.faction(server, heart.getFactionId()).ifPresent(faction -> {
            ReputationTier tier = Reputations.tier(server, player, heart);
            Component mood = Component.translatable("message.folkhold_world.village_mood." + tier.serializedName(),
                    tierLabel(tier)).withColor(UiReputation.color(tier));
            String name = heart.getVillageName();
            Component level = Settlements.of(server, heart)
                    .<Component>map(settlement -> Component.translatable("message.folkhold_world.village_level",
                            SettlementLevels.tierName(settlement.level()), settlement.level())
                            .withStyle(ChatFormatting.GRAY))
                    .orElse(Component.empty());
            Component message = name != null
                    ? Component.translatable("message.folkhold_world.village_entry",
                            Component.literal(name).withStyle(ChatFormatting.BOLD), FactionVisuals.name(faction),
                            level, mood)
                    : Component.translatable("message.folkhold_world.village_entry_no_name",
                            FactionVisuals.name(faction), level, mood);
            player.sendOverlayMessage(message);
        });
    }

    private static TerritoryStatusPayload status(MinecraftServer server, ServerPlayer player,
            Optional<FactionSpec> territory, Optional<VillageHeartBlockEntity> village) {
        Optional<Component> villageName = village
                .map(VillageHeartBlockEntity::getVillageName)
                .map(Component::literal);
        Optional<BlockPos> villagePos = village.map(VillageHeartBlockEntity::getBlockPos);
        if (territory.isEmpty()) {
            return new TerritoryStatusPayload(Optional.of(unclaimedName()), -1, Optional.empty(), villageName,
                    villagePos, marketDays(server, village));
        }
        ReputationTier tier = village
                .filter(heart -> territory.get().id().equals(heart.getFactionId()))
                .map(heart -> Reputations.tier(server, player, heart))
                .orElseGet(() -> Reputations.tier(server, player, territory.get().id()));
        Optional<Settlement> nearest = nearestOfFaction(server, territory.get().id(), player.blockPosition());
        return new TerritoryStatusPayload(Optional.of(FactionVisuals.name(territory.get())), territory.get().color(),
                Optional.of(tier.serializedName()),
                nearest.<Component>map(settlement -> Component.literal(settlement.name())).or(() -> villageName),
                nearest.map(settlement -> Settlements.position(server, settlement)).or(() -> villagePos),
                nearest.isPresent() ? VillageSchedule.nextMarketDays(server.overworld(), nearest)
                        : marketDays(server, village));
    }

    /**
     * The nearest active settlement of a faction, also a settlement that the game did not generate yet.
     *
     * @param server    the server
     * @param factionId the faction
     * @param pos       the position of the player
     * @return the settlement, or empty if the faction has no active settlement
     */
    public static Optional<Settlement> nearestOfFaction(MinecraftServer server, String factionId, BlockPos pos) {
        return SettlementData.get(server).registry().all().stream()
                .filter(Settlement::isActive)
                .filter(settlement -> factionId.equals(settlement.factionId()))
                .min(Comparator.comparingLong(settlement -> settlement.distanceSquared(pos.getX(), pos.getZ())));
    }

    /** The tier with its glyph, in its color: "✓ Friend". */
    private static Component tierLabel(ReputationTier tier) {
        return FactionVisuals.tierTitle(tier).withColor(UiReputation.color(tier));
    }

    public static void onLoggedOut(PlayerEvent.PlayerLoggedOutEvent event) {
        STATES.remove(event.getEntity().getUUID());
    }

    public static void onServerStopped(ServerStoppedEvent event) {
        STATES.clear();
    }
}
