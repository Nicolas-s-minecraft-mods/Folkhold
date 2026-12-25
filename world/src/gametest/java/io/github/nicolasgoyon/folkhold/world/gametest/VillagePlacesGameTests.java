package io.github.nicolasgoyon.folkhold.world.gametest;

import io.github.nicolasgoyon.folkhold.blocks.registry.ModBlocks;
import io.github.nicolasgoyon.folkhold.core.gametest.GameTest;
import io.github.nicolasgoyon.folkhold.core.gametest.GameTestHolder;
import io.github.nicolasgoyon.folkhold.core.sim.settlement.Settlement;
import io.github.nicolasgoyon.folkhold.world.FolkholdWorld;
import io.github.nicolasgoyon.folkhold.world.block.VillageHeartBlockEntity;
import io.github.nicolasgoyon.folkhold.world.config.WorldConfig;
import io.github.nicolasgoyon.folkhold.world.economy.Economies;
import io.github.nicolasgoyon.folkhold.world.registry.ModProfessions;
import io.github.nicolasgoyon.folkhold.world.settlement.Settlements;
import io.github.nicolasgoyon.folkhold.world.village.VillageBeds;
import io.github.nicolasgoyon.folkhold.world.village.VillageFolk;
import io.github.nicolasgoyon.folkhold.world.village.VillageHomes;
import io.github.nicolasgoyon.folkhold.world.village.VillageReference;
import java.util.List;
import java.util.Optional;
import java.util.SplittableRandom;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.resources.Identifier;
import net.minecraft.server.MinecraftServer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.npc.villager.Villager;
import net.minecraft.world.level.block.Rotation;
import net.minecraft.world.level.levelgen.structure.BoundingBox;

/**
 * In-game tests for the places of the inhabitants of a village: the beds of the homes (see {@link VillageBeds}). A
 * village has an inhabitant only if it has a bed for it, also for a builder or a handyman. See {@link TestSupport} for the templates and the helpers.
 */
@GameTestHolder(FolkholdWorld.MOD_ID)
public final class VillagePlacesGameTests {
    private static final BlockPos HEART = new BlockPos(8, 1, 8);
    private static final Identifier BARRACKS =
            Identifier.fromNamespaceAndPath(FolkholdWorld.MOD_ID, "village/house_barracks");
    /** A catalogue barracks with a name that does not end with {@code barracks}: 9 x 14 x 9 blocks. */
    private static final Identifier CATALOGUE_BARRACKS = Identifier.fromNamespaceAndPath(
            FolkholdWorld.MOD_ID, "catalogue/ashmark/barracks/plains/barracks_yard");
    /** The tests call the checks of the heart this number of times to create all the villagers. */
    private static final int FILL_CHECKS = 30;
    /** The smallest village radius of the settings. */
    private static final int MIN_RADIUS = 8;
    /** The distance of the inhabitant out of the arena in the test of the count, in blocks. */
    private static final int OUT_DISTANCE = 6;

    private VillagePlacesGameTests() {
    }

    /**
     * A heart in the middle of the arena. The area of its village is the arena: the scan does not count the beds of
     * the other tests.
     */
    private static VillageHeartBlockEntity heart(GameTestHelper helper, List<VillageReference.Piece> pieces) {
        TestSupport.buildFloor(helper);
        helper.setBlock(HEART, ModBlocks.VILLAGE_HEART.get());
        VillageHeartBlockEntity heart = (VillageHeartBlockEntity) helper.getLevel()
                .getBlockEntity(helper.absolutePos(HEART));
        heart.ensureSettlement();
        BoundingBox arena = BoundingBox.fromCorners(helper.absolutePos(BlockPos.ZERO),
                helper.absolutePos(new BlockPos(TestSupport.ARENA_SIZE - 1, 3, TestSupport.ARENA_SIZE - 1)));
        heart.setRepairReference(new VillageReference(pieces, List.of(), Optional.of(arena)));
        return heart;
    }

    private static Settlement settlement(GameTestHelper helper, VillageHeartBlockEntity heart) {
        return Settlements.of(helper.getLevel().getServer(), heart).orElseThrow();
    }

    /** Removes the entities that the checks of the heart created. */
    private static void clear(GameTestHelper helper, VillageHeartBlockEntity heart) {
        heart.getUnits().forEach(Entity::discard);
        heart.getCats().forEach(Entity::discard);
        VillageFolk.inhabitants(helper.getLevel(), heart.getBlockPos()).forEach(Entity::discard);
    }

    /**
     * The heart counts the beds of the homes of its village. The beds in a garrison building of the village structure
     * give no place. The places are the beds: they limit the inhabitants.
     */
    @GameTest(template = "arena", timeoutTicks = 20, batch = "village_places_count")
    public static void heartCountsTheBedsOfTheHomes(GameTestHelper helper) {
        // The barracks template is 9 x 10 x 9: from its origin in the north-west corner, its box covers the blocks
        // from 0 to 8 on the X axis and on the Z axis.
        VillageHeartBlockEntity heart = heart(helper, List.of(new VillageReference.Piece(BARRACKS,
                helper.absolutePos(new BlockPos(0, 1, 0)), Rotation.NONE)));
        Settlement settlement = settlement(helper, heart);
        settlement.economy().setPopulation(20);
        TestSupport.placeBed(helper, new BlockPos(1, 1, 2), Direction.SOUTH);
        TestSupport.placeBed(helper, new BlockPos(3, 1, 2), Direction.SOUTH);
        TestSupport.placeBed(helper, new BlockPos(11, 1, 12), Direction.SOUTH);
        TestSupport.placeBed(helper, new BlockPos(12, 1, 12), Direction.SOUTH);
        TestSupport.placeBed(helper, new BlockPos(13, 1, 12), Direction.SOUTH);

        heart.ensureGarrison(helper.getLevel().getGameTime());

        int beds = settlement.beds();
        int places = VillageBeds.places(settlement);
        int inhabitants = VillageFolk.inhabitantCount(settlement);
        clear(helper, heart);
        int expectedPlaces = 3;
        helper.assertTrue(beds == 3, "Expected 3 beds of homes, found " + beds);
        helper.assertTrue(places == expectedPlaces, "Expected " + expectedPlaces + " places, found " + places);
        helper.assertTrue(inhabitants == expectedPlaces,
                "The places must limit the inhabitants to " + expectedPlaces + ", not " + inhabitants);
        helper.succeed();
    }

    /**
     * A catalogue barracks houses only the garrison: its beds give no place, and no villager of the village has its home
     * bed in it, also a builder or a handyman. The barracks has a name that does not end with {@code barracks}: the
     * type of its building file makes it a garrison building.
     */
    @GameTest(template = "arena", timeoutTicks = 40, batch = "village_places_catalogue_barracks")
    public static void catalogueBarracksHousesOnlyTheGarrison(GameTestHelper helper) {
        // From its origin in the north-west corner, the box of the barracks covers the blocks from 0 to 8 on the X
        // axis and on the Z axis.
        BlockPos origin = helper.absolutePos(new BlockPos(0, 1, 0));
        VillageHeartBlockEntity heart = heart(helper, List.of(new VillageReference.Piece(CATALOGUE_BARRACKS, origin,
                Rotation.NONE)));
        BoundingBox barracks = BoundingBox.fromCorners(origin, origin.offset(8, 13, 8));
        Settlement settlement = settlement(helper, heart);
        settlement.economy().setPopulation(20);
        TestSupport.placeBed(helper, new BlockPos(1, 1, 2), Direction.SOUTH);
        TestSupport.placeBed(helper, new BlockPos(3, 1, 2), Direction.SOUTH);
        TestSupport.placeBed(helper, new BlockPos(5, 1, 2), Direction.SOUTH);
        TestSupport.placeBed(helper, new BlockPos(7, 1, 2), Direction.SOUTH);
        TestSupport.placeBed(helper, new BlockPos(11, 1, 12), Direction.SOUTH);
        TestSupport.placeBed(helper, new BlockPos(12, 1, 12), Direction.SOUTH);
        TestSupport.placeBed(helper, new BlockPos(13, 1, 12), Direction.SOUTH);

        long now = helper.getLevel().getGameTime();
        for (int i = 0; i < FILL_CHECKS; i++) {
            heart.ensureGarrison(now + i);
        }

        int beds = settlement.beds();
        List<Villager> created = VillageFolk.inhabitants(helper.getLevel(), heart.getBlockPos());
        List<BlockPos> homes = created.stream().map(villager -> VillageHomes.home(helper.getLevel(), villager))
                .flatMap(Optional::stream).toList();
        List<BlockPos> inBarracks = homes.stream().filter(barracks::isInside).toList();
        long staff = created.stream().map(villager -> villager.getVillagerData().profession().value())
                .filter(job -> job == ModProfessions.BUILDER.get() || job == ModProfessions.HANDYMAN.get()).count();
        clear(helper, heart);
        int expected = 3;
        helper.assertTrue(beds == expected, "Expected " + expected + " beds of homes out of the barracks, found "
                + beds);
        helper.assertTrue(created.size() == expected, "Expected " + expected + " inhabitants, found "
                + created.size());
        helper.assertTrue(homes.size() == expected && homes.stream().distinct().count() == expected,
                "Each inhabitant must have its own bed: " + homes);
        helper.assertTrue(inBarracks.isEmpty(), "No villager may have its home bed in the barracks: " + inBarracks
                + " (" + staff + " builders and handymen)");
        helper.succeed();
    }

    /**
     * The heart creates no inhabitant for a village with no free place. Each inhabitant gets its own bed at its
     * creation, also a builder or a handyman.
     */
    @GameTest(template = "arena", timeoutTicks = 40, batch = "village_places_fill")
    public static void heartCreatesAnInhabitantForEachPlace(GameTestHelper helper) {
        VillageHeartBlockEntity heart = heart(helper, List.of());
        Settlement settlement = settlement(helper, heart);
        settlement.economy().setPopulation(20);
        TestSupport.placeBeds(helper, 2);

        long now = helper.getLevel().getGameTime();
        for (int i = 0; i < FILL_CHECKS; i++) {
            heart.ensureGarrison(now + i);
        }

        List<Villager> created = VillageFolk.inhabitants(helper.getLevel(), heart.getBlockPos());
        int inhabitants = created.size();
        long withBed = created.stream().map(villager -> VillageHomes.home(helper.getLevel(), villager))
                .flatMap(Optional::stream).distinct().count();
        clear(helper, heart);
        int expected = 2;
        helper.assertTrue(inhabitants == expected, "Expected " + expected + " inhabitants, found " + inhabitants);
        helper.assertTrue(withBed == expected, "Each inhabitant must have its own bed: " + withBed + " beds for "
                + inhabitants + " inhabitants");
        helper.succeed();
    }

    /**
     * The village comes first, then its inhabitants. The first count of the beds sets the population: a village with
     * fewer beds than the population of the simulation gets the population of its beds. A cycle of the economy does
     * not take the population above the beds. After a new bed, the next cycle gives a new inhabitant.
     */
    @GameTest(template = "arena", timeoutTicks = 20, batch = "village_places_population")
    public static void bedsOfTheVillageSetItsPopulation(GameTestHelper helper) {
        VillageHeartBlockEntity heart = heart(helper, List.of());
        Settlement settlement = settlement(helper, heart);
        MinecraftServer server = helper.getLevel().getServer();
        settlement.economy().setInitialized(true);
        settlement.economy().setPopulation(20);
        TestSupport.placeBed(helper, new BlockPos(11, 1, 12), Direction.SOUTH);
        TestSupport.placeBed(helper, new BlockPos(12, 1, 12), Direction.SOUTH);
        TestSupport.placeBed(helper, new BlockPos(13, 1, 12), Direction.SOUTH);

        long now = helper.getLevel().getGameTime();
        heart.ensureGarrison(now);
        int first = settlement.economy().population();
        Economies.runCycle(server, settlement, new SplittableRandom(1));
        int afterCycle = settlement.economy().population();

        TestSupport.placeBed(helper, new BlockPos(11, 1, 9), Direction.SOUTH);
        heart.requestScan();
        heart.ensureGarrison(now + 1);
        Economies.runCycle(server, settlement, new SplittableRandom(1));
        int afterBed = settlement.economy().population();
        clear(helper, heart);

        helper.assertTrue(first == 3, "The 3 beds must set the population at the first count, found " + first);
        helper.assertTrue(afterCycle == 3, "A cycle must not take the population above the beds, found "
                + afterCycle);
        helper.assertTrue(afterBed == 4, "The new bed must give one inhabitant at the next cycle, found "
                + afterBed);
        helper.succeed();
    }

    /**
     * An inhabitant out of the area of its village, near it, still counts for the missing villagers (see
     * {@link VillageFolk#members}). The heart creates no new villager for it. Thus the village does not get more
     * inhabitants than places when the inhabitant comes back.
     */
    @GameTest(template = "arena", timeoutTicks = 40, batch = "village_places_out")
    public static void inhabitantNearTheAreaCountsForTheMissingVillagers(GameTestHelper helper) {
        // The area of the village is the arena: the radius is smaller than the arena.
        TestSupport.setConfigForTest(helper, WorldConfig.VILLAGE_RADIUS, MIN_RADIUS);
        VillageHeartBlockEntity heart = heart(helper, List.of());
        Settlement settlement = settlement(helper, heart);
        settlement.economy().setPopulation(20);
        TestSupport.placeBeds(helper, 2);
        long now = helper.getLevel().getGameTime();
        for (int i = 0; i < FILL_CHECKS; i++) {
            heart.ensureGarrison(now + i);
        }
        List<Villager> filled = VillageFolk.inhabitants(helper.getLevel(), heart.getBlockPos());
        int expected = 2;
        helper.assertTrue(filled.size() == expected, "Expected " + expected + " inhabitants, found " + filled.size());
        BlockPos out = helper.absolutePos(new BlockPos(TestSupport.ARENA_SIZE + OUT_DISTANCE, 1, HEART.getZ()));
        Villager walker = filled.get(0);
        walker.teleportTo(out.getX() + 0.5, out.getY(), out.getZ() + 0.5);
        helper.assertTrue(VillageFolk.inhabitants(helper.getLevel(), heart.getBlockPos()).size() == expected - 1,
                "The inhabitant must be out of the area of the village");

        // The checks come after the refill delay of the garrison.
        long later = now + WorldConfig.GARRISON_REFILL_DELAY_SECONDS.get() * 20L + FILL_CHECKS;
        for (int i = 0; i < FILL_CHECKS; i++) {
            heart.ensureGarrison(later + i);
        }
        int members = VillageFolk.members(helper.getLevel(), heart.getBlockPos()).size();
        clear(helper, heart);
        walker.discard();
        helper.assertTrue(members == expected, "The heart must create no new villager: " + members
                + " inhabitants for " + expected + " places");
        helper.succeed();
    }

    /** A new bed gives a place after the next scan of the village: for example after a finished construction site. */
    @GameTest(template = "arena", timeoutTicks = 20, batch = "village_places_scan")
    public static void newBedGivesAPlaceAfterAScan(GameTestHelper helper) {
        VillageHeartBlockEntity heart = heart(helper, List.of());
        Settlement settlement = settlement(helper, heart);
        TestSupport.placeBeds(helper, 1);
        long now = helper.getLevel().getGameTime();
        heart.ensureGarrison(now);
        int first = settlement.beds();

        TestSupport.placeBeds(helper, 2);
        heart.ensureGarrison(now + 1);
        int beforeScan = settlement.beds();
        heart.requestScan();
        heart.ensureGarrison(now + 2);
        int afterScan = settlement.beds();

        clear(helper, heart);
        helper.assertTrue(first == 1, "Expected 1 bed after the first scan, found " + first);
        helper.assertTrue(beforeScan == 1, "The count must not change before a new scan, found " + beforeScan);
        helper.assertTrue(afterScan == 2, "Expected 2 beds after the new scan, found " + afterScan);
        helper.succeed();
    }
}
