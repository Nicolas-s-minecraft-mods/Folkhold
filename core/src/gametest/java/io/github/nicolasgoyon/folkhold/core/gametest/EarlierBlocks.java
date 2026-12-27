package io.github.nicolasgoyon.folkhold.core.gametest;

import java.util.ArrayList;
import java.util.Collection;
import java.util.Collections;
import java.util.List;
import java.util.Set;
import java.util.WeakHashMap;
import java.util.function.Predicate;
import net.minecraft.core.BlockPos;
import net.minecraft.core.SectionPos;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.gametest.framework.GameTestInfo;
import net.minecraft.gametest.framework.GameTestTicker;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraft.world.level.levelgen.structure.BoundingBox;
import net.minecraft.world.phys.AABB;
import net.neoforged.fml.util.ObfuscationReflectionHelper;

/**
 * Removes the blocks of the earlier batches around the tests of a batch. All the batches use the same area of the
 * level, and the framework removes only the blocks in the structure of the next test. A block that stays (for example
 * a bed or a village heart next to the structure) can change the result of a later test. Thus the result of a test
 * does not depend on the batches before it.
 */
final class EarlierBlocks {
    /** The blocks this far from the structures of a batch go away: more than the radius of a village scan. */
    static final int DISTANCE = 64;
    /** The framework puts 5 blocks between two structures: the margins of two structures do not touch. */
    private static final int MARGIN = 2;
    private static final int FLAGS = Block.UPDATE_CLIENTS | Block.UPDATE_KNOWN_SHAPE | Block.UPDATE_SUPPRESS_DROPS
            | Block.UPDATE_SKIP_BLOCK_ENTITY_SIDEEFFECTS;
    /** The tests of the batches with a clean area. */
    private static final Set<GameTestInfo> CLEAN = Collections.newSetFromMap(new WeakHashMap<>());

    private EarlierBlocks() {
    }

    /**
     * Removes the blocks above the flat ground around the tests of a batch. Only the first test of a batch that
     * starts does this, before a test of the batch places a block.
     */
    static void clear(GameTestHelper helper) {
        if (CLEAN.contains(helper.testInfo)) {
            return;
        }
        List<BoundingBox> structures = new ArrayList<>();
        Collection<GameTestInfo> running = ObfuscationReflectionHelper.getPrivateValue(GameTestTicker.class,
                GameTestTicker.SINGLETON, "testInfos");
        for (GameTestInfo test : running) {
            if (!test.isDone()) {
                structures.add(box(test.getStructureBounds()));
                CLEAN.add(test);
            }
        }
        CLEAN.add(helper.testInfo);
        structures.add(box(helper.getBounds()));
        BoundingBox all = BoundingBox.encapsulatingBoxes(structures).orElseThrow();
        ServerLevel level = helper.getLevel();
        // The structure of a test is 2 blocks above the flat ground.
        BoundingBox area = new BoundingBox(all.minX() - DISTANCE, all.minY() + MARGIN - 2, all.minZ() - DISTANCE,
                all.maxX() + DISTANCE, level.getMaxY(), all.maxZ() + DISTANCE);
        for (int x = SectionPos.blockToSectionCoord(area.minX()); x <= SectionPos.blockToSectionCoord(area.maxX());
                x++) {
            for (int z = SectionPos.blockToSectionCoord(area.minZ());
                    z <= SectionPos.blockToSectionCoord(area.maxZ()); z++) {
                clear(level, level.getChunk(x, z), area, structures);
            }
        }
    }

    private static void clear(ServerLevel level, LevelChunk chunk, BoundingBox area, List<BoundingBox> structures) {
        BlockState air = Blocks.AIR.defaultBlockState();
        Predicate<BlockPos> inStructure = pos -> structures.stream().anyMatch(box -> box.isInside(pos));
        int minX = chunk.getPos().getMinBlockX();
        int minZ = chunk.getPos().getMinBlockZ();
        for (int section = chunk.getSectionIndex(area.minY()); section < chunk.getSectionsCount(); section++) {
            if (chunk.getSection(section).hasOnlyAir()) {
                continue;
            }
            int minY = SectionPos.sectionToBlockCoord(chunk.getSectionYFromSectionIndex(section));
            for (BlockPos pos : BlockPos.betweenClosed(Math.max(minX, area.minX()), Math.max(minY, area.minY()),
                    Math.max(minZ, area.minZ()), Math.min(minX + 15, area.maxX()), minY + 15,
                    Math.min(minZ + 15, area.maxZ()))) {
                if (!chunk.getBlockState(pos).isAir() && !inStructure.test(pos)) {
                    level.setBlock(pos, air, FLAGS);
                }
            }
        }
    }

    /** The box of a structure with its barriers and its margin. */
    private static BoundingBox box(AABB bounds) {
        return new BoundingBox((int) Math.floor(bounds.minX) - MARGIN, (int) Math.floor(bounds.minY) - MARGIN,
                (int) Math.floor(bounds.minZ) - MARGIN, (int) Math.ceil(bounds.maxX) - 1 + MARGIN,
                (int) Math.ceil(bounds.maxY) - 1 + MARGIN, (int) Math.ceil(bounds.maxZ) - 1 + MARGIN);
    }
}
