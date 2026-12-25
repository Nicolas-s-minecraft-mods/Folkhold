package io.github.nicolasgoyon.folkhold.world.gametest;

import io.github.nicolasgoyon.folkhold.blocks.registry.ModBlocks;
import io.github.nicolasgoyon.folkhold.core.gametest.GameTest;
import io.github.nicolasgoyon.folkhold.core.gametest.GameTestHolder;
import io.github.nicolasgoyon.folkhold.core.sim.settlement.Settlement;
import io.github.nicolasgoyon.folkhold.world.FolkholdWorld;
import io.github.nicolasgoyon.folkhold.world.block.VillageHeartBlockEntity;
import io.github.nicolasgoyon.folkhold.world.config.WorldConfig;
import io.github.nicolasgoyon.folkhold.world.faction.FactionData;
import io.github.nicolasgoyon.folkhold.world.faction.ReputationData;
import io.github.nicolasgoyon.folkhold.world.settlement.Settlements;
import io.github.nicolasgoyon.folkhold.world.village.VillageHearts;
import io.github.nicolasgoyon.folkhold.world.village.structure.PortShips;
import java.util.List;
import java.util.Optional;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.vehicle.boat.Boat;
import net.minecraft.world.level.block.Blocks;

/**
 * In-game tests for the moored ship of a port ({@link PortShips}). A vanilla boat is the ship: the test server has no
 * Small Ships.
 */
@GameTestHolder(FolkholdWorld.MOD_ID)
public final class PortShipGameTests {
    private static final BlockPos HEART = new BlockPos(8, 1, 8);
    private static final BlockPos MOORING = new BlockPos(3, 1, 3);
    /** The end of the jetty in the pool of the test of the mooring. */
    private static final BlockPos END = new BlockPos(7, 3, 2);

    private PortShipGameTests() {
    }

    /**
     * The ship floats across the jetty, 3 blocks from its end, and keeps its mooring in its data. With a block in the
     * water under its hull, there is no ship.
     */
    @GameTest(template = "arena", timeoutTicks = 20, batch = "port_ship")
    public static void theShipNeedsOpenWaterUnderItsHull(GameTestHelper helper) {
        for (int x = 0; x < TestSupport.ARENA_SIZE - 1; x++) {
            for (int z = 0; z < 10; z++) {
                helper.setBlock(new BlockPos(x, 0, z), Blocks.STONE);
                helper.setBlock(new BlockPos(x, 1, z), Blocks.WATER);
                helper.setBlock(new BlockPos(x, 2, z), Blocks.WATER);
            }
        }
        BlockPos end = helper.absolutePos(END);
        Direction out = helper.getTestRotation().rotate(Direction.SOUTH);
        BlockPos rock = new BlockPos(END.getX() + PortShips.HALF_LENGTH, 2, END.getZ() + PortShips.DISTANCE);
        helper.setBlock(rock, Blocks.STONE);
        helper.assertFalse(moor(helper, end, out), "A ship over a rock must not be in the level");
        helper.setBlock(rock, Blocks.WATER);
        helper.assertTrue(moor(helper, end, out), "The ship must be in the level");
        List<Boat> ships = helper.getLevel().getEntitiesOfClass(Boat.class, helper.getBounds());
        TestSupport.atTestEnd(helper, () -> ships.forEach(Boat::discard));
        helper.assertTrue(ships.size() == 1, "One ship must float: " + ships.size());
        Boat ship = ships.get(0);
        helper.assertTrue(ship.blockPosition().equals(end.relative(out, PortShips.DISTANCE)),
                "The ship must float in front of the jetty: " + ship.blockPosition().subtract(end));
        helper.assertTrue(ship.getDirection().getAxis() != out.getAxis(), "The ship must lie across the jetty: "
                + ship.getDirection());
        helper.assertTrue(PortShips.mooring(ship).equals(Optional.of(end)), "The ship must keep its mooring");
        helper.succeed();
    }

    private static boolean moor(GameTestHelper helper, BlockPos end, Direction out) {
        return PortShips.moor(helper.getLevel(), end, out,
                level -> Optional.ofNullable(EntityType.OAK_BOAT.create(level, EntitySpawnReason.STRUCTURE)));
    }

    /**
     * A player in the moored ship keeps the reputation at the mooring. Away from the mooring, the player loses the
     * reputation of the config once, and the ship then belongs to no village.
     */
    @GameTest(template = "arena", timeoutTicks = 40, batch = "port_ship_take")
    public static void takingTheShipCostsReputationOnce(GameTestHelper helper) {
        Settlement settlement = village(helper);
        ServerPlayer player = TestSupport.mockPlayer(helper);
        Boat ship = ship(helper);
        player.setPos(ship.position());
        helper.assertTrue(player.startRiding(ship, true, true), "The player must get into the ship");
        int before = reputation(helper, player, settlement);
        PortShips.check(player);
        helper.assertTrue(reputation(helper, player, settlement) == before,
                "A player who sits in the ship at its mooring must lose no reputation");
        ship.setPos(ship.position().add(0.0, PortShips.TAKE_DISTANCE + 2.0, 0.0));
        PortShips.check(player);
        int after = before + WorldConfig.REPUTATION_TAKE_SHIP.get();
        helper.assertTrue(reputation(helper, player, settlement) == after, "The player must lose the reputation: "
                + reputation(helper, player, settlement) + " in place of " + after);
        helper.assertTrue(PortShips.mooring(ship).isEmpty(), "The ship must belong to no village");
        PortShips.check(player);
        helper.assertTrue(reputation(helper, player, settlement) == after, "The loss must come once");
        helper.succeed();
    }

    /** A player who breaks the moored ship loses the reputation. */
    @GameTest(template = "arena", timeoutTicks = 40, batch = "port_ship_break")
    public static void breakingTheShipCostsReputation(GameTestHelper helper) {
        Settlement settlement = village(helper);
        ServerPlayer player = TestSupport.mockPlayer(helper);
        Boat ship = ship(helper);
        player.setPos(ship.position().add(1.5, 0.0, 0.0));
        int before = reputation(helper, player, settlement);
        for (int hit = 0; hit < 100 && !ship.isRemoved(); hit++) {
            player.attack(ship);
        }
        helper.assertTrue(ship.isRemoved(), "The hits must break the ship");
        int expected = before + WorldConfig.REPUTATION_TAKE_SHIP.get();
        helper.runAfterDelay(2, () -> {
            helper.assertTrue(reputation(helper, player, settlement) == expected, "The player must lose the "
                    + "reputation: " + reputation(helper, player, settlement) + " in place of " + expected);
            helper.succeed();
        });
    }

    /** A village heart with its settlement. */
    private static Settlement village(GameTestHelper helper) {
        TestSupport.buildFloor(helper);
        helper.setBlock(HEART, ModBlocks.VILLAGE_HEART.get());
        BlockPos pos = helper.absolutePos(HEART);
        VillageHeartBlockEntity heart = (VillageHeartBlockEntity) helper.getLevel().getBlockEntity(pos);
        heart.ensureSettlement();
        VillageHearts.register(helper.getLevel(), pos);
        return Settlements.of(helper.getLevel().getServer(), heart).orElseThrow();
    }

    /** A ship at the mooring. */
    private static Boat ship(GameTestHelper helper) {
        Boat ship = helper.spawn(EntityType.OAK_BOAT, MOORING);
        ship.getPersistentData().store(PortShips.MOORING_TAG, BlockPos.CODEC, helper.absolutePos(MOORING));
        TestSupport.atTestEnd(helper, ship::discard);
        return ship;
    }

    /** The reputation of a player with the village. */
    private static int reputation(GameTestHelper helper, ServerPlayer player, Settlement settlement) {
        MinecraftServer server = helper.getLevel().getServer();
        return ReputationData.get(server).get(player.getUUID())
                .village(FactionData.get(server).byId(settlement.factionId()).orElseThrow(), settlement.id());
    }
}
