package io.github.nicolasgoyon.folkhold.world.gametest;

import io.github.nicolasgoyon.folkhold.blocks.registry.ModBlocks;
import io.github.nicolasgoyon.folkhold.core.gametest.GameTest;
import io.github.nicolasgoyon.folkhold.core.gametest.GameTestHolder;
import io.github.nicolasgoyon.folkhold.core.sim.reputation.ReputationTier;
import io.github.nicolasgoyon.folkhold.core.sim.settlement.Settlement;
import io.github.nicolasgoyon.folkhold.core.sim.village.freeplan.WallSurface;
import io.github.nicolasgoyon.folkhold.world.FolkholdWorld;
import io.github.nicolasgoyon.folkhold.world.block.VillageHeartBlockEntity;
import io.github.nicolasgoyon.folkhold.world.config.WorldConfig;
import io.github.nicolasgoyon.folkhold.world.faction.ReputationData;
import io.github.nicolasgoyon.folkhold.world.faction.Reputations;
import io.github.nicolasgoyon.folkhold.world.settlement.Settlements;
import io.github.nicolasgoyon.folkhold.world.village.VillageHearts;
import io.github.nicolasgoyon.folkhold.world.village.VillageReference;
import io.github.nicolasgoyon.folkhold.world.village.WallGates;
import io.github.nicolasgoyon.folkhold.world.village.ferry.Ferries;
import io.github.nicolasgoyon.folkhold.world.village.ferry.FerryLanding;
import io.github.nicolasgoyon.folkhold.world.village.structure.PierBlocks;
import io.github.nicolasgoyon.folkhold.world.village.structure.PierPiece;
import io.github.nicolasgoyon.folkhold.world.village.structure.PortPiece;
import java.util.List;
import java.util.Optional;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.animal.pig.Pig;
import net.minecraft.world.entity.npc.villager.Villager;
import net.minecraft.world.entity.vehicle.boat.AbstractBoat;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.Rotation;
import net.minecraft.world.level.levelgen.structure.StructurePiece;

/**
 * In-game tests for the ferries of the villages ({@link Ferries}). The village is an island in a pool with a pier on
 * its west side and a pier on its east side. The ferry goes around the island.
 */
@GameTestHolder(FolkholdWorld.MOD_ID)
public final class FerryGameTests {
    private static final int SIZE = 32;
    private static final BlockPos HEART = new BlockPos(16, 3, 16);
    private static final int DECK_Y = 3;
    private static final int WATER_TOP = 2;
    /** The first and the last rows of the 2 piers. */
    private static final int WEST_START = 11;
    private static final int WEST_END = 8;
    private static final int EAST_START = 21;
    private static final int EAST_END = 24;
    private static final PierBlocks BLOCKS = new PierBlocks(Blocks.SPRUCE_PLANKS.defaultBlockState(),
            Blocks.SPRUCE_LOG.defaultBlockState(), Blocks.SPRUCE_FENCE.defaultBlockState(),
            Blocks.SPRUCE_STAIRS.defaultBlockState());

    private FerryGameTests() {
    }

    /**
     * A player pays the price, crosses to the other pier around the island and gets out onto its deck. The first click
     * gives only the price. Then the ferry comes back to a player who waits at the first pier.
     */
    @GameTest(template = "arena_large", timeoutTicks = 900, batch = "ferry_crossing", skyAccess = true)
    public static void theFerryCarriesAPlayerToTheOtherPier(GameTestHelper helper) {
        ServerPlayer player = player(helper, 10);
        neutral(village(helper), player);
        AbstractBoat boat = open(helper).orElseThrow();
        Villager ferryman = (Villager) boat.getFirstPassenger();
        helper.assertTrue(ferryman != null, "The ferry must have a ferryman");
        BlockPos west = helper.absolutePos(new BlockPos(WEST_END, DECK_Y, HEART.getZ()));
        BlockPos east = helper.absolutePos(new BlockPos(EAST_END, DECK_Y, HEART.getZ()));
        helper.assertTrue(boat.position().distanceTo(west.getCenter()) < 4.0, "The ferry must be at the west pier: "
                + boat.position().subtract(west.getCenter()));
        player.interactOn(ferryman, InteractionHand.MAIN_HAND, ferryman.position());
        helper.assertTrue(player.getVehicle() == null && emeralds(player) == 10, "The first click must give the price");
        player.interactOn(ferryman, InteractionHand.MAIN_HAND, ferryman.position());
        int price = WorldConfig.FERRY_PRICE.get();
        helper.assertTrue(player.getVehicle() == boat, "The player must be on board: "
                + player.getVehicle());
        helper.assertTrue(emeralds(player) == 10 - price, "The player must pay " + price + ": " + emeralds(player));
        helper.startSequence().thenWaitUntil(() -> {
            helper.assertTrue(player.getVehicle() == null, "The player must get out: " + boat.position());
            helper.assertTrue(player.blockPosition().equals(east.above()), "The player must be on the east pier: "
                    + player.blockPosition().subtract(east));
        }).thenExecute(() -> player.teleportTo(west.getX() + 0.5, west.getY() + 1.0, west.getZ() + 0.5))
                .thenWaitUntil(() -> helper.assertTrue(boat.position().distanceTo(west.getCenter()) < 4.0
                        && boat.getDeltaMovement().horizontalDistance() < 0.1, "The ferry must come back: "
                                + boat.position().subtract(west.getCenter())))
                .thenSucceed();
    }

    /** The ferryman refuses a player with too few emeralds and an enemy of the village. */
    @GameTest(template = "arena_large", timeoutTicks = 40, batch = "ferry_refusal", skyAccess = true)
    public static void theFerrymanRefusesAnEnemyAndAPoorPlayer(GameTestHelper helper) {
        Settlement settlement = village(helper);
        ServerPlayer player = player(helper, WorldConfig.FERRY_PRICE.get() - 1);
        neutral(settlement, player);
        helper.assertTrue(open(helper).isPresent(), "The village must have a ferry");
        BlockPos heart = helper.absolutePos(HEART);
        helper.assertTrue(Ferries.ask(player, heart) == Ferries.Answer.PRICE, "The ferryman must give the price");
        Ferries.Answer poor = Ferries.ask(player, heart);
        helper.assertTrue(poor == Ferries.Answer.POOR && player.getVehicle() == null,
                "A player with too few emeralds must not get on board: " + poor);
        player.getInventory().add(new ItemStack(Items.EMERALD, 20));
        Reputations.apply(helper.getLevel().getServer(), player, settlement.factionId(), settlement.id(), -1000);
        Ferries.Answer enemy = Ferries.ask(player, heart);
        helper.assertTrue(enemy == Ferries.Answer.REFUSES && player.getVehicle() == null
                && emeralds(player) == WorldConfig.FERRY_PRICE.get() + 19,
                "An enemy of the village must not get on board: " + enemy);
        helper.succeed();
    }

    /** A player cannot break the ferry or hurt the ferryman, and a mob does not get into the ferry. */
    @GameTest(template = "arena_large", timeoutTicks = 60, batch = "ferry_protection", skyAccess = true)
    public static void theFerryIsProtected(GameTestHelper helper) {
        village(helper);
        ServerPlayer player = player(helper, 0);
        AbstractBoat boat = open(helper).orElseThrow();
        Villager ferryman = (Villager) boat.getFirstPassenger();
        for (int hit = 0; hit < 30; hit++) {
            player.attack(boat);
            player.attack(ferryman);
        }
        helper.assertTrue(boat.isAlive() && ferryman.getHealth() == ferryman.getMaxHealth(),
                "A player must not hurt the ferry");
        Pig pig = helper.spawn(EntityType.PIG, new BlockPos(WEST_END - 2, DECK_Y, HEART.getZ()));
        helper.assertFalse(pig.startRiding(boat, true, true), "A mob must not get into the ferry");
        helper.assertFalse(player.startRiding(boat, true, true),
                "A player who did not pay must not get into the ferry");
        pig.discard();
        helper.succeed();
    }

    /** The ferry of a port stops at the end of a side jetty: the end of the jetty is free for the player. */
    @GameTest(template = "arena_large", timeoutTicks = 20, batch = "ferry_port", skyAccess = true)
    public static void theFerryStopsAtASideJettyOfAPort(GameTestHelper helper) {
        for (int x = 0; x < SIZE; x++) {
            for (int z = 0; z < SIZE; z++) {
                boolean land = x == 0 || z <= 2 || x == SIZE - 1 || z == SIZE - 1;
                helper.setBlock(new BlockPos(x, 0, z), Blocks.STONE);
                helper.setBlock(new BlockPos(x, 1, z), land ? Blocks.STONE : Blocks.WATER);
                helper.setBlock(new BlockPos(x, 2, z), land ? Blocks.STONE : Blocks.WATER);
            }
        }
        BlockPos gate = helper.absolutePos(new BlockPos(HEART.getX(), DECK_Y, 2));
        PortPiece port = new PortPiece(gate.getX(), gate.getZ(), 0, 1, gate.getY(),
                gate.getY() - DECK_Y + WATER_TOP - 1, BLOCKS);
        place(helper, port);
        FerryLanding landing = FerryLanding.of(helper.getLevel(), gate, WallGates.NONE, port.getBoundingBox())
                .orElseThrow();
        BlockPos deck = helper.absolutePos(new BlockPos(HEART.getX() - PortPiece.JETTY_OFFSET, DECK_Y,
                2 + PortPiece.REACH));
        helper.assertTrue(landing.deck().equals(deck), "The landing must be at the end of a side jetty: "
                + landing.deck().subtract(deck));
        helper.assertTrue(helper.getLevel().getBlockState(deck.above()).isAir()
                && helper.getLevel().getBlockState(deck.above(2)).isAir(), "The end of the jetty must be free");
        helper.succeed();
    }

    /**
     * A pier goes to the east from a gate at the north of the heart. The ferry stops at the end of the deck: the
     * direction of the pier comes from its gate, not from its position.
     */
    @GameTest(template = "arena_large", timeoutTicks = 20, batch = "ferry_gate_side", skyAccess = true)
    public static void theDirectionOfAPierComesFromItsGate(GameTestHelper helper) {
        int row = 6;
        for (int x = 0; x < SIZE; x++) {
            for (int z = 0; z < SIZE; z++) {
                boolean land = x < WEST_START || z == 0 || x == SIZE - 1 || z == SIZE - 1;
                helper.setBlock(new BlockPos(x, 0, z), Blocks.STONE);
                helper.setBlock(new BlockPos(x, 1, z), land ? Blocks.STONE : Blocks.WATER);
                helper.setBlock(new BlockPos(x, 2, z), land ? Blocks.STONE : Blocks.WATER);
            }
        }
        BlockPos start = helper.absolutePos(new BlockPos(WEST_START, DECK_Y, row));
        PierPiece pier = new PierPiece(start.getX(), start.getZ(), 1, 0, 4, start.getY(), BLOCKS,
                start.getY() - DECK_Y + WATER_TOP - 1, false);
        place(helper, pier);
        // The first row of the gate is its outer row, next to the pier.
        WallGates gates = WallGates.of(helper.getLevel().getStructureManager(), new VillageReference(List.of(
                new VillageReference.Piece(Identifier.fromNamespaceAndPath(FolkholdWorld.MOD_ID, "village/birch/gate"),
                        start.offset(-1, 0, -(WallSurface.GATE_WIDTH / 2)), Rotation.CLOCKWISE_90))));
        BlockPos heart = helper.absolutePos(new BlockPos(WEST_START, DECK_Y, SIZE - 4));

        FerryLanding landing = FerryLanding.of(helper.getLevel(), heart, gates, pier.getBoundingBox()).orElseThrow();

        BlockPos deck = start.east(3);
        helper.assertTrue(landing.out() == Direction.EAST && landing.deck().equals(deck),
                "The ferry must stop at the east end of the pier: " + landing.out() + " "
                        + landing.deck().subtract(deck));
        helper.succeed();
    }

    /** With land across the water between the piers, the village has no ferry. */
    @GameTest(template = "arena_large", timeoutTicks = 40, batch = "ferry_no_route", skyAccess = true)
    public static void thePiersNeedTheSameWater(GameTestHelper helper) {
        village(helper);
        player(helper, 0);
        for (int z = 0; z < SIZE; z++) {
            helper.setBlock(new BlockPos(HEART.getX(), 2, z), Blocks.STONE);
        }
        helper.assertTrue(open(helper).isEmpty(), "2 piers on 2 waters must have no ferry");
        helper.succeed();
    }

    /** A better reputation gives a lower price. */
    @GameTest(template = "empty", timeoutTicks = 20, batch = "ferry_price")
    public static void aGoodReputationGivesALowerPrice(GameTestHelper helper) {
        int neutral = Ferries.price(ReputationTier.NEUTRAL);
        int friend = Ferries.price(ReputationTier.FRIEND);
        int ally = Ferries.price(ReputationTier.ALLY);
        helper.assertTrue(neutral == 4 && friend == 3 && ally == 2, "Prices: " + neutral + ", " + friend + ", " + ally);
        TestSupport.setConfigForTest(helper, WorldConfig.FERRY_PRICE, 1);
        helper.assertTrue(Ferries.price(ReputationTier.ALLY) == 1, "A crossing with a price costs 1 emerald or more");
        TestSupport.setConfigForTest(helper, WorldConfig.FERRY_PRICE, 0);
        helper.assertTrue(Ferries.price(ReputationTier.NEUTRAL) == 0, "The price 0 must give a free ferry");
        helper.succeed();
    }

    /** An island with a village heart and 2 piers in a pool. */
    private static Settlement village(GameTestHelper helper) {
        for (int x = 0; x < SIZE; x++) {
            for (int z = 0; z < SIZE; z++) {
                boolean edge = x == 0 || z == 0 || x == SIZE - 1 || z == SIZE - 1;
                boolean island = x >= 12 && x <= 20 && z >= 10 && z <= 22;
                helper.setBlock(new BlockPos(x, 0, z), Blocks.STONE);
                helper.setBlock(new BlockPos(x, 1, z), edge || island ? Blocks.STONE : Blocks.WATER);
                helper.setBlock(new BlockPos(x, 2, z), edge || island ? Blocks.STONE : Blocks.WATER);
            }
        }
        piers(helper).forEach(pier -> place(helper, pier));
        helper.setBlock(HEART, ModBlocks.VILLAGE_HEART.get());
        BlockPos pos = helper.absolutePos(HEART);
        VillageHeartBlockEntity heart = (VillageHeartBlockEntity) helper.getLevel().getBlockEntity(pos);
        heart.ensureSettlement();
        VillageHearts.register(helper.getLevel(), pos);
        return Settlements.of(helper.getLevel().getServer(), heart).orElseThrow();
    }

    private static Optional<AbstractBoat> open(GameTestHelper helper) {
        Optional<AbstractBoat> boat = Ferries.open(helper.getLevel(), helper.absolutePos(HEART),
                piers(helper).stream().map(StructurePiece::getBoundingBox).toList());
        TestSupport.atTestEnd(helper, () -> boat.ifPresent(ferry -> {
            ferry.getPassengers().forEach(Entity::discard);
            ferry.discard();
        }));
        return boat;
    }

    /** The 2 piers of the village, with the steps down into the water on the side of the higher Z. */
    private static List<PierPiece> piers(GameTestHelper helper) {
        BlockPos west = helper.absolutePos(new BlockPos(WEST_START, DECK_Y, HEART.getZ()));
        BlockPos east = helper.absolutePos(new BlockPos(EAST_START, DECK_Y, HEART.getZ()));
        int lowestStep = west.getY() - DECK_Y + WATER_TOP - 1;
        return List.of(new PierPiece(west.getX(), west.getZ(), -1, 0, WEST_START - WEST_END + 1, west.getY(), BLOCKS,
                lowestStep, false), new PierPiece(east.getX(), east.getZ(), 1, 0, EAST_END - EAST_START + 1,
                        east.getY(), BLOCKS, lowestStep, false));
    }

    private static void place(GameTestHelper helper, StructurePiece piece) {
        ServerLevel level = helper.getLevel();
        BlockPos pivot = piece.getBoundingBox().getCenter();
        piece.postProcess(level, level.structureManager(), level.getChunkSource().getGenerator(), level.getRandom(),
                piece.getBoundingBox(), ChunkPos.containing(pivot), pivot);
    }

    /** A survival player on the west pier with emeralds. */
    private static ServerPlayer player(GameTestHelper helper, int emeralds) {
        ServerPlayer player = TestSupport.mockPlayer(helper);
        player.setGameMode(GameType.SURVIVAL);
        BlockPos pos = helper.absolutePos(new BlockPos(WEST_END + 1, DECK_Y + 1, HEART.getZ()));
        player.teleportTo(pos.getX() + 0.5, pos.getY(), pos.getZ() + 0.5);
        if (emeralds > 0) {
            player.getInventory().add(new ItemStack(Items.EMERALD, emeralds));
        }
        return player;
    }

    /** The factions have a different first reputation with a player: the tests start with 0. */
    private static void neutral(Settlement settlement, ServerPlayer player) {
        ReputationData reputation = ReputationData.get(player.level().getServer());
        reputation.get(player.getUUID()).setFaction(settlement.factionId(), 0);
        reputation.get(player.getUUID()).setVillage(settlement.id(), 0);
    }

    private static int emeralds(ServerPlayer player) {
        return player.getInventory().countItem(Items.EMERALD);
    }
}
