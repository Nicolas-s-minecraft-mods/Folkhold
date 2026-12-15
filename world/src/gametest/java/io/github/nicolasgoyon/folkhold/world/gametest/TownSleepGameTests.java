package io.github.nicolasgoyon.folkhold.world.gametest;

import com.mojang.brigadier.exceptions.CommandSyntaxException;
import io.github.nicolasgoyon.folkhold.core.sim.settlement.Settlement;
import io.github.nicolasgoyon.folkhold.world.FolkholdWorld;
import io.github.nicolasgoyon.folkhold.world.block.VillageHeartBlockEntity;
import io.github.nicolasgoyon.folkhold.world.command.VillageGeneration;
import io.github.nicolasgoyon.folkhold.world.config.WorldConfig;
import io.github.nicolasgoyon.folkhold.world.entity.FactionUnit;
import io.github.nicolasgoyon.folkhold.world.settlement.SettlementData;
import io.github.nicolasgoyon.folkhold.world.settlement.Settlements;
import io.github.nicolasgoyon.folkhold.world.village.VillageBeds;
import io.github.nicolasgoyon.folkhold.world.village.VillageFolk;
import io.github.nicolasgoyon.folkhold.world.village.VillageHomes;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.Registries;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.gametest.framework.GameTestSequence;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.npc.Villager;
import net.minecraft.world.level.block.FenceGateBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.level.levelgen.structure.BoundingBox;
import net.minecraft.world.level.levelgen.structure.Structure;
import net.minecraft.world.level.levelgen.structure.StructureStart;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

/**
 * In-game test of the sleep of the villagers of a town. The homes of the ring band of a town are behind the inner
 * wall: a villager of the core walks to a gate of the wall, opens it at night and closes it after it.
 */
@GameTestHolder(FolkholdWorld.MOD_ID)
@PrefixGameTestTemplate(false)
public final class TownSleepGameTests {
    /** The position of the source of the command: far from the areas of the other tests. */
    private static final BlockPos ORIGIN = new BlockPos(-40000, 0, -40000);
    /** The population target of the settlement: more than its places, so each bed of the homes gets a villager. */
    private static final int FULL_POPULATION = 1000;
    /** The heart checks its villagers at this interval in the test, in ticks. */
    private static final int HEART_CHECK_TICKS = 40;
    /** The noon: the day time of the fill of the village. */
    private static final long NOON = 6000L;
    /** The start of the night: the vanilla activity {@code REST} starts at this day time. */
    private static final long EVENING = 12000L;
    /** The villagers have this number of ticks of night to get to their beds. */
    private static final int NIGHT_TICKS = 2400;
    /** The test waits this number of ticks after the first night tick of the level, for the night check of the heart. */
    private static final int GATE_CHECK_TICKS = 100;
    /** The message of an open gate gives the entities at this distance from the gate or nearer, in blocks. */
    private static final double NEAR_GATE = 4.0;

    private TownSleepGameTests() {
    }

    /**
     * The command places a town. The settlement gets more population than its places, so each bed of the homes gets
     * a villager. The test checks that the beds of the homes and the places of the staff give a place to each
     * inhabitant. Then the night starts at the day time 12000, and the day time goes on at 1 tick for each tick.
     * Each villager with a bed sleeps in it after {@value #NIGHT_TICKS} ticks or less. In the night, each fence
     * gate of the gates of the village is closed: the villagers close the gates that they open.
     */
    @GameTest(template = "empty", timeoutTicks = TestSupport.WORKER_TICKS, batch = "villager_sleep_town")
    public static void villagersOfATownGetToTheirBedsBehindTheInnerWall(GameTestHelper helper) {
        ServerLevel level = helper.getLevel();
        MinecraftServer server = level.getServer();
        TestSupport.setConfigForTest(helper, WorldConfig.CONSTRUCTION_GROWTH, false);
        CommandSourceStack source = server.createCommandSourceStack().withLevel(level)
                .withPosition(Vec3.atBottomCenterOf(ORIGIN)).withPermission(2).withSuppressedOutput();
        Set<String> before = new HashSet<>();
        SettlementData.get(server).registry().all().stream().map(Settlement::id).forEach(before::add);
        long[] dayTime = {NOON};
        boolean[] night = {false};
        int[] nightTicks = {0};
        helper.onEachTick(() -> {
            TestSupport.setDayTimeForTest(helper, dayTime[0]);
            if (night[0]) {
                dayTime[0]++;
                nightTicks[0]++;
            }
        });
        VillageHeartBlockEntity[] heart = {null};
        List<BoundingBox> forced = new ArrayList<>();
        // The heart checks its villagers only when a player is near it: the test does the checks of the heart.
        long[] lastCheck = {0L};
        SleepDiagnostics diagnostics = new SleepDiagnostics();
        helper.onEachTick(() -> {
            if (night[0]) {
                diagnostics.track(VillageFolk.inhabitants(level, heart[0].getBlockPos()), level.getGameTime());
                if (nightTicks[0] >= 60 && nightTicks[0] <= 260) {
                    utTrace(nightTicks[0]);
                }
                if (nightTicks[0] % 100 == 1) {
                    utLog(level, heart[0], nightTicks[0]);
                }
            }
            if (heart[0] != null && helper.getTick() - lastCheck[0] >= HEART_CHECK_TICKS) {
                lastCheck[0] = helper.getTick();
                heart[0].ensureGarrison(level.getGameTime());
            }
        });
        TestSupport.atTestEnd(helper, () -> {
            if (heart[0] != null) {
                heart[0].getUnits().forEach(Entity::discard);
                heart[0].getCats().forEach(Entity::discard);
                VillageFolk.inhabitants(level, heart[0].getBlockPos()).forEach(Entity::discard);
            }
            forced.forEach(box -> setForced(level, box, false));
        });
        GameTestSequence sequence = helper.startSequence().thenExecute(() -> helper.assertTrue(
                execute(server, "folkhold village generate town", source) == 1, "The command must place a town"));
        TestSupport.thenWaitForWorker(helper, sequence, () -> !VillageGeneration.isRunning(),
                "The generation of the town must end")
                .thenExecute(() -> {
                    Settlement settlement = SettlementData.get(server).registry().all().stream()
                            .filter(s -> !before.contains(s.id())).findFirst().orElseThrow();
                    Structure structure = level.registryAccess().registryOrThrow(Registries.STRUCTURE)
                            .get(Settlements.VILLAGE_STRUCTURE);
                    BlockPos center = new BlockPos(settlement.x(), level.getHeight(Heightmap.Types.WORLD_SURFACE,
                            settlement.x(), settlement.z()), settlement.z());
                    StructureStart start = level.structureManager().getStructureAt(center, structure);
                    heart[0] = BlockPos.betweenClosedStream(start.getPieces().get(0).getBoundingBox())
                            .map(level::getBlockEntity).filter(VillageHeartBlockEntity.class::isInstance)
                            .map(VillageHeartBlockEntity.class::cast).findFirst().orElseThrow();
                    // The scan area of the heart covers the ring band: its chunks stay loaded and tick.
                    forced.add(heart[0].scanArea(level));
                    forced.forEach(box -> setForced(level, box, true));
                    heart[0].ensureSettlement();
                    settlement.economy().setPopulation(FULL_POPULATION);
                })
                .thenWaitUntil(() -> {
                    Settlement settlement = Settlements.of(server, heart[0]).orElseThrow();
                    int expected = VillageFolk.inhabitantCount(settlement);
                    int count = VillageFolk.inhabitants(level, heart[0].getBlockPos()).size();
                    helper.assertTrue(settlement.beds() > 0 && count >= expected, "The town must be full: " + count
                            + " of " + expected);
                })
                .thenExecute(() -> {
                    Settlement settlement = Settlements.of(server, heart[0]).orElseThrow();
                    List<Villager> villagers = VillageFolk.inhabitants(level, heart[0].getBlockPos());
                    helper.assertTrue(settlement.beds() + VillageBeds.staff() >= villagers.size(),
                            "The homes must have a bed for each inhabitant that is not a builder or a handyman: "
                                    + settlement.beds() + " beds, " + VillageBeds.staff() + " staff, "
                                    + villagers.size() + " inhabitants");
                    FolkholdWorld.LOGGER.info("Town sleep: level {}, {} beds, {} villagers at the start of the night",
                            settlement.level(), settlement.beds(), villagers.size());
                    dayTime[0] = EVENING;
                    night[0] = true;
                    utProbe(level, heart[0], villagers);
                })
                .thenWaitUntil(() -> helper.assertTrue(awake(level, heart[0]).isEmpty()
                        || nightTicks[0] > NIGHT_TICKS, "Waiting for the sleep of the villagers"))
                .thenExecute(() -> {
                    List<Villager> awake = awake(level, heart[0]);
                    long time = level.getGameTime();
                    helper.assertTrue(awake.isEmpty(), "Each villager with a bed must sleep in it after "
                            + nightTicks[0] + " ticks of night: " + awake.size() + " awake: " + awake.stream()
                                    .limit(4).map(villager -> VillagerSleepGameTests.describe(level, villager) + " home "
                                            + VillageHomes.home(level, villager).map(BlockPos::toShortString)
                                                    .orElse("none") + diagnostics.describe(level, villager, time))
                                    .toList());
                })
                .thenWaitUntil(() -> helper.assertTrue(level.isNight(), "Waiting for the night"))
                .thenIdle(GATE_CHECK_TICKS)
                .thenExecute(() -> {
                    List<String> open = new ArrayList<>();
                    for (BlockPos gate : heart[0].getLayout().gates()) {
                        BlockState state = level.getBlockState(gate);
                        if (state.getBlock() instanceof FenceGateBlock && state.getValue(FenceGateBlock.OPEN)) {
                            open.add(gate.toShortString() + " near " + level.getEntitiesOfClass(Entity.class,
                                    new AABB(gate).inflate(NEAR_GATE)).stream()
                                    .map(TownSleepGameTests::describe)
                                    .toList());
                        }
                    }
                    utLog(level, heart[0], -1);
                    helper.assertTrue(open.isEmpty(), "Each gate must be closed at night: open " + open);
                })
                .thenSucceed();
    }

    /**
     * The type and the position of an entity near an open gate. For a unit, also its station, its night watch
     * position and its target.
     */
    private static String describe(Entity entity) {
        String text = entity.getType().toShortString() + " at " + entity.blockPosition().toShortString();
        if (entity instanceof FactionUnit unit) {
            text += " (station " + unit.getStationPos() + ", night position " + unit.getNightPos() + ", target "
                    + unit.getTarget() + ")";
        }
        return text;
    }

    /** TEMP UT: the corner next to the cauldron of the failure of PR #1541. */
    private static final BlockPos UT_CORNER = new BlockPos(-40294, -60, -39981);

    /** TEMP UT: the probe villager. */
    private static Villager utProbe;

    /** TEMP UT: one line for each tick of the probe villager. */
    private static void utTrace(int tick) {
        Villager villager = utProbe;
        if (villager == null || villager.isSleeping()) {
            return;
        }
        net.minecraft.world.level.pathfinder.Path path = villager.getNavigation().getPath();
        net.minecraft.world.phys.Vec3 motion = villager.getDeltaMovement();
        FolkholdWorld.LOGGER.info(String.format(java.util.Locale.ROOT,
                "UTDBG trace t%d %.3f %.3f %.3f m %.3f %.3f %.3f ground %b hcol %b vcol %b yrot %.1f zza %.3f next %s",
                tick, villager.getX(), villager.getY(), villager.getZ(), motion.x, motion.y, motion.z,
                villager.onGround(), villager.horizontalCollision, villager.verticalCollision, villager.getYRot(),
                villager.zza, path == null || path.isDone() ? "-" : path.getNextNodeIndex() + " "
                        + path.getNextNode().asBlockPos().toShortString()));
    }

    /** TEMP UT: moves one villager with a bed into the corner, and logs the zones near it. */
    private static void utProbe(ServerLevel level, VillageHeartBlockEntity heart, List<Villager> villagers) {
        io.github.nicolasgoyon.folkhold.world.village.WallZones zones = heart.wallZones(level);
        List<String> cells = new ArrayList<>();
        for (BlockPos cell : BlockPos.betweenClosed(UT_CORNER.offset(-2, 0, -2), UT_CORNER.offset(2, 2, 2))) {
            if (zones.contains(cell)) {
                cells.add(cell.subtract(UT_CORNER).toShortString() + (zones.inTower(cell.getX(), cell.getY(),
                        cell.getZ()) ? " T" : "") + (zones.onColumn(cell.getX(), cell.getY(), cell.getZ()) ? " C" : ""));
            }
        }
        List<String> blocks = new ArrayList<>();
        for (BlockPos cell : BlockPos.betweenClosed(UT_CORNER.offset(-2, -1, -2), UT_CORNER.offset(2, 4, 2))) {
            BlockState state = level.getBlockState(cell);
            if (!state.isAir()) {
                blocks.add(cell.subtract(UT_CORNER).toShortString() + " "
                        + net.minecraft.core.registries.BuiltInRegistries.BLOCK.getKey(state.getBlock()).getPath());
            }
        }
        FolkholdWorld.LOGGER.info("UTDBG probe heart {} towers {} zones near corner {} blocks {}",
                heart.getBlockPos().toShortString(), zones.towers().stream().filter(box -> box.inflatedBy(3)
                        .isInside(UT_CORNER)).toList(), cells, blocks);
        villagers.stream().filter(villager -> VillageHomes.home(level, villager).isPresent()
                && VillageHomes.home(level, villager).get().getZ() < -40040).findFirst().ifPresent(villager -> {
                    villager.teleportTo(UT_CORNER.getX() + 0.7, UT_CORNER.getY(), UT_CORNER.getZ() + 0.49);
                    villager.getNavigation().stop();
                    utProbe = villager;
                    FolkholdWorld.LOGGER.info("UTDBG probe villager {} home {} moved to the corner",
                            villager.getUUID().toString().substring(0, 8),
                            VillageHomes.home(level, villager).get().toShortString());
                });
    }

    /** TEMP UT: debug logs of the awake villagers and of the open gates. */
    private static void utLog(ServerLevel level, VillageHeartBlockEntity heart, int tick) {
        long now = level.getGameTime();
        for (Villager villager : VillageFolk.inhabitants(level, heart.getBlockPos())) {
            if (villager.isSleeping()) {
                continue;
            }
            StringBuilder text = new StringBuilder("UTDBG t").append(tick).append(" V ")
                    .append(villager.getUUID().toString(), 0, 8).append(" ")
                    .append(net.minecraft.core.registries.BuiltInRegistries.VILLAGER_PROFESSION
                            .getKey(villager.getVillagerData().getProfession()).getPath())
                    .append(String.format(java.util.Locale.ROOT, " at %.2f %.2f %.2f", villager.getX(), villager.getY(),
                            villager.getZ()))
                    .append(" ground ").append(villager.onGround()).append(" hcol ")
                    .append(villager.horizontalCollision).append(" act ")
                    .append(villager.getBrain().getActiveNonCoreActivity().map(Object::toString).orElse("-"))
                    .append(" walk ").append(villager.getBrain().getMemory(
                            net.minecraft.world.entity.ai.memory.MemoryModuleType.WALK_TARGET)
                            .map(target -> target.getTarget().currentBlockPosition().toShortString()).orElse("-"))
                    .append(" home ").append(VillageHomes.home(level, villager).map(BlockPos::toShortString)
                            .orElse("none"))
                    .append(" blocked ").append(heart.blockedVillagers().isBlocked(villager.getUUID()))
                    .append(" jump ").append(
                            io.github.nicolasgoyon.folkhold.world.village.FolkNavigation.allowsJump(villager));
            net.minecraft.world.level.pathfinder.Path path = villager.getNavigation().getPath();
            if (path != null) {
                text.append(" path ").append(path.getNextNodeIndex()).append("/").append(path.getNodeCount())
                        .append(" reach ").append(path.canReach()).append(" to ")
                        .append(path.getTarget().toShortString());
                if (!path.isDone()) {
                    net.minecraft.world.level.pathfinder.Node next = path.getNextNode();
                    BlockPos nextPos = next.asBlockPos();
                    text.append(" next ").append(nextPos.toShortString()).append(" ").append(next.type).append(" [")
                            .append(level.getBlockState(nextPos).getBlock().getDescriptionId()).append(" / ")
                            .append(level.getBlockState(nextPos.below()).getBlock().getDescriptionId()).append("]");
                    List<String> nodes = new ArrayList<>();
                    for (int i = Math.max(0, path.getNextNodeIndex() - 2); i < Math.min(path.getNodeCount(),
                            path.getNextNodeIndex() + 4); i++) {
                        nodes.add(path.getNode(i).asBlockPos().toShortString() + " " + path.getNode(i).type);
                    }
                    text.append(" nodes ").append(nodes);
                }
            } else {
                text.append(" path none");
            }
            if (villager.getNavigation() instanceof io.github.nicolasgoyon.folkhold.world.village.FolkNavigation nav) {
                text.append(" nav ").append(nav.debugState());
            }
            BlockPos feet = villager.blockPosition();
            List<String> around = new ArrayList<>();
            for (BlockPos cell : BlockPos.betweenClosed(feet.offset(-1, 0, -1), feet.offset(1, 1, 1))) {
                BlockState state = level.getBlockState(cell);
                if (!state.isAir()) {
                    BlockPos rel = cell.subtract(feet);
                    around.add(rel.getX() + "," + rel.getY() + "," + rel.getZ() + " "
                            + net.minecraft.core.registries.BuiltInRegistries.BLOCK.getKey(state.getBlock()).getPath()
                            + (state.getBlock() instanceof FenceGateBlock
                                    ? (state.getValue(FenceGateBlock.OPEN) ? "+o" : "+c") : ""));
                }
            }
            text.append(" around ").append(around).append(" now ").append(now);
            FolkholdWorld.LOGGER.info(text.toString());
        }
        for (BlockPos gate : heart.getLayout().gates()) {
            BlockState state = level.getBlockState(gate);
            if (!(state.getBlock() instanceof FenceGateBlock) || !state.getValue(FenceGateBlock.OPEN)) {
                continue;
            }
            List<String> near = new ArrayList<>();
            AABB passage = new AABB(gate).expandTowards(0.0, 1.0, 0.0);
            for (net.minecraft.world.entity.LivingEntity entity : level.getEntitiesOfClass(
                    net.minecraft.world.entity.LivingEntity.class, passage.inflate(8.0, 0.0, 8.0))) {
                boolean in = entity.getBoundingBox().intersects(passage);
                net.minecraft.world.level.pathfinder.Path path = entity instanceof net.minecraft.world.entity.Mob mob
                        ? mob.getNavigation().getPath() : null;
                boolean through = false;
                if (path != null) {
                    for (int i = path.getNextNodeIndex(); i < path.getNodeCount(); i++) {
                        if (path.getNode(i).asBlockPos().equals(gate)) {
                            through = true;
                        }
                    }
                }
                if (!in && !through) {
                    continue;
                }
                String desc = describe(entity) + " " + entity.getUUID().toString().substring(0, 8) + " in " + in
                        + " through " + through + (path == null ? " nopath" : " path " + path.getNextNodeIndex() + "/"
                                + path.getNodeCount() + " to " + path.getTarget().toShortString() + " done "
                                + path.isDone());
                if (entity instanceof net.minecraft.world.entity.Mob mob) {
                    desc += " goals " + mob.goalSelector.getAvailableGoals().stream().filter(
                            net.minecraft.world.entity.ai.goal.WrappedGoal::isRunning)
                            .map(goal -> goal.getGoal().getClass().getSimpleName()).toList();
                }
                if (entity instanceof Villager villager) {
                    desc += " sleeping " + villager.isSleeping() + " home "
                            + VillageHomes.home(level, villager).map(BlockPos::toShortString).orElse("none")
                            + " walk " + villager.getBrain().getMemory(
                                    net.minecraft.world.entity.ai.memory.MemoryModuleType.WALK_TARGET)
                                    .map(target -> target.getTarget().currentBlockPosition().toShortString())
                                    .orElse("-");
                }
                near.add(desc);
            }
            FolkholdWorld.LOGGER.info("UTDBG t{} G {} open, night {} free {} by {}", tick, gate.toShortString(),
                    heart.isNightMode(),
                    io.github.nicolasgoyon.folkhold.world.entity.ai.UsePassageGoal.isFree(level, gate), near);
        }
    }

    /** The villagers with a bed that do not sleep. */
    private static List<Villager> awake(ServerLevel level, VillageHeartBlockEntity heart) {
        return VillageFolk.inhabitants(level, heart.getBlockPos()).stream()
                .filter(villager -> !villager.isSleeping() && VillageHomes.home(level, villager).isPresent())
                .toList();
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
