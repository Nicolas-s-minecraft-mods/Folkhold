package io.github.nicolasgoyon.folkhold.core.sim.village;

import static org.junit.jupiter.api.Assertions.assertEquals;

import io.github.nicolasgoyon.folkhold.core.sim.village.VillageSite.Result;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.function.IntBinaryOperator;
import org.junit.jupiter.api.Test;

class VillageSiteTest {
    private static final int SEA = 63;
    private static final int LAND = 70;
    private static final int STEP = VillageSite.STEP;

    /** A flat terrain above the sea level accepts a village. */
    @Test
    void flatDryTerrainIsAccepted() {
        assertEquals(Result.ACCEPTED,
                VillageSite.check(LAND, LAND, SEA, (dx, dz) -> LAND, VillageSiteTest::deepFloor));
    }

    /** The check reads the 8 points around the middle, and not the middle. */
    @Test
    void checkReadsThePointsAroundTheMiddle() {
        Set<List<Integer>> offsets = new HashSet<>();

        VillageSite.check(LAND, LAND, SEA, (dx, dz) -> {
            offsets.add(List.of(dx, dz));
            return LAND;
        }, VillageSiteTest::deepFloor);

        assertEquals(Set.of(List.of(-STEP, -STEP), List.of(0, -STEP), List.of(STEP, -STEP), List.of(-STEP, 0),
                List.of(STEP, 0), List.of(-STEP, STEP), List.of(0, STEP), List.of(STEP, STEP)), offsets);
    }

    /** Water at the middle of the plaza refuses a village, before the check reads the other points. */
    @Test
    void waterInTheMiddleIsRefused() {
        assertEquals(Result.WATER_IN_THE_MIDDLE, VillageSite.check(SEA, SEA - 4, SEA, (dx, dz) -> {
            throw new AssertionError("The check reads no other point");
        }, VillageSiteTest::deepFloor));
    }

    /** A dry middle at the sea level is accepted: only the surface above the floor is water. */
    @Test
    void dryMiddleAtTheSeaLevelIsAccepted() {
        assertEquals(Result.ACCEPTED,
                VillageSite.check(SEA, SEA, SEA, (dx, dz) -> SEA + 1, VillageSiteTest::deepFloor));
    }

    /**
     * A deep lake on 4 points of 9 gives a village, a deep lake on 5 points gives a maritime village. A surface at the
     * sea level is low.
     */
    @Test
    void largeLakeGivesAMaritimeVillage() {
        // The lake covers the west column and the point to the north of the middle.
        Result fourPoints = VillageSite.check(LAND, LAND, SEA,
                (dx, dz) -> dx < 0 || (dx == 0 && dz < 0) ? SEA : LAND, VillageSiteTest::deepFloor);
        // It also covers the point to the south of the middle.
        Result fivePoints = VillageSite.check(LAND, LAND, SEA, (dx, dz) -> dx <= 0 ? SEA : LAND,
                VillageSiteTest::deepFloor);

        assertEquals(Result.ACCEPTED, fourPoints);
        assertEquals(Result.MARITIME, fivePoints);
    }

    /**
     * A slope along the X axis: the 6 pairs on the X axis have the difference of the slope, and the 6 pairs on the Z
     * axis have no difference. The steepest accepted difference is the limit of the mean slope of the 12 pairs.
     */
    @Test
    void steepSlopeIsRefused() {
        int limit = VillageSite.MAX_SLOPE_PERCENT * 12 * STEP / (100 * 6);
        int middle = SEA + 2 * limit;

        Result accepted = VillageSite.check(middle, middle, SEA, (dx, dz) -> middle + Integer.signum(dx) * limit,
                VillageSiteTest::deepFloor);
        Result refused = VillageSite.check(middle, middle, SEA,
                (dx, dz) -> middle + Integer.signum(dx) * (limit + 1), VillageSiteTest::deepFloor);

        assertEquals(Result.ACCEPTED, accepted);
        assertEquals(Result.TOO_STEEP, refused);
    }

    /** A high peak at a corner of the grid changes only 2 pairs of the 12: the village can start. */
    @Test
    void peakAtACornerIsAccepted() {
        assertEquals(Result.ACCEPTED,
                VillageSite.check(LAND, LAND, SEA, (dx, dz) -> dx > 0 && dz > 0 ? LAND + 60 : LAND,
                        VillageSiteTest::deepFloor));
    }

    /**
     * Shallow water on 8 points of 9 is accepted: an island, or a lake shore. The buildings stand on stilts over it.
     * Water one block deeper than the limit on 5 points gives a maritime village.
     */
    @Test
    void shallowWaterIsAccepted() {
        Result island = VillageSite.check(SEA + 1, SEA + 1, SEA, (dx, dz) -> SEA,
                (dx, dz) -> SEA - VillageSite.MAX_SHALLOW_DEPTH);
        Result deeper = VillageSite.check(SEA + 1, SEA + 1, SEA, (dx, dz) -> dx <= 0 ? SEA : SEA + 1,
                (dx, dz) -> dx <= 0 ? SEA - VillageSite.MAX_SHALLOW_DEPTH - 1 : SEA + 1);

        assertEquals(Result.ACCEPTED, island);
        assertEquals(Result.MARITIME, deeper);
    }

    /** The check reads the floor of the low points only. */
    @Test
    void checkReadsTheFloorOfTheLowPoints() {
        Set<List<Integer>> floors = new HashSet<>();

        VillageSite.check(LAND, LAND, SEA, (dx, dz) -> dx < 0 ? SEA : LAND, (dx, dz) -> {
            floors.add(List.of(dx, dz));
            return SEA - 2;
        });

        assertEquals(Set.of(List.of(-STEP, -STEP), List.of(-STEP, 0), List.of(-STEP, STEP)), floors);
    }

    /** The floor of a deep water at each point: the sea, a large lake. */
    private static int deepFloor(int dx, int dz) {
        return SEA - 20;
    }

    /** A small island in deep water: the middle on land, and the 8 other points in deep water. */
    @Test
    void smallIslandGivesAMaritimeVillage() {
        assertEquals(Result.MARITIME, VillageSite.check(SEA + 1, SEA + 1, SEA, (dx, dz) -> SEA,
                VillageSiteTest::deepFloor));
    }

    /** The largest part of the wet points of the tests, in percent. */
    private static final int WET = VillageSite.MAX_WET_PERCENT;
    private static final int WET_STEP = VillageSite.WET_STEP;
    /** The largest part of the wet points of the wide grid of the tests, in percent. */
    private static final int WIDE = VillageSite.MAX_WIDE_WET_PERCENT;

    /**
     * A dry plaza at the sea level in the middle of a lake: the 24 points of the fine grid around it are in water. The
     * check with no water rule accepts the site. The water rule refuses it.
     */
    @Test
    void heartInALakeIsRefused() {
        IntBinaryOperator surface = (dx, dz) -> inSquare(dx, dz) ? SEA : LAND;
        IntBinaryOperator floor = (dx, dz) -> inSquare(dx, dz) ? SEA - 3 : LAND;

        assertEquals(Result.ACCEPTED, VillageSite.check(SEA, SEA, SEA, surface, floor));
        assertEquals(Result.WET_HEART, VillageSite.check(SEA, SEA, SEA, surface, floor, WET, WIDE));
        assertEquals(24, VillageSite.wetPoints(surface, floor, WET_STEP));
    }

    /** True in a square of 21 x 21 blocks around the middle: the lake of {@link #heartInALakeIsRefused}. */
    private static boolean inSquare(int dx, int dz) {
        return Math.abs(dx) <= 10 && Math.abs(dz) <= 10;
    }

    /** Dry ground around the heart is accepted with the water rule. */
    @Test
    void heartOnDryGroundIsAccepted() {
        assertEquals(Result.ACCEPTED,
                VillageSite.check(LAND, LAND, SEA, (dx, dz) -> LAND, (dx, dz) -> LAND, WET, WIDE));
    }

    /**
     * A shore: the water covers the east side of the fine grid. Water at more than {@link VillageSite#WET_STEP} blocks
     * from the middle covers 5 points of 25 (20 percent): the site is accepted. Water at {@link VillageSite#WET_STEP}
     * blocks covers 10 points (40 percent): the site is refused.
     */
    @Test
    void shoreWithWaterOnOneSideIsAcceptedFarFromTheHeart() {
        Result far = VillageSite.check(LAND, LAND, SEA, (dx, dz) -> dx > WET_STEP ? SEA : LAND,
                (dx, dz) -> dx > WET_STEP ? SEA - 3 : LAND, WET, WIDE);
        Result near = VillageSite.check(LAND, LAND, SEA, (dx, dz) -> dx >= WET_STEP ? SEA : LAND,
                (dx, dz) -> dx >= WET_STEP ? SEA - 3 : LAND, WET, WIDE);

        assertEquals(Result.ACCEPTED, far);
        assertEquals(Result.WET_HEART, near);
    }

    /** The limit: 6 wet points of 25 (24 percent) are accepted, 7 wet points (28 percent) are refused. */
    @Test
    void limitOfTheWetPoints() {
        assertEquals(Result.ACCEPTED, VillageSite.check(LAND, LAND, SEA, (dx, dz) -> LAND, wetFloor(6), WET, WIDE));
        assertEquals(Result.WET_HEART, VillageSite.check(LAND, LAND, SEA, (dx, dz) -> LAND, wetFloor(7), WET, WIDE));
    }

    /** A floor under the surface {@code LAND} at the first points of the fine grid, in the order of the rows. */
    private static IntBinaryOperator wetFloor(int points) {
        return (dx, dz) -> {
            if (Math.abs(dx) > 2 * WET_STEP || Math.abs(dz) > 2 * WET_STEP || dx % WET_STEP != 0
                    || dz % WET_STEP != 0) {
                return LAND;
            }
            int index = (dz / WET_STEP + 2) * VillageSite.WET_GRID + dx / WET_STEP + 2;
            int middle = 2 * VillageSite.WET_GRID + 2;
            int order = index > middle ? index - 1 : index;
            return order < points ? LAND - 2 : LAND;
        };
    }

    /** Lava is wet as water: a lava lake around the heart refuses the site. */
    @Test
    void lavaAroundTheHeartIsRefused() {
        assertEquals(Result.WET_HEART, VillageSite.check(LAND, LAND, SEA, (dx, dz) -> LAND,
                (dx, dz) -> dx == 0 && dz == 0 ? LAND : LAND - 1, WET, WIDE));
    }

    /**
     * The water rule refuses a maritime site with a wet heart, and keeps a maritime site with a dry heart. The sea
     * covers 16 points of the wide grid (64 percent): a maritime site has no limit on the wide grid.
     */
    @Test
    void waterRuleAppliesToAMaritimeSite() {
        IntBinaryOperator wetHeart = (dx, dz) -> Math.abs(dx) < STEP && Math.abs(dz) < STEP
                && Math.abs(dx) + Math.abs(dz) <= 2 * WET_STEP && (dx != 0 || dz != 0) ? SEA - 2 : SEA - 20;
        IntBinaryOperator dryHeart = (dx, dz) -> Math.abs(dx) < STEP && Math.abs(dz) < STEP ? SEA + 1
                : SEA - 20;
        IntBinaryOperator surface = (dx, dz) -> Math.abs(dx) < STEP && Math.abs(dz) < STEP ? SEA + 1 : SEA;

        assertEquals(Result.WET_HEART, VillageSite.check(SEA + 1, SEA + 1, SEA, surface, wetHeart, WET, WIDE));
        assertEquals(Result.MARITIME, VillageSite.check(SEA + 1, SEA + 1, SEA, surface, dryHeart, WET, WIDE));
    }

    /** A steep wet site stays too steep: the cave village has its own site. */
    @Test
    void steepWetSiteStaysTooSteep() {
        assertEquals(Result.TOO_STEEP, VillageSite.check(LAND, LAND, SEA, (dx, dz) -> LAND + dx,
                (dx, dz) -> dx == 0 && dz == 0 ? LAND : LAND + dx - 1, WET, WIDE));
    }

    /** The value {@link VillageSite#NO_WET_LIMIT} turns off the water rule. */
    @Test
    void noWetLimitTurnsOffTheRule() {
        IntBinaryOperator surface = (dx, dz) -> inSquare(dx, dz) ? SEA : LAND;
        IntBinaryOperator floor = (dx, dz) -> inSquare(dx, dz) ? SEA - 3 : LAND;

        assertEquals(Result.ACCEPTED,
                VillageSite.check(SEA, SEA, SEA, surface, floor, VillageSite.NO_WET_LIMIT,
                        VillageSite.NO_WET_LIMIT));
    }

    /**
     * A dry plaza in a lake: the land is a square of 41 x 41 blocks around the middle, and the lake covers the 16 outer
     * points of the wide grid (64 percent). The fine grid has no wet point. The wide grid refuses the site.
     */
    @Test
    void coreAcrossALakeIsRefused() {
        IntBinaryOperator surface = (dx, dz) -> Math.max(Math.abs(dx), Math.abs(dz)) <= 20 ? LAND : SEA;
        IntBinaryOperator floor = (dx, dz) -> Math.max(Math.abs(dx), Math.abs(dz)) <= 20 ? LAND : SEA - 3;

        assertEquals(0, VillageSite.wetPoints(surface, floor, WET_STEP));
        assertEquals(16, VillageSite.wetPoints(surface, floor, VillageSite.WIDE_STEP));
        assertEquals(Result.ACCEPTED,
                VillageSite.check(LAND, LAND, SEA, surface, floor, WET, VillageSite.NO_WET_LIMIT));
        assertEquals(Result.WET_HEART, VillageSite.check(LAND, LAND, SEA, surface, floor, WET, WIDE));
    }

    /** A shore at 9 blocks from the middle covers 10 points of the wide grid (40 percent): the site is accepted. */
    @Test
    void shoreOnTheWideGridIsAccepted() {
        assertEquals(Result.ACCEPTED, VillageSite.check(LAND, LAND, SEA, (dx, dz) -> dx > 2 * WET_STEP ? SEA : LAND,
                (dx, dz) -> dx > 2 * WET_STEP ? SEA - 3 : LAND, WET, WIDE));
    }
}
