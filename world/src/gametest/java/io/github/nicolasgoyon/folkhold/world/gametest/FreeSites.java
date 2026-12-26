package io.github.nicolasgoyon.folkhold.world.gametest;

import io.github.nicolasgoyon.folkhold.core.sim.village.freeplan.BuildingType;
import io.github.nicolasgoyon.folkhold.core.sim.village.freeplan.SiteGrid;
import io.github.nicolasgoyon.folkhold.world.FolkholdWorld;
import io.github.nicolasgoyon.folkhold.world.economy.Merchants;
import io.github.nicolasgoyon.folkhold.world.village.FolkNavigation;
import io.github.nicolasgoyon.folkhold.world.village.structure.FreeStreetPiece;
import io.github.nicolasgoyon.folkhold.world.village.structure.VillageSiteGrid;
import java.util.List;
import java.util.Optional;
import java.util.function.IntPredicate;
import java.util.function.IntUnaryOperator;
import java.util.stream.IntStream;
import javax.annotation.Nullable;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Holder;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.npc.villager.Villager;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.level.levelgen.structure.BoundingBox;
import net.minecraft.world.level.levelgen.structure.StructurePiece;
import net.minecraft.world.level.levelgen.structure.pools.StructurePoolElement;
import net.minecraft.world.level.levelgen.structure.pools.StructureTemplatePool;
import net.minecraft.world.level.levelgen.structure.templatesystem.StructureProcessorList;
import net.minecraft.world.level.pathfinder.Path;

/** The sites, the building types and the villagers of the tests of a plan with a free outline. */
final class FreeSites {
    static final FreeStreetPiece.Materials MATERIALS = new FreeStreetPiece.Materials(
            Blocks.COBBLESTONE_STAIRS.defaultBlockState(), Blocks.SPRUCE_FENCE.defaultBlockState(),
            Blocks.LANTERN.defaultBlockState());

    private static final int RIVER_DEPTH = 3;

    private FreeSites() {
    }

    /**
     * Makes a hill of dirt with a top of grass.
     *
     * @param level the level
     * @param start the chunk of the smallest X and Z
     * @param size  the number of blocks of a side
     * @param rise  the height of the hill above the ground for each X from the west side
     * @return the site
     */
    static VillageSiteGrid hill(ServerLevel level, ChunkPos start, int size, IntUnaryOperator rise) {
        return river(level, start, size, rise, x -> false);
    }

    /** Makes a hill (see {@link #hill}) with rivers from north to south: a river has water 3 blocks deep. */
    static VillageSiteGrid river(ServerLevel level, ChunkPos start, int size, IntUnaryOperator rise,
            IntPredicate river) {
        int minX = start.getMinBlockX();
        int minZ = start.getMinBlockZ();
        level.getChunk(start.x(), start.z());
        int base = level.getHeight(Heightmap.Types.WORLD_SURFACE, minX, minZ);
        int[] heights = IntStream.range(0, size * size).map(cell -> base + rise.applyAsInt(cell % size)).toArray();
        for (int cell = 0; cell < heights.length; cell++) {
            int x = minX + cell % size;
            int z = minZ + cell / size;
            for (int y = base; y < heights[cell]; y++) {
                Block block = river.test(cell % size) && y >= heights[cell] - RIVER_DEPTH ? Blocks.WATER
                        : y == heights[cell] - 1 ? Blocks.GRASS_BLOCK : Blocks.DIRT;
                level.setBlock(new BlockPos(x, y, z), block.defaultBlockState(), Block.UPDATE_CLIENTS);
            }
        }
        boolean[] water = new boolean[heights.length];
        for (int cell = 0; cell < water.length; cell++) {
            water[cell] = river.test(cell % size);
        }
        return new VillageSiteGrid(new SiteGrid(size, heights, water, new boolean[water.length]), minX, minZ);
    }

    /** A type of building near the plaza, with 2 beds. */
    static BuildingType type(String name, int width, int depth, int priority) {
        return new BuildingType(name, new BuildingType.Footprint(width, depth), Optional.empty(), priority, 3,
                BuildingType.Preference.PLAZA, BuildingType.Distances.FREE, BuildingType.Avoid.NONE, Optional.empty(),
                List.of(new BuildingType.Tier(2, 0)));
    }

    /** The element of a building file, with the foundation of the base style. */
    static StructurePoolElement element(ServerLevel level, Identifier template) {
        Holder<StructureProcessorList> foundation = level.registryAccess().lookupOrThrow(Registries.PROCESSOR_LIST)
                .getOrThrow(ResourceKey.create(Registries.PROCESSOR_LIST,
                        Identifier.fromNamespaceAndPath(FolkholdWorld.MOD_ID, "village/foundation")));
        return StructurePoolElement.single(template.toString(), foundation)
                .apply(StructureTemplatePool.Projection.RIGID);
    }

    /** Puts all the blocks of a piece in the level, chunk by chunk as the generation does. */
    static void build(ServerLevel level, StructurePiece piece) {
        BoundingBox box = piece.getBoundingBox();
        ChunkPos.rangeClosed(ChunkPos.containing(new BlockPos(box.minX(), 0, box.minZ())),
                ChunkPos.containing(new BlockPos(box.maxX(), 0, box.maxZ()))).forEach(chunk -> piece.postProcess(level,
                        level.structureManager(), level.getChunkSource().getGenerator(), level.getRandom(),
                        new BoundingBox(chunk.getMinBlockX(), level.getMinY(), chunk.getMinBlockZ(),
                                chunk.getMaxBlockX(), level.getMaxY(), chunk.getMaxBlockZ()), chunk, box.getCenter()));
    }

    /** The position of the feet on a cell with a height. */
    static BlockPos feet(VillageSiteGrid site, int cell, int height) {
        return new BlockPos(site.x(cell), height, site.z(cell));
    }

    /** The path of a villager of a faction village to a position, null for no path. */
    @Nullable
    static Path path(ServerLevel level, BlockPos feet, BlockPos target) {
        Villager villager = EntityType.VILLAGER.create(level, EntitySpawnReason.STRUCTURE);
        villager.setPos(feet.getX() + 0.5, feet.getY(), feet.getZ() + 0.5);
        villager.setOnGround(true);
        villager.getPersistentData().putLong(Merchants.VILLAGE_TAG, target.asLong());
        FolkNavigation.equip(villager);
        Path path = villager.getNavigation().createPath(target, 1);
        villager.discard();
        return path;
    }
}
