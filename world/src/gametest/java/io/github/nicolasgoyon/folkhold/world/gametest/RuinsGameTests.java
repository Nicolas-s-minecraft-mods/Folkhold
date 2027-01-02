package io.github.nicolasgoyon.folkhold.world.gametest;

import io.github.nicolasgoyon.folkhold.blocks.registry.ModBlocks;
import io.github.nicolasgoyon.folkhold.core.gametest.GameTest;
import io.github.nicolasgoyon.folkhold.core.gametest.GameTestHolder;
import io.github.nicolasgoyon.folkhold.core.sim.settlement.Settlement;
import io.github.nicolasgoyon.folkhold.core.sim.settlement.SettlementState;
import io.github.nicolasgoyon.folkhold.world.FolkholdWorld;
import io.github.nicolasgoyon.folkhold.world.block.BankChestBlockEntity;
import io.github.nicolasgoyon.folkhold.world.block.VillageHeartBlockEntity;
import io.github.nicolasgoyon.folkhold.world.entity.CaptainEntity;
import io.github.nicolasgoyon.folkhold.world.registry.ModEntities;
import io.github.nicolasgoyon.folkhold.world.settlement.SettlementData;
import io.github.nicolasgoyon.folkhold.world.settlement.Settlements;
import io.github.nicolasgoyon.folkhold.world.village.BankChests;
import io.github.nicolasgoyon.folkhold.world.village.VillageHearts;
import java.util.UUID;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.inventory.ChestMenu;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Blocks;

/**
 * In-game tests for the destruction of a village. See {@link TestSupport} for the templates and the helpers.
 */
@GameTestHolder(FolkholdWorld.MOD_ID)
public final class RuinsGameTests {
    private static final BlockPos HEART = new BlockPos(8, 1, 8);

    private RuinsGameTests() {
    }

    private static final BlockPos CHEST = new BlockPos(3, 1, 12);
    /**
     * The hearts of earlier tests at this distance or nearer go away before a test, in blocks. The bank chest of a
     * village in ruins belongs to each active village with the chest in its area.
     */
    private static final double EARLIER_HEARTS_RADIUS = 256.0;

    private record Village(Settlement settlement, CaptainEntity captain) {
    }

    private static Village village(GameTestHelper helper) {
        // A chest in ruins must not find the active village of an earlier test near it.
        TestSupport.removeEarlierHearts(helper, helper.absolutePos(HEART), EARLIER_HEARTS_RADIUS);
        TestSupport.buildFloor(helper);
        helper.setBlock(HEART, ModBlocks.VILLAGE_HEART.get());
        VillageHeartBlockEntity heart = (VillageHeartBlockEntity) helper.getLevel()
                .getBlockEntity(helper.absolutePos(HEART));
        heart.ensureSettlement();
        Settlement settlement = Settlements.of(helper.getLevel().getServer(), heart).orElseThrow();
        CaptainEntity captain = TestSupport.spawnUnit(helper, ModEntities.CAPTAIN.get(), new BlockPos(4, 1, 4));
        captain.setVillagePos(helper.absolutePos(HEART));
        return new Village(settlement, captain);
    }

    private static int claims(GameTestHelper helper, Settlement settlement) {
        return SettlementData.get(helper.getLevel().getServer()).claims().chunkCount(settlement.id());
    }

    /** Kill the captain, then destroy the heart: the village becomes ruins and claims nothing. */
    @GameTest(template = "arena", timeoutTicks = 40, batch = "ruins_captain_first")
    public static void captainThenHeartMakesRuins(GameTestHelper helper) {
        Village village = village(helper);

        village.captain().kill(helper.getLevel());
        boolean activeAfterCaptain = village.settlement().isActive();
        helper.setBlock(HEART, Blocks.AIR);

        helper.assertTrue(activeAfterCaptain, "The village must stay active while its heart exists");
        helper.assertTrue(village.settlement().state() == SettlementState.RUINS, "The village must be ruins");
        helper.assertTrue(claims(helper, village.settlement()) == 0, "Ruins must claim no chunk");
        helper.succeed();
    }

    /** Destroy the heart, then kill the captain: the village becomes ruins when the captain dies. */
    @GameTest(template = "arena", timeoutTicks = 40, batch = "ruins_heart_first")
    public static void heartThenCaptainMakesRuins(GameTestHelper helper) {
        Village village = village(helper);

        helper.setBlock(HEART, Blocks.AIR);
        boolean activeAfterHeart = village.settlement().isActive();
        village.captain().kill(helper.getLevel());

        helper.assertTrue(activeAfterHeart, "The village must stay active while its captain lives");
        helper.assertTrue(village.settlement().state() == SettlementState.RUINS, "The village must be ruins");
        helper.succeed();
    }

    /** Counts the items of the bank chest of the test. */
    private static int count(GameTestHelper helper, Item item) {
        BankChestBlockEntity chest = (BankChestBlockEntity) helper.getLevel().getBlockEntity(helper.absolutePos(CHEST));
        int total = 0;
        for (int slot = 0; slot < chest.container().getContainerSize(); slot++) {
            ItemStack stack = chest.container().getItem(slot);
            if (stack.is(item)) {
                total += stack.getCount();
            }
        }
        return total;
    }

    /**
     * A village in ruins with its bank chest.
     *
     * @param village  the village
     * @param share    the emeralds of the treasury in the bank before the ruin
     * @param treasury the treasury of the faction before the test: each test puts it back at the end, because the
     *                 other tests use the same factions
     */
    private record RuinedBank(Village village, int share, long treasury) {
        void restoreTreasury(GameTestHelper helper) {
            SettlementData data = SettlementData.get(helper.getLevel().getServer());
            String faction = village.settlement().factionId();
            data.addTreasury(faction, treasury - data.treasury(faction));
        }
    }

    /**
     * Makes a village with a bank chest, 100 emeralds in the treasury and only 10 bread in the stock, and ruins it:
     * the captain dies, then the heart breaks. The start stock does not stay: with a high start level, its items fill
     * the chest before the bread.
     */
    private static RuinedBank ruinedVillageWithBank(GameTestHelper helper) {
        RuinedBank bank = villageWithBank(helper);
        ruin(helper, bank.village());
        return bank;
    }

    /** The captain dies, then the heart breaks: the village becomes ruins. */
    private static void ruin(GameTestHelper helper, Village village) {
        village.captain().kill(helper.getLevel());
        helper.setBlock(HEART, Blocks.AIR);
    }

    /** The village of {@link #ruinedVillageWithBank}, still active. */
    private static RuinedBank villageWithBank(GameTestHelper helper) {
        TestSupport.removeEarlierBankChests(helper);
        Village village = village(helper);
        helper.setBlock(CHEST, ModBlocks.BANK_CHEST.get());
        SettlementData data = SettlementData.get(helper.getLevel().getServer());
        String faction = village.settlement().factionId();
        long before = data.treasury(faction);
        data.addTreasury(faction, 100 - before);
        TestSupport.emptyStock(village.settlement());
        village.settlement().economy().stock().set("minecraft:bread", 10);
        int share = BankChests.emeraldShare(helper.getLevel().getServer(), village.settlement());
        return new RuinedBank(village, share, before);
    }

    /**
     * The village becomes ruins while a player has its bank chest open and took 4 bread. The chest holds each item
     * one time: 6 bread and the share of the treasury. When the chest breaks, it drops the same items.
     */
    @GameTest(template = "arena", timeoutTicks = 40, batch = "ruins_bank_open")
    public static void ruinsWithAnOpenChestKeepEachItemOnce(GameTestHelper helper) {
        RuinedBank bank = villageWithBank(helper);
        Village village = bank.village();
        VillageHearts.register(helper.getLevel(), helper.absolutePos(HEART));
        ServerPlayer player = TestSupport.mockPlayer(helper);
        player.setGameMode(GameType.SURVIVAL);
        BlockPos chestPos = helper.absolutePos(CHEST);
        player.setPos(chestPos.getX() + 0.5, chestPos.getY(), chestPos.getZ() + 1.5);
        BankChests.onConfirm(player, chestPos);
        boolean opened = player.containerMenu instanceof ChestMenu;
        BankChestBlockEntity chest = (BankChestBlockEntity) helper.getLevel().getBlockEntity(helper.absolutePos(CHEST));
        int taken = chest.container().removeItemType(Items.BREAD, 4).getCount();

        ruin(helper, village);
        player.closeContainer();
        int bread = count(helper, Items.BREAD);
        int emeralds = count(helper, Items.EMERALD);
        int stock = village.settlement().economy().stock().count("minecraft:bread");
        helper.getLevel().getServer().getPlayerList().remove(player);
        helper.setBlock(CHEST, Blocks.AIR);
        int droppedBread = dropped(helper, Items.BREAD);
        int droppedEmeralds = dropped(helper, Items.EMERALD);
        helper.killAllEntitiesOfClass(ItemEntity.class);
        bank.restoreTreasury(helper);

        helper.assertTrue(opened && taken == 4, "The player must open the chest and take 4 bread");
        helper.assertTrue(village.settlement().state() == SettlementState.RUINS, "The village must be ruins");
        helper.assertTrue(bread == 6 && stock == 0, "Expected 6 bread in the chest and 0 in the stock, found "
                + bread + " and " + stock);
        helper.assertTrue(emeralds == bank.share(), "Expected " + bank.share() + " emeralds in the chest, found "
                + emeralds);
        helper.assertTrue(droppedBread == 6 && droppedEmeralds == bank.share(), "The drops must match the chest: "
                + droppedBread + " bread and " + droppedEmeralds + " emeralds");
        helper.succeed();
    }

    /** The number of items of this type that lie on the ground near the bank chest of the test. */
    private static int dropped(GameTestHelper helper, Item item) {
        return helper.getEntities(EntityType.ITEM, CHEST, 3.0).stream()
                .filter(entity -> entity.getItem().is(item))
                .mapToInt(entity -> entity.getItem().getCount())
                .sum();
    }

    /** The stock and the share of the treasury go into the bank chest. In ruins, the chest keeps its items. */
    @GameTest(template = "arena", timeoutTicks = 40, batch = "ruins_bank")
    public static void ruinsKeepTheBankContent(GameTestHelper helper) {
        RuinedBank ruined = ruinedVillageWithBank(helper);
        Village village = ruined.village();
        int share = ruined.share();
        SettlementData data = SettlementData.get(helper.getLevel().getServer());
        int bread = count(helper, Items.BREAD);
        int emeralds = count(helper, Items.EMERALD);
        int stock = village.settlement().economy().stock().count("minecraft:bread");
        long treasury = data.treasury(village.settlement().factionId());

        ServerPlayer player = TestSupport.mockPlayer(helper);
        BankChests.onClose((BankChestBlockEntity) helper.getLevel().getBlockEntity(helper.absolutePos(CHEST)), player);
        int afterClose = count(helper, Items.BREAD);
        helper.getLevel().getServer().getPlayerList().remove(player);
        helper.setBlock(CHEST, Blocks.AIR);
        ruined.restoreTreasury(helper);

        helper.assertTrue(village.settlement().state() == SettlementState.RUINS, "The village must be ruins");
        helper.assertTrue(bread == 10 && stock == 0, "The 10 bread must go from the stock into the chest, found "
                + bread + " in the chest and " + stock + " in the stock");
        helper.assertTrue(emeralds == share && treasury == 100 - share, "Expected " + share
                + " emeralds in the chest, found " + emeralds + " (treasury " + treasury + ")");
        helper.assertTrue(afterClose == 10, "In ruins, the chest must keep its items when it closes");
        helper.assertItemEntityPresent(Items.BREAD, CHEST, 2.0);
        helper.killAllEntitiesOfClass(ItemEntity.class);
        helper.succeed();
    }

    /** Restore: the settlement is active, a heart of the same settlement is back, the bank items go back. */
    @GameTest(template = "arena", timeoutTicks = 40, batch = "ruins_restore")
    public static void restoreBringsBackHeartAndBank(GameTestHelper helper) {
        RuinedBank ruined = ruinedVillageWithBank(helper);
        Village village = ruined.village();
        SettlementData data = SettlementData.get(helper.getLevel().getServer());
        String faction = village.settlement().factionId();

        BlockPos heartPos = Settlements.restore(helper.getLevel(), village.settlement());

        boolean heart = helper.getLevel().getBlockEntity(heartPos) instanceof VillageHeartBlockEntity found
                && found.getVillageId().toString().equals(village.settlement().id());
        int stock = village.settlement().economy().stock().count("minecraft:bread");
        int inChest = count(helper, Items.BREAD) + count(helper, Items.EMERALD);
        long treasury = data.treasury(faction);
        helper.setBlock(CHEST, Blocks.AIR);
        ruined.restoreTreasury(helper);

        helper.assertTrue(village.settlement().isActive(), "The village must be active");
        helper.assertTrue(heartPos.equals(helper.absolutePos(HEART)) && heart,
                "A heart of the same settlement must be at the position of the heart");
        helper.assertTrue(stock == 10, "The bread must go back into the stock, found " + stock);
        helper.assertTrue(treasury == 100, "The emeralds must go back into the treasury, found " + treasury);
        helper.assertTrue(inChest == 0, "The chest must be empty");
        helper.succeed();
    }

    /**
     * Restore of ruins with no known heart, for example a far natural village that no player visited: the heart of
     * the generation links to the settlement, and no second heart comes on the roof above it.
     */
    @GameTest(template = "arena", timeoutTicks = 40, batch = "ruins_restore_generated")
    public static void restoreUsesTheHeartOfTheGeneration(GameTestHelper helper) {
        ServerLevel level = helper.getLevel();
        SettlementData data = SettlementData.get(level.getServer());
        BlockPos pos = helper.absolutePos(HEART);
        helper.setBlock(HEART, ModBlocks.VILLAGE_HEART.get());
        BlockPos roof = HEART.above(3);
        helper.setBlock(roof, Blocks.STONE);
        Settlement settlement = new Settlement(UUID.randomUUID().toString(), pos.getX() >> 4, pos.getZ() >> 4,
                "test_faction", "Far ruins", pos.getX(), pos.getZ());
        settlement.setState(SettlementState.RUINS);
        data.registry().add(settlement);

        BlockPos heartPos = Settlements.restore(level, settlement);

        boolean linked = level.getBlockEntity(pos) instanceof VillageHeartBlockEntity heart
                && heart.getVillageId().toString().equals(settlement.id());
        boolean second = level.getBlockState(helper.absolutePos(roof.above())).is(ModBlocks.VILLAGE_HEART.get());
        boolean active = settlement.isActive();
        int heartY = settlement.heartY();
        helper.setBlock(HEART, Blocks.AIR);
        helper.setBlock(roof, Blocks.AIR);
        helper.setBlock(roof.above(), Blocks.AIR);
        settlement.setState(SettlementState.RUINS);
        data.setDirty();

        helper.assertTrue(heartPos.equals(pos) && heartY == pos.getY() && linked,
                "The restore must use the heart at " + pos + ", not " + heartPos);
        helper.assertTrue(!second, "The restore must not put a second heart on the roof");
        helper.assertTrue(active, "The settlement must be active");
        helper.succeed();
    }
}
