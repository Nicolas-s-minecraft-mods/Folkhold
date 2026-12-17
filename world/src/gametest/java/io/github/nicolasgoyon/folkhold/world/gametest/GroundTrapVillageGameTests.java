package io.github.nicolasgoyon.folkhold.world.gametest;

import io.github.nicolasgoyon.folkhold.core.sim.village.RingDistricts;
import io.github.nicolasgoyon.folkhold.world.FolkholdWorld;
import io.github.nicolasgoyon.folkhold.world.settlement.Settlements;
import io.github.nicolasgoyon.folkhold.world.village.GroundTrapFill;
import io.github.nicolasgoyon.folkhold.world.village.GroundTraps;
import io.github.nicolasgoyon.folkhold.world.village.VillageReference;
import io.github.nicolasgoyon.folkhold.world.village.structure.FortifiedVillageStructure;
import io.github.nicolasgoyon.folkhold.world.village.structure.VillageWall;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import net.minecraft.core.BlockPos;
import net.minecraft.core.HolderSet;
import net.minecraft.core.registries.Registries;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.chunk.ChunkGenerator;
import net.minecraft.world.level.levelgen.structure.BoundingBox;
import net.minecraft.world.level.levelgen.structure.Structure;
import net.minecraft.world.level.levelgen.structure.StructurePiece;
import net.minecraft.world.level.levelgen.structure.StructureStart;
import net.minecraft.world.level.levelgen.structure.pieces.PiecesContainer;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

/**
 * In-game tests of the ground traps of the generated villages (see {@link GroundTraps}): a village of each tier, from
 * the hamlet to the capital, with its rings on the terrain of the GameTest world. After the fill of a new village
 * (see {@link GroundTrapFill}), no cell inside the outer wall is a trap.
 */
@GameTestHolder(FolkholdWorld.MOD_ID)
@PrefixGameTestTemplate(false)
public final class GroundTrapVillageGameTests {
    /**
     * The start chunks of the villages are this number of chunks south of the chunk (0, 0), with a step of
     * {@value #STEP} chunks between them (see {@link TestSupport#villageStart(int, int)}).
     */
    private static final int SOUTH = 900;
    private static final int STEP = 80;

    private GroundTrapVillageGameTests() {
    }

    /** A hamlet (level 4) has no trap cell after the fill. */
    @GameTest(template = "empty", timeoutTicks = 20, batch = "ground_trap_village_hamlet")
    public static void hamletHasNoTrap(GameTestHelper helper) {
        check(helper, 4, 0);
    }

    /** A village (level 8) has no trap cell after the fill. */
    @GameTest(template = "empty", timeoutTicks = 20, batch = "ground_trap_village_village")
    public static void villageHasNoTrap(GameTestHelper helper) {
        check(helper, 8, 1);
    }

    /** A town (level 12) with its ring has no trap cell after the fill. */
    @GameTest(template = "empty", timeoutTicks = 20, batch = "ground_trap_village_town")
    public static void townHasNoTrap(GameTestHelper helper) {
        check(helper, 12, 2);
    }

    /** A city (level 16) with its rings has no trap cell after the fill. */
    @GameTest(template = "empty", timeoutTicks = 20, batch = "ground_trap_village_city")
    public static void cityHasNoTrap(GameTestHelper helper) {
        check(helper, 16, 3);
    }

    /** A capital (level 20) with its rings has no trap cell after the fill. */
    @GameTest(template = "empty", timeoutTicks = 20, batch = "ground_trap_village_capital")
    public static void capitalHasNoTrap(GameTestHelper helper) {
        check(helper, 20, 4);
    }

    /** Places a village of a level with its rings, fills its traps, and checks that no trap stays. */
    private static void check(GameTestHelper helper, int startLevel, int index) {
        ServerLevel level = helper.getLevel();
        FortifiedVillageStructure structure = (FortifiedVillageStructure) level.registryAccess()
                .registryOrThrow(Registries.STRUCTURE).getOrThrow(Settlements.VILLAGE_STRUCTURE);
        ChunkGenerator generator = level.getChunkSource().getGenerator();
        ChunkPos start = TestSupport.villageStart(0, SOUTH + index * STEP);
        Structure.GenerationContext context = new Structure.GenerationContext(level.registryAccess(), generator,
                generator.getBiomeSource(), level.getChunkSource().randomState(), level.getStructureManager(),
                level.getSeed(), start, level, biome -> true);
        FortifiedVillageStructure.Variant land = new FortifiedVillageStructure.Variant(HolderSet.direct(),
                structure.startPool(), structure.wall(), structure.homes(), Optional.empty());
        FortifiedVillageStructure.Layout layout = structure.layout(context, land, false, startLevel).orElseThrow();
        List<StructurePiece> ringPieces = new ArrayList<>();
        Map<RingDistricts.District, List<StructurePiece>> districts = VillageWall.districts(layout.rings(), start);
        districts.values().forEach(ringPieces::addAll);
        place(level, structure, start, layout.pieces());
        if (!ringPieces.isEmpty()) {
            place(level, structure, start, ringPieces);
        }
        VillageReference reference = VillageReference.of(level, layout.allPieces()).orElseThrow();
        BoundingBox plaza = layout.village().get(0).getBoundingBox();
        BlockPos heart = new BlockPos((plaza.minX() + plaza.maxX()) / 2, plaza.minY() + 1,
                (plaza.minZ() + plaza.maxZ()) / 2);
        GroundTrapFill.Report report = GroundTrapFill.fill(level, heart, reference, true, true, true, true,
                true);
        FolkholdWorld.LOGGER.info("Ground traps of the test village of the level {}: {}", startLevel, report);
        GroundTraps.Result result = GroundTrapFill.check(level, heart, reference);
        helper.assertTrue(result.plaza() > 0, "The plaza must have cells");
        helper.assertTrue(result.trapCells() == 0, "The village of the level " + startLevel + " must have no trap "
                + "cell after the fill: " + report + ", " + result.traps().subList(0, Math.min(8,
                        result.traps().size())));
        helper.assertTrue(result.currents().isEmpty() && result.leaks().isEmpty(), "The village of the level "
                + startLevel + " must have no flowing water and no leak of water after the fill: " + report + ", "
                + result.currents().subList(0, Math.min(8, result.currents().size())) + ", "
                + result.leaks().subList(0, Math.min(8, result.leaks().size())));
        helper.succeed();
    }

    /** Places some pieces in the level, chunk by chunk, as a structure start of the village. */
    private static void place(ServerLevel level, Structure structure, ChunkPos start, List<StructurePiece> pieces) {
        StructureStart placed = new StructureStart(structure, start, 0, new PiecesContainer(pieces));
        BoundingBox box = placed.getBoundingBox();
        for (int x = box.minX() >> 4; x <= box.maxX() >> 4; x++) {
            for (int z = box.minZ() >> 4; z <= box.maxZ() >> 4; z++) {
                placed.placeInChunk(level, level.structureManager(), level.getChunkSource().getGenerator(),
                        level.getRandom(), new BoundingBox(x << 4, level.getMinBuildHeight(), z << 4, (x << 4) + 15,
                                level.getMaxBuildHeight(), (z << 4) + 15), new ChunkPos(x, z));
            }
        }
    }
}
