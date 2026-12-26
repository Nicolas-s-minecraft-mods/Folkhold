package io.github.nicolasgoyon.folkhold.world.gametest;

import io.github.nicolasgoyon.folkhold.core.gametest.GameTest;
import io.github.nicolasgoyon.folkhold.core.gametest.GameTestHolder;
import io.github.nicolasgoyon.folkhold.core.sim.village.freeplan.Building;
import io.github.nicolasgoyon.folkhold.core.sim.village.freeplan.Catalogue;
import io.github.nicolasgoyon.folkhold.core.sim.village.freeplan.FreePlan;
import io.github.nicolasgoyon.folkhold.core.sim.village.freeplan.Plot;
import io.github.nicolasgoyon.folkhold.core.sim.village.freeplan.VillageLevel;
import io.github.nicolasgoyon.folkhold.world.FolkholdWorld;
import io.github.nicolasgoyon.folkhold.world.village.building.BuildingChecks;
import io.github.nicolasgoyon.folkhold.world.village.building.TemplateTags;
import io.github.nicolasgoyon.folkhold.world.village.structure.FreeBuildings;
import io.github.nicolasgoyon.folkhold.world.village.structure.VillageSiteGrid;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import net.minecraft.SharedConstants;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.Holder;
import net.minecraft.core.registries.Registries;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.block.BedBlock;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BedPart;
import net.minecraft.world.level.levelgen.structure.BoundingBox;
import net.minecraft.world.level.levelgen.structure.PoolElementStructurePiece;
import net.minecraft.world.level.levelgen.structure.pools.StructurePoolElement;
import net.minecraft.world.level.levelgen.structure.pools.StructureTemplatePool;
import net.minecraft.world.level.levelgen.structure.templatesystem.StructureProcessorList;
import net.minecraft.world.level.pathfinder.Path;

/**
 * In-game test of the buildings of a plan with a free outline (see {@link FreeBuildings}): a village on a steep hill,
 * with a home of 12 x 20 blocks. The test makes the hill far from the other tests.
 */
@GameTestHolder(FolkholdWorld.MOD_ID)
public final class FreeBuildingGameTests {
    /** The distance of the hill from the chunk (0, 0), in chunks. */
    private static final int DISTANCE = 930;
    private static final int SIZE = 112;
    /** The hill goes up 1 block for this number of blocks, with a flat band for the plaza. */
    private static final int SLOPE = 4;
    private static final int FLAT_START = 48;
    private static final int FLAT_END = 64;
    /** The large home. Its door is not in the middle of its side. */
    private static final int WIDTH = 12;
    private static final int DEPTH = 20;
    private static final int HEIGHT = 6;
    private static final int DOOR = 3;
    private static final Identifier LARGE = Identifier.fromNamespaceAndPath(FolkholdWorld.MOD_ID,
            "village/test/free_large_home");
    private static final Identifier HOME = Identifier.fromNamespaceAndPath(FolkholdWorld.MOD_ID,
            "village/house_cottage");

    private FreeBuildingGameTests() {
    }

    /**
     * Each building of the plan stands on its plot, and a villager has a path from the plaza to each bed, also in the home
     * of 12 x 20 blocks with a side door. No floor has air under it, and no ground next to a building is high above its
     * floor.
     */
    @GameTest(template = "empty", timeoutTicks = 100, batch = "free_buildings")
    public static void villagerWalksToEachBedOfAVillageOnASlope(GameTestHelper helper) {
        ServerLevel level = helper.getLevel();
        ChunkPos start = TestSupport.villageStart(DISTANCE, DISTANCE);
        VillageSiteGrid site = FreeSites.hill(level, start, SIZE, FreeBuildingGameTests::rise);
        FreePlan plan = FreePlan.of(site.grid(), new Catalogue(List.of(FreeSites.type("home", 9, 9, 2),
                FreeSites.type("large", WIDTH, DEPTH, 1)), "home"),
                new VillageLevel(Map.of("home", 8, "large", 2), 0.3, List.of(), 0, 0));
        level.getServer().getStructureManager().getOrCreate(LARGE).load(
                level.registryAccess().lookupOrThrow(Registries.BLOCK), largeHome());
        StructurePoolElement large = element(level, LARGE);
        StructurePoolElement home = element(level, HOME);
        FreeBuildings.Result village = FreeBuildings.of(level.getServer().getStructureManager(), site, plan,
                FreeSites.MATERIALS, building -> Optional.of(isLarge(building) ? large : home));
        helper.assertTrue(village.missing().isEmpty() && village.buildings().size() == plan.buildings().size()
                && plan.buildings().stream().filter(FreeBuildingGameTests::isLarge).count() == 2
                && plan.buildings().size() == 10, "Buildings: " + plan.buildings() + ", missing: " + village.missing());
        village.pieces().forEach(piece -> FreeSites.build(level, piece));

        List<String> problems = new ArrayList<>();
        int plaza = plan.ground().plaza().centerZ() * SIZE + plan.ground().plaza().centerX();
        BlockPos middle = FreeSites.feet(site, plaza, site.grid().height(plaza));
        int beds = 0;
        int highestBase = 0;
        for (int i = 0; i < village.buildings().size(); i++) {
            PoolElementStructurePiece piece = village.buildings().get(i);
            BoundingBox box = piece.getBoundingBox();
            Plot plot = plan.buildings().get(i).plot();
            BoundingBox ground = new BoundingBox(site.minX() + plot.x(), box.minY(), site.minZ() + plot.z(),
                    site.minX() + plot.x() + plot.sizeX() - 1, box.maxY(), site.minZ() + plot.z() + plot.sizeZ() - 1);
            if (!ground.isInside(box.minX(), box.minY(), box.minZ())
                    || !ground.isInside(box.maxX(), box.maxY(), box.maxZ())) {
                problems.add("a building out of its plot: " + box + ", plot " + ground);
            }
            for (BlockPos pos : BlockPos.betweenClosed(box.minX(), box.minY(), box.minZ(), box.maxX(), box.maxY(),
                    box.maxZ())) {
                BlockState state = level.getBlockState(pos);
                if (state.getBlock() instanceof BedBlock && state.getValue(BedBlock.PART) == BedPart.HEAD) {
                    beds++;
                    Path path = FreeSites.path(level, middle, pos.immutable());
                    if (path == null || !path.canReach()) {
                        problems.add("no path from the plaza at " + middle + " to the bed at " + pos.toShortString()
                                + " of " + piece.getElement() + " " + box);
                    }
                }
                if (pos.getY() == box.minY() && !state.getCollisionShape(level, pos).isEmpty()) {
                    int cell = (pos.getZ() - site.minZ()) * SIZE + pos.getX() - site.minX();
                    highestBase = Math.max(highestBase, pos.getY() - site.grid().height(cell));
                    for (int y = pos.getY() - 1; y >= site.grid().height(cell); y--) {
                        if (level.getBlockState(pos.atY(y)).isAir()) {
                            problems.add("air under the floor at " + pos.toShortString());
                        }
                    }
                }
            }
            checkGround(level, site, plan, box, piece.getGroundLevelDelta(), problems);
        }
        helper.assertTrue(beds >= 12 && highestBase >= 2, "Beds: " + beds + ", highest base: " + highestBase);
        helper.assertTrue(problems.isEmpty(), problems.size() + " problems of the buildings: "
                + problems.stream().limit(10).toList());
        helper.succeed();
    }

    /** The blocks of the hill next to a building are not high above its floor. A street can be higher. */
    private static void checkGround(ServerLevel level, VillageSiteGrid site, FreePlan plan, BoundingBox box, int floor,
            List<String> problems) {
        for (BlockPos pos : BlockPos.betweenClosed(box.minX() - 1, box.minY() + floor + 1, box.minZ() - 1,
                box.maxX() + 1, box.minY() + floor + 6, box.maxZ() + 1)) {
            BlockState state = level.getBlockState(pos);
            boolean near = pos.getX() < box.minX() || pos.getX() > box.maxX() || pos.getZ() < box.minZ()
                    || pos.getZ() > box.maxZ();
            int cell = (pos.getZ() - site.minZ()) * SIZE + pos.getX() - site.minX();
            if (near && plan.street(cell).isEmpty() && (state.is(Blocks.GRASS_BLOCK)
                    || state.is(Blocks.DIRT))) {
                problems.add("high ground next to a building at " + pos.toShortString());
            }
        }
    }

    private static int rise(int x) {
        return x < FLAT_START ? x / SLOPE
                : (FLAT_START + Math.max(0, x - FLAT_END)) / SLOPE;
    }

    private static boolean isLarge(Building building) {
        return building.plot().type().equals("large");
    }

    private static StructurePoolElement element(ServerLevel level, Identifier template) {
        Holder<StructureProcessorList> foundation = level.registryAccess().lookupOrThrow(Registries.PROCESSOR_LIST)
                .getOrThrow(ResourceKey.create(Registries.PROCESSOR_LIST,
                        Identifier.fromNamespaceAndPath(FolkholdWorld.MOD_ID, "village/foundation")));
        return StructurePoolElement.single(template.toString(), foundation)
                .apply(StructureTemplatePool.Projection.RIGID);
    }

    /** A box of planks with a porch of 1 block, a door and 4 beds at the back. */
    private static CompoundTag largeHome() {
        CompoundTag tag = TemplateTags.empty(WIDTH, HEIGHT, DEPTH,
                SharedConstants.getCurrentVersion().dataVersion().version());
        CompoundTag planks = TemplateTags.state("minecraft:oak_planks", Map.of());
        CompoundTag air = TemplateTags.state("minecraft:air", Map.of());
        for (BlockPos pos : BlockPos.betweenClosed(0, 0, 0, WIDTH - 1, HEIGHT - 1, DEPTH - 1)) {
            boolean wall = pos.getZ() == 1 || pos.getZ() == DEPTH - 1
                    || (pos.getZ() > 1 && (pos.getX() == 0 || pos.getX() == WIDTH - 1));
            boolean solid = pos.getY() == 0 || (pos.getZ() > 0 && (wall || pos.getY() == HEIGHT - 1));
            TemplateTags.setBlock(tag, pos.immutable(), solid ? planks : air, null);
        }
        for (String half : List.of("lower", "upper")) {
            TemplateTags.setBlock(tag, new BlockPos(DOOR, half.equals("lower") ? 1 : 2, 1),
                    TemplateTags.state("minecraft:oak_door", Map.of("facing", "south", "half", half, "hinge", "left",
                            "open", "false", "powered", "false")), null);
        }
        for (int x = 1; x < WIDTH - 1; x += 3) {
            for (String part : List.of("foot", "head")) {
                TemplateTags.setBlock(tag, new BlockPos(x, 1, part.equals("foot") ? DEPTH - 3 : DEPTH - 2),
                        TemplateTags.state("minecraft:red_bed", Map.of("facing", "south", "part", part, "occupied",
                                "false")), null);
            }
        }
        TemplateTags.addConnector(tag, new BlockPos(DOOR, 1, 0), Direction.NORTH,
                BuildingChecks.HOUSE_FRONT.toString());
        return tag;
    }
}
