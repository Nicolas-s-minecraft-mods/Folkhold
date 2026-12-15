package io.github.nicolasgoyon.folkhold.world.gametest;

import io.github.nicolasgoyon.folkhold.world.FolkholdWorld;
import io.github.nicolasgoyon.folkhold.world.village.GroundTrapFill;
import io.github.nicolasgoyon.folkhold.world.village.GroundTraps;
import io.github.nicolasgoyon.folkhold.world.village.PieceShapes;
import io.github.nicolasgoyon.folkhold.world.village.WallZones;
import io.github.nicolasgoyon.folkhold.world.village.building.BuildingCatalogue;
import io.github.nicolasgoyon.folkhold.world.village.building.BuildingMeta;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.Vec3i;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.tags.FluidTags;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.Rotation;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.levelgen.structure.BoundingBox;
import net.minecraft.world.level.levelgen.structure.templatesystem.StructurePlaceSettings;
import net.minecraft.world.level.levelgen.structure.templatesystem.StructureTemplate;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

/**
 * In-game tests of the template rule of the fill of a new village (see {@link GroundTrapFill} and
 * {@link PieceShapes}): the fill reads the blocks of the templates. It changes the positions of a template box with no
 * block of the template, and it removes the water of the terrain from the box of a template with no water. It does not
 * change a block of a template.
 */
@GameTestHolder(FolkholdWorld.MOD_ID)
@PrefixGameTestTemplate(false)
public final class TemplateShapeFillGameTests {
    private static final int ARENA = 32;
    private static final int HUGE = 56;
    /** The ticks for the water to move: 5 ticks for each block, with a margin. */
    private static final int FLOW_TICKS = 160;

    /** The market of the Sunreach towns: an open square with a floor, stalls and no walls. */
    private static final ResourceLocation MARKET = ResourceLocation.fromNamespaceAndPath(FolkholdWorld.MOD_ID,
            "village/sunreach/market");
    /** The floor of the market (the bottom layer of its template) and the bed of the lake. */
    private static final int MARKET_FLOOR = 4;
    /** The origin of the market. */
    private static final BlockPos MARKET_ORIGIN = new BlockPos(10, MARKET_FLOOR, 10);
    /** The land west of the market: stone 1 block above the floor of the market. */
    private static final int LAND_MAX_X = 9;
    /** The heart of the market scene, on the land. */
    private static final BlockPos MARKET_HEART = new BlockPos(3, MARKET_FLOOR + 2, 3);

    /** The tower of the plains towns: its template has no block in the columns of its box next to its stair. */
    private static final ResourceLocation TOWER = ResourceLocation.fromNamespaceAndPath(FolkholdWorld.MOD_ID,
            "village/plains/tower");
    /** The top of the high ground of the tower scene. */
    private static final int HIGH = 8;
    /** The top of the low strip of the tower scene: 3 blocks below the high ground. */
    private static final int LOW = 5;
    /** The origin of the tower, at the level of the low strip. */
    private static final BlockPos TOWER_ORIGIN = new BlockPos(12, LOW, 26);
    /** The low strip: the columns of the tower box and 6 columns east of it. */
    private static final int STRIP_MAX_X = 22;
    /** The heart of the tower scene, on the high ground. */
    private static final BlockPos TOWER_HEART = new BlockPos(3, HIGH + 1, 3);

    /** The free columns around a catalogue building in the lake scene. */
    private static final int LAKE_MARGIN = 5;
    /** The origin of the catalogue buildings in the lake scene. */
    private static final BlockPos LAKE_ORIGIN = new BlockPos(LAKE_MARGIN + 1, 2, LAKE_MARGIN + 1);
    /** The folder of the catalogue buildings of the mod, in the ids of the building files. */
    private static final String CATALOGUE_FOLDER = "catalogue/";

    private TemplateShapeFillGameTests() {
    }

    /**
     * The market of a Sunreach town on the bank of a lake: its floor is 1 block below the surface of the lake, and the
     * lake flows over the floor. The template has no water. The fill makes the market dry, and the lake gets a bank
     * next to it. After the fill and after the water moves, the box of the market has no water, the area has no
     * current in the box, and each block of the market is the block of the template.
     */
    @GameTest(template = "arena_large", timeoutTicks = 2 * FLOW_TICKS + 40, batch = "template_shape_fill_market",
            skyAccess = true)
    public static void marketOnALakeBecomesDry(GameTestHelper helper) {
        ServerLevel level = helper.getLevel();
        TestSupport.buildFloor(helper, ARENA);
        clearAtEnd(helper, ARENA, MARKET_FLOOR + 8);
        for (int x = 0; x < ARENA; x++) {
            for (int z = 0; z < ARENA; z++) {
                for (int y = 1; y <= MARKET_FLOOR; y++) {
                    setQuietly(helper, new BlockPos(x, y, z), Blocks.STONE.defaultBlockState());
                }
                setQuietly(helper, new BlockPos(x, MARKET_FLOOR + 1, z), x <= LAND_MAX_X
                        ? Blocks.STONE.defaultBlockState() : Blocks.WATER.defaultBlockState());
            }
        }
        StructureTemplate template = level.getStructureManager().get(MARKET).orElseThrow();
        StructurePlaceSettings settings = new StructurePlaceSettings();
        BlockPos origin = helper.absolutePos(MARKET_ORIGIN);
        template.placeInWorld(level, origin, origin, settings, level.getRandom(), Block.UPDATE_CLIENTS);
        BoundingBox box = template.getBoundingBox(settings, origin);
        PieceShapes shapes = PieceShapes.of(template, settings, origin);
        startWater(helper, ARENA, MARKET_FLOOR + 1);
        Map<BlockPos, BlockState> before = new HashMap<>();
        helper.startSequence().thenExecuteAfter(FLOW_TICKS, () -> {
            helper.assertTrue(water(level, box) > 0, "The lake must flow over the floor of the market");
            BlockPos.betweenClosedStream(box).forEach(pos -> before.put(pos.immutable(), level.getBlockState(pos)));
            GroundTrapFill.Report report = GroundTrapFill.fill(level, helper.absolutePos(MARKET_HEART),
                    area(helper, ARENA), WallZones.NONE, pos -> false, shapes, true, Optional.empty(), true, true);
            FolkholdWorld.LOGGER.info("Template rule fill of the market scene: {}", report);
            startWater(helper, ARENA, MARKET_FLOOR + 1);
        }).thenExecuteAfter(FLOW_TICKS, () -> {
            helper.assertTrue(water(level, box) == 0, "The box of the market must have no water after the fill: "
                    + water(level, box) + " blocks");
            GroundTraps.Result after = GroundTraps.find(level, helper.absolutePos(MARKET_HEART), area(helper, ARENA),
                    WallZones.NONE, pos -> false);
            List<BlockPos> inBox = after.currents().stream().filter(box::isInside).toList();
            helper.assertTrue(inBox.isEmpty(), "No current must stay in the box of the market: " + inBox);
            List<String> changed = changedBlocks(level, before);
            helper.assertTrue(changed.isEmpty(), "The fill must not change a block of the market: " + changed);
        }).thenSucceed();
    }

    /**
     * A tower stands in a low strip, 3 blocks below the high ground, as the tower of the town A of the second sleep
     * survey. The template has no block in the columns of its box next to its stair: the low strip goes on there. A
     * villager that goes down into the strip cannot get out. The fill puts covers at the level of the high ground, also
     * in the columns of the tower box with no block of the template. A position next to a block of the stair that is
     * not a wall block keeps its terrain: the foot of the stair stays free. After the fill, no trap cell stays in a
     * column of the box where a cover can go, and each block of the tower is the block of the template.
     */
    @GameTest(template = "arena_large", timeoutTicks = 20, batch = "template_shape_fill_tower", skyAccess = true)
    public static void lowStripNextToATowerGetsCovers(GameTestHelper helper) {
        ServerLevel level = helper.getLevel();
        TestSupport.buildFloor(helper, ARENA);
        clearAtEnd(helper, ARENA, HIGH + 16);
        StructureTemplate template = level.getStructureManager().get(TOWER).orElseThrow();
        StructurePlaceSettings settings = new StructurePlaceSettings().setRotation(Rotation.COUNTERCLOCKWISE_90);
        BlockPos origin = helper.absolutePos(TOWER_ORIGIN);
        BoundingBox box = template.getBoundingBox(settings, origin);
        BlockPos corner = helper.absolutePos(BlockPos.ZERO);
        for (int x = 0; x < ARENA; x++) {
            for (int z = 0; z < ARENA; z++) {
                int ax = corner.getX() + x;
                int az = corner.getZ() + z;
                boolean strip = ax >= box.minX() && x <= STRIP_MAX_X && az >= box.minZ() && az <= box.maxZ();
                for (int y = 1; y <= HIGH; y++) {
                    setQuietly(helper, new BlockPos(x, y, z), strip && y > LOW ? Blocks.AIR.defaultBlockState()
                            : Blocks.STONE.defaultBlockState());
                }
            }
        }
        template.placeInWorld(level, origin, origin, settings, level.getRandom(), Block.UPDATE_CLIENTS);
        PieceShapes shapes = PieceShapes.of(template, settings, origin);
        BlockPos heart = helper.absolutePos(TOWER_HEART);
        GroundTraps.Result first = GroundTraps.find(level, heart, area(helper, ARENA), WallZones.NONE, pos -> false);
        List<BlockPos> open = coverable(first, box, shapes);
        helper.assertTrue(!open.isEmpty(), "The scene must have trap cells in the columns of the tower box with no "
                + "block of the template: " + first.traps());
        Map<BlockPos, BlockState> before = new HashMap<>();
        BlockPos.betweenClosedStream(box).forEach(pos -> before.put(pos.immutable(), level.getBlockState(pos)));
        GroundTrapFill.Report report = GroundTrapFill.fill(level, heart, area(helper, ARENA), WallZones.NONE,
                pos -> false, shapes, true, Optional.empty(), true, true);
        FolkholdWorld.LOGGER.info("Template rule fill of the tower scene: {}", report);
        GroundTraps.Result after = GroundTraps.find(level, heart, area(helper, ARENA), WallZones.NONE, pos -> false);
        List<BlockPos> left = coverable(after, box, shapes);
        helper.assertTrue(left.isEmpty(), "No trap cell must stay in a column of the tower box where a cover can go: "
                + left + ", " + report);
        List<String> changed = new ArrayList<>();
        for (Map.Entry<BlockPos, BlockState> entry : before.entrySet()) {
            BlockPos pos = entry.getKey();
            if (shapes.keeps(pos) && level.getBlockState(pos) != entry.getValue()) {
                changed.add(pos.subtract(origin) + " " + entry.getValue() + " -> " + level.getBlockState(pos));
            }
        }
        helper.assertTrue(changed.isEmpty(), "The fill must not change a kept position of the tower box: " + changed);
        helper.succeed();
    }

    /**
     * Each catalogue building of the mod (the base template of each building file in the folder {@code catalogue/})
     * stands in a lake with its surface 1 block above the bottom layer of the template. The lake flows into the
     * building at this layer. After the fill, each block of the template is the block of the template. A villager can
     * still walk out of each place of the building and get to each work block and
     * to each bed (see {@link TemplateExits#traps} and {@link TemplateReach#unreachable}). The check reads the building
     * with 1 column of the lake around it: there the water is air, and a bank of the fill is a block.
     */
    @GameTest(template = "arena_huge", timeoutTicks = 40, batch = "template_shape_fill_catalogue", skyAccess = true)
    public static void catalogueBuildingsKeepTheirWaysOutInALake(GameTestHelper helper) {
        ServerLevel level = helper.getLevel();
        TestSupport.buildFloor(helper, HUGE);
        List<BuildingMeta> buildings = BuildingCatalogue.all().values().stream()
                .filter(meta -> meta.id().getNamespace().equals(FolkholdWorld.MOD_ID)
                        && meta.id().getPath().startsWith(CATALOGUE_FOLDER))
                .sorted((a, b) -> a.id().compareTo(b.id())).toList();
        List<String> problems = new ArrayList<>();
        int checked = 0;
        int dried = 0;
        for (BuildingMeta meta : buildings) {
            Optional<StructureTemplate> found = level.getStructureManager().get(meta.structure());
            if (found.isEmpty()) {
                problems.add("no template " + meta.structure());
                continue;
            }
            StructureTemplate template = found.get();
            Vec3i size = template.getSize();
            if (size.getX() + 2 * LAKE_MARGIN + 2 > HUGE || size.getZ() + 2 * LAKE_MARGIN + 2 > HUGE) {
                problems.add("too large for the scene " + meta.structure());
                continue;
            }
            checked++;
            Set<BlockPos> flooded = lakeScene(helper, template);
            dried += flooded.isEmpty() ? 0 : 1;
            check(helper, meta.structure(), template, flooded, problems);
            clear(helper, size);
        }
        FolkholdWorld.LOGGER.info("Template rule fill of the catalogue in a lake: {} buildings, {} with water in them",
                checked, dried);
        helper.assertTrue(checked > 0 && dried > 0, "The test must check catalogue buildings with water in them: "
                + checked + ", " + dried);
        helper.assertTrue(problems.isEmpty(), problems.size() + " problems of the catalogue buildings in a lake: "
                + problems.subList(0, Math.min(8, problems.size())));
        helper.succeed();
    }

    /**
     * Builds the lake scene of a catalogue building: stone up to the bottom layer of the template, water sources 1
     * block above it, the template, and the water of the lake in each free position of the template at this layer that
     * the lake gets to.
     *
     * @return the positions of the water of the lake in the template
     */
    private static Set<BlockPos> lakeScene(GameTestHelper helper, StructureTemplate template) {
        ServerLevel level = helper.getLevel();
        Vec3i size = template.getSize();
        int floor = LAKE_ORIGIN.getY();
        for (int x = 0; x < size.getX() + 2 * LAKE_MARGIN + 2; x++) {
            for (int z = 0; z < size.getZ() + 2 * LAKE_MARGIN + 2; z++) {
                for (int y = 1; y <= floor; y++) {
                    setQuietly(helper, new BlockPos(x, y, z), Blocks.STONE.defaultBlockState());
                }
                setQuietly(helper, new BlockPos(x, floor + 1, z), Blocks.WATER.defaultBlockState());
            }
        }
        // The heart stands on a small island of stone at a corner of the scene.
        for (int x = 0; x < 3; x++) {
            for (int z = 0; z < 3; z++) {
                setQuietly(helper, new BlockPos(x, floor + 1, z), Blocks.STONE.defaultBlockState());
            }
        }
        BlockPos origin = helper.absolutePos(LAKE_ORIGIN);
        StructurePlaceSettings settings = new StructurePlaceSettings();
        template.placeInWorld(level, origin, origin, settings, level.getRandom(), Block.UPDATE_CLIENTS);
        BoundingBox box = template.getBoundingBox(settings, origin);
        int y = origin.getY() + 1;
        ArrayDeque<BlockPos> queue = new ArrayDeque<>();
        Set<BlockPos> seen = new HashSet<>();
        for (int x = box.minX(); x <= box.maxX(); x++) {
            for (int z = box.minZ(); z <= box.maxZ(); z++) {
                if (x == box.minX() || x == box.maxX() || z == box.minZ() || z == box.maxZ()) {
                    BlockPos pos = new BlockPos(x, y, z);
                    seen.add(pos);
                    queue.add(pos);
                }
            }
        }
        Set<BlockPos> flooded = new HashSet<>();
        while (!queue.isEmpty()) {
            BlockPos pos = queue.poll();
            if (!level.getBlockState(pos).isAir()) {
                continue;
            }
            level.setBlock(pos, Blocks.WATER.defaultBlockState(), Block.UPDATE_CLIENTS);
            flooded.add(pos);
            for (Direction direction : Direction.Plane.HORIZONTAL) {
                BlockPos next = pos.relative(direction);
                if (box.isInside(next) && seen.add(next)) {
                    queue.add(next);
                }
            }
        }
        return flooded;
    }

    /** Fills the lake scene of a catalogue building, and checks the building after the fill. */
    private static void check(GameTestHelper helper, ResourceLocation id, StructureTemplate template,
            Set<BlockPos> flooded, List<String> problems) {
        ServerLevel level = helper.getLevel();
        Vec3i size = template.getSize();
        BlockPos origin = helper.absolutePos(LAKE_ORIGIN);
        StructurePlaceSettings settings = new StructurePlaceSettings();
        BoundingBox box = template.getBoundingBox(settings, origin);
        Map<BlockPos, BlockState> before = new HashMap<>();
        BlockPos.betweenClosedStream(box).forEach(pos -> before.put(pos.immutable(), level.getBlockState(pos)));
        Set<BlockPos> own = new HashSet<>();
        before.forEach((pos, state) -> {
            if (!state.getFluidState().isEmpty() && !flooded.contains(pos)) {
                own.add(pos);
            }
        });
        BlockPos corner = helper.absolutePos(BlockPos.ZERO);
        int maxX = corner.getX() + size.getX() + 2 * LAKE_MARGIN + 2;
        int maxZ = corner.getZ() + size.getZ() + 2 * LAKE_MARGIN + 2;
        GroundTraps.Area area = (x, z) -> x >= corner.getX() && x < maxX && z >= corner.getZ() && z < maxZ;
        GroundTrapFill.fill(level, helper.absolutePos(new BlockPos(1, LAKE_ORIGIN.getY() + 2, 1)), area,
                WallZones.NONE, pos -> false, PieceShapes.of(template, settings, origin), true, Optional.empty(), true,
                true);
        List<String> changed = changedBlocks(level, before);
        if (!changed.isEmpty()) {
            problems.add(id + ": changed blocks " + changed.subList(0, Math.min(4, changed.size())));
        }
        // The lake becomes air for the check of the walk: a bank of the fill stays a block, and the water of the
        // template stays.
        BlockPos min = origin.offset(-1, 0, -1);
        Vec3i read = new Vec3i(size.getX() + 2, size.getY(), size.getZ() + 2);
        BlockPos.betweenClosedStream(min, min.offset(read).offset(-1, -1, -1)).forEach(pos -> {
            if (level.getFluidState(pos).is(FluidTags.WATER) && !own.contains(pos)
                    && level.getBlockState(pos).getBlock() == Blocks.WATER) {
                level.setBlock(pos, Blocks.AIR.defaultBlockState(), Block.UPDATE_CLIENTS);
            }
        });
        StructureTemplate placed = new StructureTemplate();
        placed.fillFromWorld(level, min, read, false, null);
        List<String> traps = TemplateExits.traps(level, placed);
        if (!traps.isEmpty() && TemplateExits.traps(level, template).isEmpty()) {
            problems.add(id + ": no walk out of " + traps.subList(0, Math.min(4, traps.size())));
        }
        List<String> unreachable = TemplateReach.unreachable(level, placed);
        if (!unreachable.isEmpty() && TemplateReach.unreachable(level, template).isEmpty()) {
            problems.add(id + ": cannot reach " + unreachable.subList(0, Math.min(4, unreachable.size())));
        }
    }

    /** Removes the lake scene of a catalogue building. */
    private static void clear(GameTestHelper helper, Vec3i size) {
        BlockPos first = helper.absolutePos(new BlockPos(0, 1, 0));
        BlockPos last = helper.absolutePos(new BlockPos(size.getX() + 2 * LAKE_MARGIN + 1, LAKE_ORIGIN.getY()
                + size.getY() + 1, size.getZ() + 2 * LAKE_MARGIN + 1));
        BlockPos.betweenClosedStream(first, last).forEach(pos -> helper.getLevel().setBlock(pos,
                Blocks.AIR.defaultBlockState(), Block.UPDATE_CLIENTS | Block.UPDATE_SUPPRESS_DROPS));
    }

    /**
     * The trap cells in the box of a template, in a column where a cover at the level of the high ground can go: the
     * shapes do not keep the position of the cover.
     */
    private static List<BlockPos> coverable(GroundTraps.Result result, BoundingBox box, PieceShapes shapes) {
        List<BlockPos> cells = new ArrayList<>();
        for (long key : result.cells().keySet()) {
            BlockPos cell = BlockPos.of(key);
            BlockPos cover = new BlockPos(cell.getX(), box.minY() + HIGH - LOW, cell.getZ());
            if (box.isInside(cell) && !shapes.keeps(cover)) {
                cells.add(cell);
            }
        }
        return cells;
    }

    /** The positions of a box with a block that is not the block before the fill, except water that became air. */
    private static List<String> changedBlocks(ServerLevel level, Map<BlockPos, BlockState> before) {
        List<String> changed = new ArrayList<>();
        for (Map.Entry<BlockPos, BlockState> entry : before.entrySet()) {
            BlockState now = level.getBlockState(entry.getKey());
            BlockState old = entry.getValue();
            boolean dried = old.getFluidState().is(FluidTags.WATER) && now.getFluidState().isEmpty()
                    && (now.isAir() || now.getBlock() == old.getBlock());
            if (now.getBlock() != old.getBlock() && !dried) {
                changed.add(entry.getKey() + " " + old + " -> " + now);
            }
        }
        return changed;
    }

    /** The number of blocks of water in a box. */
    private static int water(ServerLevel level, BoundingBox box) {
        return (int) BlockPos.betweenClosedStream(box).filter(pos -> level.getFluidState(pos).is(FluidTags.WATER))
                .count();
    }

    /** Lets each block of water of a layer of the scene move. */
    private static void startWater(GameTestHelper helper, int size, int y) {
        for (int x = 0; x < size; x++) {
            for (int z = 0; z < size; z++) {
                BlockPos pos = helper.absolutePos(new BlockPos(x, y, z));
                BlockState state = helper.getLevel().getBlockState(pos);
                if (state.getFluidState().is(FluidTags.WATER)) {
                    helper.getLevel().scheduleTick(pos, state.getFluidState().getType(), 1);
                }
            }
        }
    }

    private static GroundTraps.Area area(GameTestHelper helper, int size) {
        BlockPos corner = helper.absolutePos(BlockPos.ZERO);
        return (x, z) -> x >= corner.getX() && x < corner.getX() + size && z >= corner.getZ()
                && z < corner.getZ() + size;
    }

    /** Removes the blocks of the scene at the end of the test. */
    private static void clearAtEnd(GameTestHelper helper, int size, int top) {
        TestSupport.atTestEnd(helper, () -> {
            BlockPos first = helper.absolutePos(new BlockPos(0, 1, 0));
            BlockPos last = helper.absolutePos(new BlockPos(size - 1, top, size - 1));
            BlockPos.betweenClosedStream(first, last).forEach(pos -> helper.getLevel().setBlock(pos,
                    Blocks.AIR.defaultBlockState(), Block.UPDATE_CLIENTS | Block.UPDATE_SUPPRESS_DROPS));
        });
    }

    /** Sets a block with no update of the blocks next to it: the water does not move before the test lets it. */
    private static void setQuietly(GameTestHelper helper, BlockPos pos, BlockState state) {
        helper.getLevel().setBlock(helper.absolutePos(pos), state, Block.UPDATE_CLIENTS);
    }
}
