package io.github.nicolasgoyon.folkhold.world.gametest;

import io.github.nicolasgoyon.folkhold.core.gametest.GameTest;
import io.github.nicolasgoyon.folkhold.core.gametest.GameTestHolder;
import io.github.nicolasgoyon.folkhold.world.FolkholdWorld;
import io.github.nicolasgoyon.folkhold.world.construction.ConstructionTargets;
import io.github.nicolasgoyon.folkhold.world.village.TemplateSigns;
import io.github.nicolasgoyon.folkhold.world.village.building.BuildingCatalogue;
import io.github.nicolasgoyon.folkhold.world.village.building.BuildingMeta;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.GlobalPos;
import net.minecraft.core.Vec3i;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.tags.BlockTags;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.ai.memory.MemoryModuleType;
import net.minecraft.world.entity.npc.villager.Villager;
import net.minecraft.world.level.block.BedBlock;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BedPart;
import net.minecraft.world.level.levelgen.structure.templatesystem.JigsawReplacementProcessor;
import net.minecraft.world.level.levelgen.structure.templatesystem.StructurePlaceSettings;
import net.minecraft.world.level.levelgen.structure.templatesystem.StructureTemplate;

/**
 * In-game tests for the homes with a cellar (the field {@code cellar} of the building files, written by
 * {@code tools/structures/cellars.py}). {@link BuildingCatalogueGameTests} checks the walk to the beds and the traps of
 * these pieces, and {@link PlanBedsGameTests} their places in the plan.
 */
@GameTestHolder(FolkholdWorld.MOD_ID)
public final class CellarTemplateGameTests {
    private static final Identifier HUT = Identifier.fromNamespaceAndPath(FolkholdWorld.MOD_ID,
            "catalogue/valeholm/home/hut_turf_cellar");
    /** The number of beds of a cellar. */
    private static final int CELLAR_BEDS = 2;
    /** The size of the ground of the sleep test, and the origin of the home in it. */
    private static final int GROUND = 16;
    private static final BlockPos ORIGIN = new BlockPos(4, 0, 4);
    /** The time for the villager to walk from the street to its bed, in ticks. */
    private static final int SLEEP_TICKS = 1200;
    private static final long NIGHT = 14000L;

    private CellarTemplateGameTests() {
    }

    /**
     * In each biome variant, the piece with a cellar has the blocks of its home at the same positions above the
     * cellar, but not in the hole of the stair in the ground floor. The cellar adds 2 beds. Each free position of the
     * cellar has a block of the piece on its 4 sides and below it: no soil and no water comes in.
     */
    @GameTest(template = "empty", timeoutTicks = 20, batch = "cellar_templates")
    public static void eachCellarKeepsItsHomeAndHasWalls(GameTestHelper helper) {
        ServerLevel level = helper.getLevel();
        Map<Identifier, BuildingMeta> all = BuildingCatalogue.packs();
        List<String> problems = new ArrayList<>();
        int checked = 0;
        for (BuildingMeta home : all.values()) {
            if (home.cellar().isEmpty()) {
                continue;
            }
            BuildingMeta cellar = all.get(home.cellar().get());
            int layers = cellar.groundY() - home.groundY();
            if (layers <= 0 || cellar.beds() != home.beds() + CELLAR_BEDS || cellar.tier() != home.tier()) {
                problems.add(cellar.id() + ": ground " + cellar.groundY() + ", beds " + cellar.beds() + ", tier "
                        + cellar.tier());
            }
            List<Identifier> templates = new ArrayList<>(home.variants().values());
            templates.add(home.structure());
            for (Identifier id : templates) {
                Identifier lower = BuildingCatalogue.cellarOfTemplate(id).orElse(null);
                if (lower == null) {
                    problems.add(id + " has no template with a cellar");
                    continue;
                }
                checked++;
                check(level, id, lower, layers, problems);
            }
        }
        helper.assertTrue(checked > 0, "No home with a cellar");
        helper.assertTrue(problems.isEmpty(), "Problems of the cellars: " + problems);
        helper.succeed();
    }

    /**
     * At night, a villager in the street walks into its home, goes down the stair and sleeps in its bed in the cellar.
     */
    @GameTest(template = "arena_large", timeoutTicks = SLEEP_TICKS, batch = "cellar_sleep", skyAccess = true)
    public static void villagerSleepsInTheCellar(GameTestHelper helper) {
        TestSupport.buildFloor(helper, GROUND);
        ServerLevel level = helper.getLevel();
        BuildingMeta home = BuildingCatalogue.packs().get(HUT);
        int ground = home.groundY() - 1;
        BlockPos.betweenClosedStream(new BlockPos(0, 0, 0), new BlockPos(GROUND - 1, ground, GROUND - 1))
                .forEach(pos -> helper.setBlock(pos, Blocks.STONE));
        BlockPos origin = helper.absolutePos(ORIGIN);
        StructurePlaceSettings settings = new StructurePlaceSettings()
                .addProcessor(JigsawReplacementProcessor.INSTANCE).setKnownShape(true);
        StructureTemplate template = level.getStructureManager().get(home.structure()).orElseThrow();
        template.placeInWorld(level, origin, origin, settings, level.getRandom(), Block.UPDATE_CLIENTS);
        BlockPos bed = BlockPos.betweenClosedStream(template.getBoundingBox(settings, origin))
                .filter(pos -> pos.getY() < origin.getY() + ground && level.getBlockState(pos).is(BlockTags.BEDS)
                        && level.getBlockState(pos).getValue(BedBlock.PART) == BedPart.HEAD)
                .map(BlockPos::immutable).findFirst().orElseThrow();
        TestSupport.setDayTimeForTest(helper, NIGHT);
        Villager villager = helper.spawn(EntityType.VILLAGER,
                ORIGIN.offset(home.entrance().orElseThrow().pos()).north());
        TestSupport.atTestEnd(helper, villager::discard);
        villager.getBrain().setMemory(MemoryModuleType.HOME, GlobalPos.of(level.dimension(), bed));
        helper.succeedWhen(() -> helper.assertTrue(villager.getSleepingPos().filter(bed::equals).isPresent(),
                "The villager must sleep in the bed " + bed.subtract(origin).toShortString() + ", and it is at "
                        + villager.blockPosition().subtract(origin).toShortString()));
    }

    private static void check(ServerLevel level, Identifier homeId, Identifier cellarId, int layers,
            List<String> problems) {
        StructureTemplate home = level.getStructureManager().get(homeId).orElseThrow();
        StructureTemplate cellar = level.getStructureManager().get(cellarId).orElseThrow();
        Vec3i size = home.getSize();
        if (!cellar.getSize().equals(size.above(layers))) {
            problems.add(cellarId + ": size " + cellar.getSize() + " for a home of " + size);
        }
        int beds = TemplateSigns.of(cellarId, cellar).beds() - TemplateSigns.of(homeId, home).beds();
        if (beds != CELLAR_BEDS) {
            problems.add(cellarId + ": " + beds + " new beds");
        }
        Map<BlockPos, BlockState> below = blocks(level, cellar);
        blocks(level, home).forEach((pos, state) -> {
            BlockState now = below.get(pos.above(layers));
            boolean hole = pos.getY() == 0 && now != null && now.isAir();
            if (!state.equals(now) && !hole) {
                problems.add(cellarId + ": " + now + " in the place of " + state + " at " + pos.toShortString());
            }
        });
        below.forEach((pos, state) -> {
            if (pos.getY() >= layers || state.isSolidRender()) {
                return;
            }
            for (Direction side : Direction.values()) {
                if (side != Direction.UP && pos.getY() > 0 && !below.containsKey(pos.relative(side))) {
                    problems.add(cellarId + ": the cellar is open to the " + side + " at " + pos.toShortString());
                }
            }
        });
    }

    private static Map<BlockPos, BlockState> blocks(ServerLevel level, StructureTemplate template) {
        Map<BlockPos, BlockState> blocks = new HashMap<>();
        ConstructionTargets.templateBlocks(level, template).forEach(block -> blocks.put(block.pos(), block.state()));
        return blocks;
    }
}
