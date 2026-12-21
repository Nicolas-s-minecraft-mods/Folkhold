package io.github.nicolasgoyon.folkhold.world.gametest;

import io.github.nicolasgoyon.folkhold.world.FolkholdWorld;
import io.github.nicolasgoyon.folkhold.world.economy.Merchants;
import io.github.nicolasgoyon.folkhold.world.entity.ArcherEntity;
import io.github.nicolasgoyon.folkhold.world.registry.ModEntities;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.npc.villager.Villager;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.entity.vehicle.boat.Boat;
import net.minecraft.world.level.GameType;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

/**
 * In-game tests of the rides of the mobs of a village in the vehicles (see {@code VehicleRides}), as the moored boat
 * of a Valeholm pier of issue #1509: a villager and an archer sat in the boat for a day and a night.
 */
@GameTestHolder(FolkholdWorld.MOD_ID)
@PrefixGameTestTemplate(false)
public final class VehicleRideGameTests {
    /** The position of the boat, on the floor. */
    private static final BlockPos VEHICLE = new BlockPos(4, 1, 4);
    /** The position of the second vehicle: the control with a vanilla villager. */
    private static final BlockPos CONTROL = new BlockPos(10, 1, 10);
    /** The mobs touch the vehicles for this number of ticks. */
    private static final int TOUCH_TICKS = 40;

    private VehicleRideGameTests() {
    }

    /**
     * A villager of a faction village and an archer stand on a boat. They must not get in: no player and no job asks
     * for the ride. A vanilla villager on another boat gets in: the vanilla boat takes the mobs that touch it.
     */
    @GameTest(template = "arena", timeoutTicks = TOUCH_TICKS + 40, batch = "vehicle_ride_touch")
    public static void villageMobsDoNotGetIntoAVehicleThatTheyTouch(GameTestHelper helper) {
        TestSupport.buildFloor(helper);
        Boat boat = boat(helper, VEHICLE);
        Boat control = boat(helper, CONTROL);
        Villager folk = folk(helper, VEHICLE);
        ArcherEntity archer = TestSupport.spawnUnit(helper, ModEntities.ARCHER.get(), VEHICLE);
        Villager vanilla = helper.spawn(EntityType.VILLAGER, CONTROL);
        TestSupport.atTestEnd(helper, () -> {
            folk.discard();
            archer.discard();
            vanilla.discard();
            boat.discard();
            control.discard();
        });
        helper.runAfterDelay(TOUCH_TICKS, () -> {
            helper.assertTrue(vanilla.getVehicle() == control, "The vanilla villager must get into the boat that it "
                    + "touches: the test needs a boat that takes the mobs");
            helper.assertFalse(folk.isPassenger(), "The villager of the village must not get into the boat");
            helper.assertFalse(archer.isPassenger(), "The archer must not get into the boat");
            helper.succeed();
        });
    }

    /**
     * The load of a saved world starts the ride of each passenger again, with the force of the load. A villager of a
     * faction village in a boat with no asked ride gets out at the load. A ride that a player asked goes on: the
     * villager gets in when a player holds its lead, and it gets in again after the load with no lead.
     */
    @GameTest(template = "arena", timeoutTicks = 40, batch = "vehicle_ride_load")
    public static void loadFreesAVillagerInABoatWithNoAskedRide(GameTestHelper helper) {
        TestSupport.buildFloor(helper);
        Boat boat = boat(helper, VEHICLE);
        Boat other = boat(helper, CONTROL);
        Villager folk = folk(helper, VEHICLE.east(2));
        Villager led = folk(helper, CONTROL.east(2));
        Player player = helper.makeMockPlayer(GameType.SURVIVAL);
        TestSupport.atTestEnd(helper, () -> {
            folk.discard();
            led.discard();
            boat.discard();
            other.discard();
        });
        helper.assertFalse(folk.startRiding(boat, true), "The load must not put back a villager in a boat with no "
                + "asked ride");
        helper.assertFalse(folk.isPassenger(), "The villager with no asked ride must stay out of the boat");
        led.setLeashedTo(player, true);
        helper.assertTrue(led.startRiding(other, true), "A villager on the lead of a player must get into the boat");
        led.dropLeash(true, false);
        led.stopRiding();
        helper.assertTrue(led.startRiding(other, true), "The asked ride must go on after the load");
        helper.succeed();
    }

    private static Boat boat(GameTestHelper helper, BlockPos pos) {
        Boat boat = helper.spawn(EntityType.BOAT, pos);
        boat.setPos(Vec3.atBottomCenterOf(helper.absolutePos(pos)));
        return boat;
    }

    /** A villager of a faction village: the villager has the village of the test. */
    private static Villager folk(GameTestHelper helper, BlockPos pos) {
        Villager villager = helper.spawn(EntityType.VILLAGER, pos);
        villager.getPersistentData().putLong(Merchants.VILLAGE_TAG, helper.absolutePos(BlockPos.ZERO).asLong());
        return villager;
    }
}
