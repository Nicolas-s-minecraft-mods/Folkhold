package io.github.nicolasgoyon.folkhold.world.command;

import com.mojang.logging.LogUtils;
import io.github.nicolasgoyon.folkhold.world.block.VillageHeartBlockEntity;
import io.github.nicolasgoyon.folkhold.world.village.GroundTrapFill;
import io.github.nicolasgoyon.folkhold.world.village.GroundTraps;
import io.github.nicolasgoyon.folkhold.world.village.VillageReference;
import io.github.nicolasgoyon.folkhold.world.village.WallZones;
import it.unimi.dsi.fastutil.longs.LongSets;
import java.util.Optional;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.levelgen.structure.BoundingBox;
import org.slf4j.Logger;

/**
 * The check of the ground traps of a village for the command {@code /folkhold debug traps} (see {@link GroundTraps}).
 * The check is the check of the fill of the ground traps (see {@link GroundTrapFill#check}): the same area inside the
 * outer wall, and the same gates. A heart with no village structure gets the area inside the outer wall of its scan
 * area. The check writes one log line for each group of trap cells, and one log line with the currents and the leaks
 * of water.
 */
final class DebugTraps {
    private static final Logger LOGGER = LogUtils.getLogger();

    private DebugTraps() {
    }

    /**
     * Checks the village of a heart.
     *
     * @param level the level
     * @param heart the position of the heart
     * @return the result, or empty with no heart at the position
     */
    static Optional<GroundTraps.Result> check(ServerLevel level, BlockPos heart) {
        if (!(level.getBlockEntity(heart) instanceof VillageHeartBlockEntity entity)) {
            return Optional.empty();
        }
        Optional<VillageReference> reference = entity.repairReference(level);
        long start = System.nanoTime();
        GroundTraps.Result result;
        if (reference.isPresent()) {
            result = GroundTrapFill.check(level, heart, reference.get());
        } else {
            WallZones zones = entity.wallZones(level);
            result = GroundTraps.find(level, heart, GroundTraps.insideOuterWall(zones, LongSets.EMPTY_SET, heart,
                    entity.scanArea(level)), zones, GroundTraps.villageGates(level));
        }
        long millis = (System.nanoTime() - start) / 1_000_000L;
        LOGGER.info("Ground traps of the village at {}: {} trap cells in {} groups, {} cells reached, {} plaza cells, "
                + "{} ms", heart.toShortString(), result.trapCells(), result.traps().size(), result.reached(),
                result.plaza(), millis);
        LOGGER.info("Water of the village at {}: {} currents, {} leaks, first currents {}, first leaks {}",
                heart.toShortString(), result.currents().size(), result.leaks().size(),
                result.currents().stream().limit(8).map(BlockPos::toShortString).toList(),
                result.leaks().stream().limit(8).map(BlockPos::toShortString).toList());
        for (GroundTraps.Trap trap : result.traps()) {
            BoundingBox trapBox = trap.box();
            LOGGER.info("Ground trap at {}: {} cells, {} in water, box {} {} {} to {} {} {}",
                    trap.sample().toShortString(), trap.cells(), trap.water(), trapBox.minX(), trapBox.minY(),
                    trapBox.minZ(), trapBox.maxX(), trapBox.maxY(), trapBox.maxZ());
        }
        return Optional.of(result);
    }
}
