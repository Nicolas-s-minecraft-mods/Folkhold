package io.github.nicolasgoyon.folkhold.world.gametest;

import com.mojang.brigadier.exceptions.CommandSyntaxException;
import io.github.nicolasgoyon.folkhold.core.sim.settlement.Settlement;
import io.github.nicolasgoyon.folkhold.world.block.VillageHeartBlockEntity;
import io.github.nicolasgoyon.folkhold.world.command.VillageGeneration;
import io.github.nicolasgoyon.folkhold.world.settlement.SettlementData;
import io.github.nicolasgoyon.folkhold.world.settlement.Settlements;
import io.github.nicolasgoyon.folkhold.world.village.VillageFolk;
import java.util.HashSet;
import java.util.Set;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.Registries;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.gametest.framework.GameTestSequence;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.permissions.LevelBasedPermissionSet;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.level.levelgen.structure.BoundingBox;
import net.minecraft.world.level.levelgen.structure.Structure;
import net.minecraft.world.level.levelgen.structure.StructureStart;
import net.minecraft.world.phys.Vec3;

/**
 * A village of the command {@code /folkhold village generate} for a test: its heart and its chunks, which stay loaded.
 */
final class GeneratedVillage {
    private final ServerLevel level;
    private final int margin;
    private VillageHeartBlockEntity heart;
    private BoundingBox forced;

    /**
     * Makes the holder of a village. The end of the test removes the units, the cats and the inhabitants of the
     * village.
     *
     * @param helper the helper of the test
     * @param margin the chunks stay loaded at this number of blocks around the scan area of the heart
     */
    GeneratedVillage(GameTestHelper helper, int margin) {
        this.level = helper.getLevel();
        this.margin = margin;
        TestSupport.atTestEnd(helper, () -> {
            if (heart != null) {
                heart.getUnits().forEach(Entity::discard);
                heart.getCats().forEach(Entity::discard);
                VillageFolk.inhabitants(level, heart.getBlockPos()).forEach(Entity::discard);
            }
            if (forced != null) {
                setForced(level, forced, false);
            }
        });
    }

    /** The heart of the village, or null before the end of its generation. */
    VillageHeartBlockEntity heart() {
        return heart;
    }

    /** The settlement of the village. */
    Settlement settlement() {
        return Settlements.of(level.getServer(), heart).orElseThrow();
    }

    /**
     * Generates the village and loads its chunks.
     *
     * @param helper the helper of the test
     * @param tier   the arguments of the command, for example {@code town}
     * @param origin the position of the source of the command: the village comes near it
     * @return the sequence of the test, at the end of the generation
     */
    GameTestSequence generate(GameTestHelper helper, String tier, BlockPos origin) {
        MinecraftServer server = level.getServer();
        CommandSourceStack source = server.createCommandSourceStack().withLevel(level)
                .withPosition(Vec3.atBottomCenterOf(origin)).withPermission(LevelBasedPermissionSet.GAMEMASTER)
                        .withSuppressedOutput();
        Set<String> before = new HashSet<>();
        SettlementData.get(server).registry().all().stream().map(Settlement::id).forEach(before::add);
        GameTestSequence sequence = helper.startSequence().thenExecute(() -> helper.assertTrue(
                execute(server, "folkhold village generate " + tier, source) == 1, "The command must place a " + tier));
        return TestSupport.thenWaitForWorker(helper, sequence, () -> !VillageGeneration.isRunning(),
                "The generation of the " + tier + " must end")
                .thenExecute(() -> {
                    Settlement settlement = SettlementData.get(server).registry().all().stream()
                            .filter(s -> !before.contains(s.id())).findFirst().orElseThrow();
                    Structure structure = level.registryAccess().lookupOrThrow(Registries.STRUCTURE)
                            .getValue(Settlements.VILLAGE_STRUCTURE);
                    BlockPos center = new BlockPos(settlement.x(), level.getHeight(Heightmap.Types.WORLD_SURFACE,
                            settlement.x(), settlement.z()), settlement.z());
                    StructureStart start = level.structureManager().getStructureAt(center, structure);
                    heart = BlockPos.betweenClosedStream(start.getPieces().get(0).getBoundingBox())
                            .map(level::getBlockEntity).filter(VillageHeartBlockEntity.class::isInstance)
                            .map(VillageHeartBlockEntity.class::cast).findFirst().orElseThrow();
                    // The scan area of the heart covers the ring band: its chunks stay loaded and tick.
                    forced = heart.scanArea(level).inflatedBy(margin);
                    setForced(level, forced, true);
                    heart.ensureSettlement();
                });
    }

    /** Runs a command. Returns its result, or 0 for a command that is not valid. */
    private static int execute(MinecraftServer server, String command, CommandSourceStack source) {
        try {
            return server.getCommands().getDispatcher().execute(command, source);
        } catch (CommandSyntaxException e) {
            return 0;
        }
    }

    /** Forces the chunks of a box to stay loaded and to tick, or stops this. */
    private static void setForced(ServerLevel level, BoundingBox box, boolean forced) {
        for (int x = box.minX() >> 4; x <= box.maxX() >> 4; x++) {
            for (int z = box.minZ() >> 4; z <= box.maxZ() >> 4; z++) {
                level.setChunkForced(x, z, forced);
            }
        }
    }
}
