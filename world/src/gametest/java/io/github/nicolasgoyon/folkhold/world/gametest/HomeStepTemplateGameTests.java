package io.github.nicolasgoyon.folkhold.world.gametest;

import io.github.nicolasgoyon.folkhold.blocks.block.BuildingSignBlock;
import io.github.nicolasgoyon.folkhold.blocks.block.JobSignBlock;
import io.github.nicolasgoyon.folkhold.core.gametest.GameTest;
import io.github.nicolasgoyon.folkhold.core.gametest.GameTestHolder;
import io.github.nicolasgoyon.folkhold.world.FolkholdWorld;
import io.github.nicolasgoyon.folkhold.world.construction.ConstructionTargets;
import io.github.nicolasgoyon.folkhold.world.village.TemplateSigns;
import io.github.nicolasgoyon.folkhold.world.village.VillageGrowth;
import io.github.nicolasgoyon.folkhold.world.village.VillagePens;
import io.github.nicolasgoyon.folkhold.world.village.VillageReference;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Registry;
import net.minecraft.core.Vec3i;
import net.minecraft.core.registries.Registries;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.block.BedBlock;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.DoorBlock;
import net.minecraft.world.level.block.IronBarsBlock;
import net.minecraft.world.level.block.StairBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BedPart;
import net.minecraft.world.level.levelgen.structure.BoundingBox;
import net.minecraft.world.level.levelgen.structure.pools.StructurePoolElement;
import net.minecraft.world.level.levelgen.structure.pools.StructureTemplatePool;
import net.minecraft.world.level.levelgen.structure.templatesystem.JigsawReplacementProcessor;
import net.minecraft.world.level.levelgen.structure.templatesystem.StructurePlaceSettings;
import net.minecraft.world.level.levelgen.structure.templatesystem.StructureTemplate;
import net.minecraft.world.level.levelgen.structure.templatesystem.StructureTemplateManager;

/**
 * In-game tests for the pieces of the steps of the homes that grow in place ({@code village/job_<id>_step<step>},
 * written by {@code tools/structures/village.py}, see {@link VillageGrowth#HOME_STEPS}). The plan test of the pieces is
 * {@link VillageTemplateGameTests#eachVillagePlanHasNoWarning}.
 */
@GameTestHolder(FolkholdWorld.MOD_ID)
public final class HomeStepTemplateGameTests {
    /** The number of beds that each step adds to a home. */
    private static final int STEP_BEDS = 2;
    /**
     * The number of the homes that grow in place, by folder of the style: the 34 house-workshops and the cottages. The
     * maritime villages have the homes of the base style and the fishing hut.
     */
    static final Map<String, Integer> STEP_HOMES = Map.of("", 35, "maritime/", 36, "valeholm/", 36, "sunreach/", 36);

    /** The size of the floor and the origin of the pieces of the test of the pens. */
    private static final int PEN_FLOOR = 24;
    private static final BlockPos PEN_ORIGIN = new BlockPos(4, 1, 4);

    private HomeStepTemplateGameTests() {
    }

    /**
     * In each variant of each style, each piece of a step of a home keeps the ground floor of its step 1 piece: the
     * same plot (the same width and the same depth), the job sign, the house sign, the work blocks, the doors and the
     * beds at the same positions. Each step adds 2 beds, and each new storey has a window in its front wall. Each new
     * storey of a house-workshop has 1 job sign of its job and 1 work block or more. A worker can walk from the porch
     * to each work block and to each bed (see {@link TemplateReach#unreachable}). Each home with a piece of step 2 has
     * a piece of step 3.
     */
    @GameTest(template = "empty", timeoutTicks = 20, batch = "home_step_templates")
    public static void eachHomeStepKeepsTheGroundFloor(GameTestHelper helper) {
        ServerLevel level = helper.getLevel();
        StructureTemplateManager templates = level.getStructureManager();
        Registry<StructureTemplatePool> pools = level.registryAccess().lookupOrThrow(Registries.TEMPLATE_POOL);
        List<String> problems = new ArrayList<>();
        int pieces = 0;
        int expected = 0;
        for (String style : JobBuildingTemplateGameTests.STYLES) {
            for (String variant : JobBuildingTemplateGameTests.VARIANTS) {
                Identifier homes = id(style + variant + "homes");
                Map<Integer, List<Identifier>> steps = new HashMap<>();
                for (int step : VillageGrowth.HOME_STEPS) {
                    expected += STEP_HOMES.get(style);
                    List<Identifier> ids = new ArrayList<>();
                    for (String kind : VillageGrowth.STEP_KINDS) {
                        Identifier poolId = VillageGrowth.stepPool(homes, kind, step);
                        Optional<StructureTemplatePool> pool = pools.getOptional(poolId);
                        if (pool.isEmpty()) {
                            problems.add("no pool " + poolId);
                            continue;
                        }
                        for (StructurePoolElement element : pool.get().getShuffledTemplates(RandomSource.create(0L))) {
                            VillageReference.templateOf(level, element).ifPresent(ids::add);
                        }
                    }
                    steps.put(step, ids.stream().sorted().toList());
                    for (Identifier id : ids) {
                        pieces++;
                        checkStep(level, templates, id, step, problems);
                    }
                }
                List<String> second = homes(steps.getOrDefault(2, List.of()), 2);
                List<String> third = homes(steps.getOrDefault(3, List.of()), 3);
                if (!second.equals(third)) {
                    problems.add(style + variant + ": the homes of step 2 " + second + " and of step 3 " + third
                            + " must be the same");
                }
            }
        }
        helper.assertTrue(problems.isEmpty(), "Problems of the pieces of the steps of the homes: " + problems);
        helper.assertTrue(pieces == expected, "Expected " + expected + " pieces of steps: " + pieces);
        helper.succeed();
    }

    /**
     * The pen of the rancher and of the shepherd stays closed in each step, in each style: the pen has a hay block, and
     * no animal gets onto the stair in the yard or into the walkway of the villagers.
     */
    @GameTest(template = "arena_huge", timeoutTicks = 100, batch = "home_step_pens", skyAccess = true)
    public static void pensStayClosedInEachStep(GameTestHelper helper) {
        TestSupport.buildFloor(helper, PEN_FLOOR);
        ServerLevel level = helper.getLevel();
        BlockPos origin = helper.absolutePos(PEN_ORIGIN);
        StructurePlaceSettings settings = new StructurePlaceSettings()
                .addProcessor(JigsawReplacementProcessor.INSTANCE).setKnownShape(true);
        List<String> problems = new ArrayList<>();
        for (String style : JobBuildingTemplateGameTests.STYLES) {
            for (String job : List.of("rancher", "shepherd")) {
                for (int step : VillageGrowth.HOME_STEPS) {
                    Identifier id = id(style + "job_" + job + VillageGrowth.STEP_SUFFIX + step);
                    StructureTemplate template = level.getStructureManager().get(id).orElseThrow();
                    template.placeInWorld(level, origin, origin, settings, level.getRandom(), Block.UPDATE_CLIENTS);
                    BoundingBox box = template.getBoundingBox(settings, origin);
                    List<BlockPos> cells = BlockPos.betweenClosedStream(box)
                            .filter(pos -> level.getBlockState(pos).is(Blocks.HAY_BLOCK))
                            .map(BlockPos::immutable).toList()
                            .stream().map(pos -> VillagePens.find(level, pos)).filter(found -> !found.isEmpty())
                            .findFirst().orElse(List.of());
                    if (cells.isEmpty()) {
                        problems.add(id + " has no closed pen");
                    } else if (cells.stream().anyMatch(cell -> level.getBlockState(cell.below()).getBlock()
                            instanceof StairBlock)) {
                        problems.add(id + ": an animal gets onto the stair");
                    }
                    BlockPos.betweenClosedStream(box).forEach(pos -> level.setBlock(pos,
                            Blocks.AIR.defaultBlockState(), Block.UPDATE_CLIENTS));
                }
            }
        }
        helper.assertTrue(problems.isEmpty(), "Problems of the pens: " + problems);
        helper.succeed();
    }

    /** Checks the piece of a step against its step 1 piece: see {@link #eachHomeStepKeepsTheGroundFloor}. */
    private static void checkStep(ServerLevel level, StructureTemplateManager templates, Identifier id, int step,
            List<String> problems) {
        String path = id.getPath();
        String suffix = VillageGrowth.STEP_SUFFIX + step;
        if (!path.endsWith(suffix)) {
            problems.add(id + " must end with " + suffix);
            return;
        }
        Identifier firstId = Identifier.fromNamespaceAndPath(id.getNamespace(),
                path.substring(0, path.length() - suffix.length()));
        Optional<StructureTemplate> first = templates.get(firstId);
        Optional<StructureTemplate> grown = templates.get(id);
        if (first.isEmpty() || grown.isEmpty()) {
            problems.add("no template " + (first.isEmpty() ? firstId : id));
            return;
        }
        Vec3i size = first.get().getSize();
        Vec3i grownSize = grown.get().getSize();
        if (grownSize.getX() != size.getX() || grownSize.getZ() != size.getZ() || grownSize.getY() <= size.getY()) {
            problems.add(id + " must have the plot of " + firstId + " and more height: " + grownSize + ", " + size);
        }
        Map<BlockPos, BlockState> blocks = blocks(level, grown.get());
        for (Map.Entry<BlockPos, BlockState> block : blocks(level, first.get()).entrySet()) {
            BlockState state = block.getValue();
            boolean kept = state.getBlock() instanceof JobSignBlock || state.getBlock() instanceof BuildingSignBlock
                    || state.getBlock() instanceof DoorBlock || state.getBlock() instanceof BedBlock
                    || TemplateReach.isWorkBlock(state);
            if (kept && !state.equals(blocks.get(block.getKey()))) {
                problems.add(id + " must keep " + state + " at " + block.getKey().toShortString() + ": "
                        + blocks.get(block.getKey()));
            }
        }
        int floor = grownSize.getY() - size.getY();
        if (blocks.entrySet().stream().noneMatch(block -> block.getKey().getZ() == 1 && block.getKey().getY() > floor
                && block.getValue().getBlock() instanceof IronBarsBlock)) {
            problems.add(id + " has no window in the front wall of its new storey");
        }
        long expectedBeds = beds(blocks(level, first.get())) + (long) STEP_BEDS * (step - 1);
        if (beds(blocks) != expectedBeds) {
            problems.add(id + " has " + beds(blocks) + " beds, not " + expectedBeds);
        }
        List<String> firstJobs = TemplateSigns.of(firstId, first.get()).jobs();
        List<String> jobs = TemplateSigns.of(id, grown.get()).jobs();
        boolean workshop = id.getPath().contains("/job_") || firstJobs.size() == 1;
        if (!jobs.equals(workshop ? Collections.nCopies(step, firstJobs.get(0)) : List.of())) {
            problems.add(id + " must have the job signs of " + firstJobs + " on each storey: " + jobs);
        }
        long firstWork = blocks(level, first.get()).values().stream().filter(TemplateReach::isWorkBlock).count();
        long work = blocks.values().stream().filter(TemplateReach::isWorkBlock).count();
        if (work < firstWork + (workshop ? step - 1 : 0)) {
            problems.add(id + " has " + work + " work blocks, and " + firstId + " has " + firstWork);
        }
        List<String> unreached = TemplateReach.unreachable(level, grown.get());
        if (!unreached.isEmpty()) {
            problems.add(id + ": no walk from the porch to " + unreached);
        }
    }

    /** The number of beds of the blocks of a template. */
    private static long beds(Map<BlockPos, BlockState> blocks) {
        return blocks.values().stream().filter(state -> state.getBlock() instanceof BedBlock
                && state.getValue(BedBlock.PART) == BedPart.HEAD).count();
    }

    /** The blocks of a template by position, as the builders place them (see {@link ConstructionTargets}). */
    private static Map<BlockPos, BlockState> blocks(ServerLevel level, StructureTemplate template) {
        Map<BlockPos, BlockState> blocks = new HashMap<>();
        ConstructionTargets.templateBlocks(level, template).forEach(block -> blocks.put(block.pos(), block.state()));
        return blocks;
    }

    /** The homes of the pieces of a step: {@code job_<id>_step<step>} gives {@code job_<id>}. */
    private static List<String> homes(List<Identifier> ids, int step) {
        String suffix = VillageGrowth.STEP_SUFFIX + step;
        return ids.stream().map(Identifier::getPath)
                .map(path -> path.substring(path.lastIndexOf('/') + 1, path.length()
                        - suffix.length()))
                .sorted().toList();
    }

    private static Identifier id(String path) {
        return Identifier.fromNamespaceAndPath(FolkholdWorld.MOD_ID, "village/" + path);
    }
}
