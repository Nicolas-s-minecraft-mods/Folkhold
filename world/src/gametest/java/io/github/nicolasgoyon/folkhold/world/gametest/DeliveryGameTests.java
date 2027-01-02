package io.github.nicolasgoyon.folkhold.world.gametest;

import io.github.nicolasgoyon.folkhold.blocks.registry.ModBlocks;
import io.github.nicolasgoyon.folkhold.core.gametest.GameTest;
import io.github.nicolasgoyon.folkhold.core.gametest.GameTestHolder;
import io.github.nicolasgoyon.folkhold.core.sim.faction.FactionSpec;
import io.github.nicolasgoyon.folkhold.core.sim.quest.Quest;
import io.github.nicolasgoyon.folkhold.core.sim.quest.QuestKind;
import io.github.nicolasgoyon.folkhold.core.sim.quest.QuestState;
import io.github.nicolasgoyon.folkhold.core.sim.quest.Quests;
import io.github.nicolasgoyon.folkhold.core.sim.reputation.ReputationTier;
import io.github.nicolasgoyon.folkhold.core.sim.settlement.Settlement;
import io.github.nicolasgoyon.folkhold.world.FolkholdWorld;
import io.github.nicolasgoyon.folkhold.world.block.VillageHeartBlockEntity;
import io.github.nicolasgoyon.folkhold.world.config.WorldConfig;
import io.github.nicolasgoyon.folkhold.world.faction.FactionData;
import io.github.nicolasgoyon.folkhold.world.faction.ReputationData;
import io.github.nicolasgoyon.folkhold.world.faction.Reputations;
import io.github.nicolasgoyon.folkhold.world.network.QuestActionPayload;
import io.github.nicolasgoyon.folkhold.world.network.QuestBoardPayload;
import io.github.nicolasgoyon.folkhold.world.network.QuestLogPayload;
import io.github.nicolasgoyon.folkhold.world.quest.Deliveries;
import io.github.nicolasgoyon.folkhold.world.quest.QuestBoards;
import io.github.nicolasgoyon.folkhold.world.quest.QuestData;
import io.github.nicolasgoyon.folkhold.world.settlement.SettlementData;
import io.github.nicolasgoyon.folkhold.world.settlement.Settlements;
import java.util.UUID;
import net.minecraft.core.BlockPos;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.Registries;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.network.chat.Component;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.enchantment.Enchantments;

/**
 * In-game tests for the delivery quests. Each test puts the treasury back at the end. See {@link TestSupport} for
 * the templates.
 */
@GameTestHolder(FolkholdWorld.MOD_ID)
public final class DeliveryGameTests {
    private static final BlockPos HEART = new BlockPos(8, 1, 8);
    private static final String BREAD = "minecraft:bread";

    private DeliveryGameTests() {
    }

    private static Settlement village(GameTestHelper helper) {
        TestSupport.buildFloor(helper);
        helper.setBlock(HEART, ModBlocks.VILLAGE_HEART.get());
        VillageHeartBlockEntity heart = (VillageHeartBlockEntity) helper.getLevel()
                .getBlockEntity(helper.absolutePos(HEART));
        heart.ensureSettlement();
        Settlement settlement = Settlements.of(helper.getLevel().getServer(), heart).orElseThrow();
        settlement.economy().setPopulation(10);
        return settlement;
    }

    /**
     * A neutral player with some bread, next to the heart of the village, and an accepted delivery of 8 bread for
     * the village.
     */
    private static Quest acceptedDelivery(MinecraftServer server, Settlement village, ServerPlayer player,
            int bread) {
        ReputationData reputation = ReputationData.get(server);
        reputation.get(player.getUUID()).setFaction(village.factionId(), 0);
        reputation.get(player.getUUID()).setVillage(village.id(), 0);
        player.teleportTo(village.x() + 2.5, village.heartY(), village.z() + 0.5);
        player.getInventory().clearContent();
        player.getInventory().add(new ItemStack(Items.BREAD, bread));
        Quest quest = new Quest(UUID.randomUUID().toString(), QuestKind.DELIVERY, village.id(), village.factionId(),
                BREAD, 8, 3, 20, ReputationTier.NEUTRAL, Long.MAX_VALUE / 2, 24_000);
        QuestData.get(server).quests().add(quest);
        QuestBoards.accept(player, quest.id());
        return quest;
    }

    private static void clear(MinecraftServer server, Quest quest) {
        Quests quests = QuestData.get(server).quests();
        quests.finish(quest.id(), QuestState.FAILED);
        quests.removeFinished();
    }

    /** The player gives the bread: the stock gets it, and the player gets the emeralds and the reputation. */
    @GameTest(template = "arena", timeoutTicks = 20, batch = "delivery_complete")
    public static void deliveryCompletesTheQuest(GameTestHelper helper) {
        MinecraftServer server = helper.getLevel().getServer();
        Settlement village = village(helper);
        SettlementData settlements = SettlementData.get(server);
        long treasury = settlements.treasury(village.factionId());
        ServerPlayer player = TestSupport.mockPlayer(helper);
        Quest quest = acceptedDelivery(server, village, player, 10);
        int stockBefore = village.economy().stock().count(BREAD);

        QuestBoards.handle(player, new QuestActionPayload(QuestBoardPayload.ACTION_DELIVER, quest.id(),
                village.id()));

        int bread = Deliveries.count(player.getInventory(), Items.BREAD);
        int emeralds = Deliveries.count(player.getInventory(), Items.EMERALD);
        int stockAfter = village.economy().stock().count(BREAD);
        int value = Reputations.effective(server, player, village.factionId(), village.id()).orElse(0);
        long paid = treasury - settlements.treasury(village.factionId());
        server.getPlayerList().remove(player);
        settlements.addTreasury(village.factionId(), treasury - settlements.treasury(village.factionId()));
        clear(server, quest);

        helper.assertTrue(quest.state() == QuestState.COMPLETED, "The quest must be complete: " + quest.state());
        helper.assertTrue(bread == 2 && stockAfter - stockBefore == 8,
                "The 8 bread must go from the player to the stock: " + bread + ", " + (stockAfter - stockBefore));
        helper.assertTrue(emeralds == 3 && paid == 3, "The reward must come from the treasury: " + emeralds);
        helper.assertTrue(value > 0, "The reputation must go up: " + value);
        helper.succeed();
    }

    /** A quest action of a player who is far from the village does nothing. */
    @GameTest(template = "arena", timeoutTicks = 20, batch = "delivery_far")
    public static void actionFromOutsideTheVillageIsRefused(GameTestHelper helper) {
        MinecraftServer server = helper.getLevel().getServer();
        Settlement village = village(helper);
        ServerPlayer player = TestSupport.mockPlayer(helper);
        Quest quest = acceptedDelivery(server, village, player, 10);
        int stockBefore = village.economy().stock().count(BREAD);
        double far = WorldConfig.VILLAGE_RADIUS.get() * 2.0;
        player.teleportTo(village.x() + far, player.getY(), village.z());

        QuestBoards.handle(player, new QuestActionPayload(QuestBoardPayload.ACTION_DELIVER, quest.id(),
                village.id()));

        int bread = Deliveries.count(player.getInventory(), Items.BREAD);
        int stockAfter = village.economy().stock().count(BREAD);
        QuestState state = quest.state();
        server.getPlayerList().remove(player);
        clear(server, quest);
        helper.assertTrue(state == QuestState.ACCEPTED, "The quest must stay active: " + state);
        helper.assertTrue(bread == 10 && stockAfter == stockBefore, "The player must keep the bread: " + bread);
        helper.succeed();
    }

    /**
     * A quest completes while its player is not in the game: the treasury pays nothing now. At the next login, the
     * player gets the emeralds and the reputation, and the treasury pays.
     */
    @GameTest(template = "arena", timeoutTicks = 20, batch = "delivery_offline")
    public static void rewardWaitsForThePlayerWhoIsNotInTheGame(GameTestHelper helper) {
        MinecraftServer server = helper.getLevel().getServer();
        Settlement village = village(helper);
        SettlementData settlements = SettlementData.get(server);
        long treasury = settlements.treasury(village.factionId());
        UUID playerId = UUID.randomUUID();
        Quest quest = new Quest(UUID.randomUUID().toString(), QuestKind.DELIVERY, village.id(), village.factionId(),
                BREAD, 8, 3, 20, ReputationTier.NEUTRAL, Long.MAX_VALUE / 2, 24_000);
        QuestData data = QuestData.get(server);
        data.quests().add(quest);
        data.quests().accept(quest.id(), playerId, ReputationTier.NEUTRAL, 0, 10);
        // The start value depends on the attitude of the faction of the test position.
        FactionSpec faction = FactionData.get(server).byId(village.factionId()).orElseThrow();
        int valueBefore = ReputationData.get(server).get(playerId).effective(faction, village.id(),
                Reputations.settings());

        boolean completed = QuestBoards.complete(server, quest).isEmpty() && quest.state() == QuestState.COMPLETED;
        long paidWhileAway = treasury - settlements.treasury(village.factionId());
        int pending = data.pendingRewardCount();
        // The player joins the game: the player list fires the login event.
        ServerPlayer player = TestSupport.mockPlayer(helper, playerId);

        int emeralds = Deliveries.count(player.getInventory(), Items.EMERALD);
        long paidAtLogin = treasury - settlements.treasury(village.factionId());
        int value = Reputations.effective(server, player, village.factionId(), village.id()).orElse(0);
        int pendingAfter = data.pendingRewardCount();
        server.getPlayerList().remove(player);
        settlements.addTreasury(village.factionId(), treasury - settlements.treasury(village.factionId()));
        clear(server, quest);
        helper.assertTrue(completed, "The quest must complete with no message: " + quest.state());
        helper.assertTrue(paidWhileAway == 0 && pending == 1, "The treasury must wait for the player: paid "
                + paidWhileAway + ", pending " + pending);
        helper.assertTrue(emeralds == 3 && paidAtLogin == 3, "The reward must come at the login: " + emeralds
                + " emeralds, " + paidAtLogin + " paid");
        helper.assertTrue(value > valueBefore, "The reputation must go up: " + valueBefore + " -> " + value);
        helper.assertTrue(pendingAfter == 0, "The data must not keep the paid reward");
        helper.succeed();
    }

    /** With too few items, the quest stays active and the player keeps the items. */
    @GameTest(template = "arena", timeoutTicks = 20, batch = "delivery_missing")
    public static void deliveryNeedsAllTheItems(GameTestHelper helper) {
        MinecraftServer server = helper.getLevel().getServer();
        Settlement village = village(helper);
        ServerPlayer player = TestSupport.mockPlayer(helper);
        Quest quest = acceptedDelivery(server, village, player, 5);

        boolean complete = Deliveries.deliver(player, quest.id(), village).done();

        int bread = Deliveries.count(player.getInventory(), Items.BREAD);
        server.getPlayerList().remove(player);
        QuestState state = quest.state();
        clear(server, quest);
        helper.assertTrue(!complete && state == QuestState.ACCEPTED, "The quest must stay active");
        helper.assertTrue(bread == 5, "The player must keep the bread: " + bread);
        helper.succeed();
    }

    /** A delivery of a helmet takes the plain helmet only: the worn, the enchanted and the named helmets stay. */
    @GameTest(template = "arena", timeoutTicks = 20, batch = "delivery_special_items")
    public static void deliveryKeepsTheSpecialItems(GameTestHelper helper) {
        MinecraftServer server = helper.getLevel().getServer();
        Settlement village = village(helper);
        ServerPlayer player = TestSupport.mockPlayer(helper);
        Quest bread = acceptedDelivery(server, village, player, 0);
        Quest quest = new Quest(UUID.randomUUID().toString(), QuestKind.DELIVERY, village.id(), village.factionId(),
                "minecraft:leather_helmet", 1, 0, 0, ReputationTier.NEUTRAL, Long.MAX_VALUE / 2, 24_000);
        QuestData.get(server).quests().add(quest);
        QuestBoards.accept(player, quest.id());
        ItemStack enchanted = new ItemStack(Items.LEATHER_HELMET);
        enchanted.enchant(helper.getLevel().registryAccess().lookupOrThrow(Registries.ENCHANTMENT)
                .getOrThrow(Enchantments.UNBREAKING), 1);
        ItemStack named = new ItemStack(Items.LEATHER_HELMET);
        named.set(DataComponents.CUSTOM_NAME, Component.literal("Hat"));
        player.getInventory().add(enchanted);
        player.getInventory().add(named);
        player.setItemSlot(EquipmentSlot.HEAD, new ItemStack(Items.LEATHER_HELMET));

        boolean early = Deliveries.deliver(player, quest.id(), village).done();
        player.getInventory().add(new ItemStack(Items.LEATHER_HELMET));
        boolean done = Deliveries.deliver(player, quest.id(), village).done();

        int kept = player.getInventory().countItem(Items.LEATHER_HELMET);
        int plain = Deliveries.count(player.getInventory(), Items.LEATHER_HELMET);
        server.getPlayerList().remove(player);
        clear(server, bread);
        clear(server, quest);
        helper.assertTrue(!early, "The worn, the enchanted and the named helmets must not count");
        helper.assertTrue(done && kept == 3 && plain == 0, "The delivery must take the plain helmet only: "
                + done + ", " + kept + " kept, " + plain + " plain");
        helper.succeed();
    }

    /**
     * The screen of the village of the quest shows the deliver button. With missing items, the button gives the
     * reason. With all the items, the quest is ready.
     */
    @GameTest(template = "arena", timeoutTicks = 20, batch = "delivery_button")
    public static void screenShowsTheDeliverButton(GameTestHelper helper) {
        MinecraftServer server = helper.getLevel().getServer();
        Settlement village = village(helper);
        ServerPlayer player = TestSupport.mockPlayer(helper);
        Quest quest = acceptedDelivery(server, village, player, 0);

        QuestBoardPayload.Active missing = QuestBoards.board(player, village).active().stream()
                .filter(entry -> entry.questId().equals(quest.id())).findFirst().orElse(null);
        player.getInventory().add(new ItemStack(Items.BREAD, 8));
        QuestBoardPayload.Active ready = QuestBoards.board(player, village).active().stream()
                .filter(entry -> entry.questId().equals(quest.id())).findFirst().orElse(null);

        server.getPlayerList().remove(player);
        clear(server, quest);
        helper.assertTrue(missing != null && missing.action() == QuestBoardPayload.ACTION_DELIVER
                && !missing.ready() && missing.blocked().isPresent(),
                "With no bread, the delivery must show the reason: the missing items");
        helper.assertTrue(ready != null && ready.ready() && ready.blocked().isEmpty() && ready.secondsLeft() > 0,
                "With all the bread, the delivery must be ready");
        helper.succeed();
    }

    /**
     * The quest HUD gets the delivery: the item, the number of items, the time before the deadline and the village
     * as the target.
     */
    @GameTest(template = "arena", timeoutTicks = 20, batch = "delivery_hud")
    public static void questLogGivesTheDelivery(GameTestHelper helper) {
        MinecraftServer server = helper.getLevel().getServer();
        Settlement village = village(helper);
        ServerPlayer player = TestSupport.mockPlayer(helper);
        Quest quest = acceptedDelivery(server, village, player, 3);

        QuestLogPayload log = QuestBoards.log(player);

        server.getPlayerList().remove(player);
        clear(server, quest);
        QuestLogPayload.Entry entry = log.quests().stream().filter(found -> found.questId().equals(quest.id()))
                .findFirst().orElse(null);
        helper.assertTrue(entry != null && entry.itemId().equals(BREAD) && entry.count() == 8,
                "The log must give the item and the number of items of the delivery");
        helper.assertTrue(entry.escort().isEmpty() && entry.secondsLeft() > 0,
                "A delivery has a time and no escort state");
        helper.assertTrue(log.maxActive() == WorldConfig.QUEST_MAX_ACTIVE.get(), "The log must give the maximum");
        helper.assertTrue(entry.target().isPresent() && entry.target().get().getX() == village.x()
                && entry.target().get().getZ() == village.z(), "The target of a delivery must be its village");
        helper.succeed();
    }
}
