package io.github.nicolasgoyon.folkhold.world.workshop;

import static org.junit.jupiter.api.Assertions.assertEquals;

import net.minecraft.core.BlockPos;
import org.junit.jupiter.api.Test;

class WorkshopGridTest {
    @Test
    void eachBlockOfAnAreaAndItsStreetIsInItsPlot() {
        for (int index = 0; index < 500; index++) {
            BlockPos corner = WorkshopGrid.corner(index, 0);
            int last = WorkshopGrid.AREA - 1;
            assertEquals(index, WorkshopGrid.indexAt(corner.getX(), corner.getZ() - WorkshopGrid.STREET));
            assertEquals(index, WorkshopGrid.indexAt(corner.getX(), corner.getZ()));
            assertEquals(index, WorkshopGrid.indexAt(corner.getX() + last, corner.getZ() + last));
        }
    }

    @Test
    void positionOutOfTheGridHasNoPlot() {
        assertEquals(-1, WorkshopGrid.indexAt(0, 0));
        assertEquals(-1, WorkshopGrid.indexAt(-1, 20));
        assertEquals(-1, WorkshopGrid.indexAt(WorkshopGrid.CELL * WorkshopGrid.COLUMNS, 20));
    }

    @Test
    void nextRowStartsAtTheFirstColumn() {
        assertEquals(16, WorkshopGrid.nextRow(0));
        assertEquals(16, WorkshopGrid.nextRow(15));
        assertEquals(32, WorkshopGrid.nextRow(16));
    }
}
