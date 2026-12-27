package io.github.nicolasgoyon.folkhold.world.village;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import io.github.nicolasgoyon.folkhold.core.sim.village.freeplan.Plaza;
import io.github.nicolasgoyon.folkhold.core.sim.village.freeplan.VillageOutline;
import java.util.BitSet;
import java.util.List;
import net.minecraft.core.BlockPos;
import org.junit.jupiter.api.Test;

/**
 * The walls of a village ({@link VillageWalls}). The village with a free outline of the tests has its heart at
 * (50, 64, 50). Its outer wall is a rectangle from (10, 30) to (90, 70), with a north gate and an east gate. Its inner
 * wall is a square from (40, 40) to (60, 60), with a south gate.
 */
class VillageWallsTest {
    private static final int SIZE = 100;
    private static final BlockPos HEART = new BlockPos(50, 64, 50);
    private static final VillageExits.Approach NORTH = approach(50, 30, 0, -1);
    private static final VillageExits.Approach EAST = approach(90, 50, 1, 0);
    private static final VillageExits.Approach INNER = approach(50, 60, 0, 1);
    private static final VillageWalls ONE = new VillageWalls(HEART, List.of(NORTH, EAST),
            List.of(ground(10, 30, 90, 70, NORTH, EAST)));
    private static final VillageWalls TWO = new VillageWalls(HEART, List.of(NORTH, EAST, INNER),
            List.of(ground(40, 40, 60, 60, INNER), ground(10, 30, 90, 70, NORTH, EAST)));

    /** The approach of a gate of 3 columns, with the direction out of the village. */
    private static VillageExits.Approach approach(int x, int z, int outX, int outZ) {
        BlockPos gate = new BlockPos(x, 64, z);
        BlockPos side = new BlockPos(Math.abs(outZ), 0, Math.abs(outX));
        return new VillageExits.Approach(gate.offset(outX * VillageExits.APPROACH_DISTANCE, 0,
                outZ * VillageExits.APPROACH_DISTANCE), List.of(gate.subtract(side), gate, gate.offset(side)));
    }

    /** The ground in a rectangle, with the row in front of each gate. */
    private static VillageGround ground(int minX, int minZ, int maxX, int maxZ, VillageExits.Approach... gates) {
        BitSet cells = new BitSet(SIZE * SIZE);
        for (int z = minZ; z <= maxZ; z++) {
            cells.set(z * SIZE + minX, z * SIZE + maxX + 1);
        }
        for (VillageExits.Approach gate : gates) {
            BlockPos out = RaidMarch.front(gate).subtract(gate.gates().get(1));
            gate.gates().forEach(pos -> cells.set((pos.getZ() + out.getZ()) * SIZE + pos.getX() + out.getX()));
        }
        return new VillageGround(0, 0, new VillageOutline(SIZE, cells, new Plaza(50, 50, 64), List.of()));
    }

    private static BlockPos pos(int x, int z) {
        return new BlockPos(x, 64, z);
    }

    /** A position can be in the wall and farther from the heart than the nearest gate. */
    @Test
    void theOutlineGivesTheInsideOfAFreeVillage() {
        assertTrue(ONE.isInside(pos(85, 52)));
        assertTrue(ONE.isInside(pos(89, 50)));
        assertFalse(ONE.isInside(pos(90, 50)));
        assertFalse(ONE.isInside(pos(91, 50)));
        assertFalse(ONE.isInside(pos(50, 25)));
        assertTrue(ONE.isOutside(pos(50, 25)));
        assertFalse(ONE.isOutside(pos(85, 52)));
        assertFalse(TWO.isInside(pos(85, 52)));
        assertTrue(TWO.isInside(pos(55, 55)));
    }

    /** A raider in the wall, near a closed gate, does not go back to the approach of this gate. */
    @Test
    void aRaiderInTheWallWalksToTheHeart() {
        RaidMarch.Leg leg = RaidMarch.next(ONE, approach -> false, pos(88, 50), EAST.point());

        assertEquals(HEART, leg.target());
        assertNull(leg.entering());
        assertNull(leg.forcing());
    }

    /** Between 2 closed walls, a raider goes to a gate of the inner wall, also when an outer gate is nearer. */
    @Test
    void theRaiderGoesToAGateOfTheNextWall() {
        assertEquals(List.of(NORTH, EAST), TWO.nextGates(pos(50, 10)));
        assertEquals(List.of(INNER), TWO.nextGates(pos(85, 50)));
        assertEquals(List.of(), TWO.nextGates(pos(50, 52)));
        assertEquals(INNER.point(), RaidMarch.next(TWO, approach -> true, pos(85, 50), EAST.point()).target());
    }

    @Test
    void aGateIsBetweenTheTwoSidesOfAWall() {
        assertTrue(TWO.isGateBetween(pos(50, 10), pos(85, 50)));
        assertTrue(TWO.isGateBetween(pos(85, 50), pos(50, 52)));
        assertFalse(TWO.isGateBetween(pos(85, 50), pos(20, 50)));
        assertFalse(TWO.isGateBetween(pos(50, 52), pos(85, 50)));
        assertFalse(ONE.isGateBetween(pos(85, 50), pos(50, 52)));
    }

    /** An inner wall with openings has no ground. Only its closed gates in front of the raider count. */
    @Test
    void aRaiderWithNoWayGoesToAClosedInnerGate() {
        VillageWalls walls = new VillageWalls(HEART, List.of(NORTH, EAST, INNER), ONE.grounds());

        assertEquals(List.of(), walls.nextGates(pos(50, 65)));
        assertEquals(List.of(INNER), walls.innerGates(pos(50, 65)));
        assertEquals(List.of(), walls.innerGates(pos(50, 55)));
        assertEquals(INNER, RaidMarch.nextInner(walls, approach -> false, approach -> true, INNER.point(), null)
                .forcing());
        assertEquals(HEART, RaidMarch.nextInner(walls, approach -> true, approach -> true, INNER.point(), null)
                .target());
    }

    /** The garrison comes together at the heart only in a village with an inner wall, closed or with openings. */
    @Test
    void anInnerWallCanBeClosedOrOpen() {
        assertFalse(ONE.hasInnerWall());
        assertTrue(TWO.hasInnerWall());
        assertTrue(new VillageWalls(HEART, List.of(NORTH, EAST, INNER), ONE.grounds()).hasInnerWall());
        assertFalse(new VillageWalls(HEART, List.of(NORTH, EAST)).hasInnerWall());
    }

    @Test
    void theOuterWallContainsThePositionsBetweenTheWalls() {
        assertTrue(TWO.isInOuterWall(pos(85, 52)));
        assertTrue(TWO.isInOuterWall(pos(55, 55)));
        assertFalse(TWO.isInOuterWall(pos(50, 25)));
        assertFalse(new VillageWalls(HEART, List.of()).isInOuterWall(HEART));
    }

    @Test
    void aRaiderBetweenTwoWallsIsLockedOut() {
        assertTrue(TWO.isLockedOut(pos(50, 10)));
        assertTrue(TWO.isLockedOut(pos(85, 50)));
        assertFalse(TWO.isLockedOut(pos(50, 52)));
        assertFalse(ONE.isLockedOut(pos(85, 50)));
        assertFalse(new VillageWalls(HEART, List.of(NORTH, EAST)).isLockedOut(pos(85, 50)));
        assertTrue(new VillageWalls(HEART, List.of(NORTH, EAST)).isLockedOut(pos(95, 50)));
    }

    /** The row in front of a gate is in the ground: the wall is 1 block farther in the direction of a gate. */
    @Test
    void theReachIsTheDistanceToTheOuterWall() {
        assertEquals(41, TWO.reach(0), 1);
        assertEquals(20, TWO.reach(Math.PI / 2), 1);
        assertEquals(41, TWO.reach(Math.PI), 1);
        assertEquals(0, new VillageWalls(HEART, List.of()).reach(0), 0);
    }

    /** The walls of a village with no free outline are squares: the nearest gate and the farthest gate. */
    @Test
    void theWallsOfAnotherVillageAreSquares() {
        VillageWalls walls = new VillageWalls(HEART, List.of(NORTH, EAST));

        assertTrue(walls.isInside(pos(69, 31)));
        assertFalse(walls.isInside(pos(50, 30)));
        assertFalse(walls.isOutside(pos(90, 50)));
        assertTrue(walls.isOutside(pos(91, 50)));
        assertEquals(List.of(NORTH, EAST), walls.nextGates(pos(85, 50)));
        assertEquals(40, walls.reach(0), 1.0E-9);
        assertEquals(40 * Math.sqrt(2), walls.reach(Math.PI / 4), 1.0E-9);
        assertFalse(new VillageWalls(HEART, List.of()).isInside(HEART));
        assertFalse(new VillageWalls(HEART, List.of()).isOutside(pos(0, 0)));
        assertEquals(19, VillageWalls.squareDistance(HEART, new BlockPos(43, 70, 69)));
    }
}
