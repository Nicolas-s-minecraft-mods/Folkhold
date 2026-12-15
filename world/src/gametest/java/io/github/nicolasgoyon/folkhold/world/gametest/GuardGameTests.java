package io.github.nicolasgoyon.folkhold.world.gametest;

import io.github.nicolasgoyon.folkhold.blocks.block.BuildingSignBlock;
import io.github.nicolasgoyon.folkhold.blocks.block.BuildingSignKind;
import io.github.nicolasgoyon.folkhold.blocks.registry.ModBlocks;
import io.github.nicolasgoyon.folkhold.world.FolkholdWorld;
import io.github.nicolasgoyon.folkhold.world.config.WorldConfig;
import io.github.nicolasgoyon.folkhold.world.entity.FactionGolemEntity;
import io.github.nicolasgoyon.folkhold.world.entity.GuardEntity;
import io.github.nicolasgoyon.folkhold.world.entity.ai.AnchorStrollGoal;
import io.github.nicolasgoyon.folkhold.world.entity.ai.MonsterTargeting;
import io.github.nicolasgoyon.folkhold.world.entity.ai.UnitNavigation;
import io.github.nicolasgoyon.folkhold.world.registry.ModEntities;
import io.github.nicolasgoyon.folkhold.world.village.GarrisonEquipment;
import io.github.nicolasgoyon.folkhold.world.village.GarrisonRole;
import io.github.nicolasgoyon.folkhold.world.village.VillageHearts;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.ai.attributes.AttributeInstance;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.animal.Pig;
import net.minecraft.world.entity.monster.Husk;
import net.minecraft.world.entity.monster.Vindicator;
import net.minecraft.world.entity.npc.Villager;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.DoorBlock;
import net.minecraft.world.level.block.FenceGateBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.DoubleBlockHalf;
import net.minecraft.world.level.levelgen.structure.BoundingBox;
import net.minecraft.world.level.pathfinder.PathComputationType;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

/**
 * In-game tests for the guard. See {@link TestSupport} for the templates and the helpers.
 *
 * <p>Tests with guards and monsters use separate batches. Tests in one batch run at the same time,
 * and a guard can see the monsters of a near test.
 */
@GameTestHolder(FolkholdWorld.MOD_ID)
@PrefixGameTestTemplate(false)
public final class GuardGameTests {
    /** The test of a monster far from the villages removes the hearts of earlier tests this far, in blocks. */
    private static final double FAR_HEARTS_RADIUS = 512.0;

    private GuardGameTests() {
    }

    /** A new guard has its equipment and the configured health. */
    @GameTest(template = "empty")
    public static void guardSpawnsWithEquipmentAndConfiguredHealth(GameTestHelper helper) {
        GuardEntity guard = TestSupport.spawnGuard(helper, new BlockPos(0, 1, 0));

        // A heart of an earlier test can be near: the guard then has the equipment set of its level. The culture of
        // the faction of the guard can change its weapon.
        java.util.Map<EquipmentSlot, GarrisonEquipment.Piece> pieces = GarrisonEquipment.get().pieces(
                GarrisonEquipment.culture(guard), guard.getEquipmentSet(), GarrisonRole.GUARD, guard.getUUID());
        GarrisonEquipment.Piece weapon = pieces.get(EquipmentSlot.MAINHAND);
        helper.assertTrue(guard.getItemBySlot(EquipmentSlot.MAINHAND)
                        .is(BuiltInRegistries.ITEM.get(ResourceLocation.parse(weapon.item()))),
                "The guard must hold the weapon of its equipment set " + guard.getEquipmentSet());
        helper.assertTrue(guard.getItemBySlot(EquipmentSlot.OFFHAND).is(Items.SHIELD)
                        == pieces.containsKey(EquipmentSlot.OFFHAND),
                "The guard must hold the shield of its equipment set");

        double expectedHealth = WorldConfig.GUARD.health();
        helper.assertTrue(Math.abs(guard.getMaxHealth() - expectedHealth) < 0.001,
                "Max health must be " + expectedHealth + ", not " + guard.getMaxHealth());
        helper.assertTrue(Math.abs(guard.getHealth() - expectedHealth) < 0.001,
                "The guard must spawn with full health");
        guard.discard();
        helper.succeed();
    }

    /** A guard attacks and kills a hostile monster near its home position. */
    @GameTest(template = "arena", timeoutTicks = 600, batch = "guard_kill")
    public static void guardKillsHostileMonster(GameTestHelper helper) {
        TestSupport.buildFloor(helper);
        GuardEntity guard = TestSupport.spawnGuard(helper, new BlockPos(3, 1, 3));
        // A husk does not burn in daylight.
        Husk husk = helper.spawn(EntityType.HUSK, new BlockPos(10, 1, 10));

        TestSupport.succeedWhenAndRemove(helper,
                () -> helper.assertTrue(!husk.isAlive(), "The husk is still alive"), guard);
    }

    /**
     * A guard without a village drops a target when the guard is farther than the chase radius from its home
     * position. The test removes the village of the guard: a heart of another test can be in the village radius.
     */
    @GameTest(template = "arena", timeoutTicks = 100, batch = "guard_chase")
    public static void guardDropsTargetOutsideChaseRadius(GameTestHelper helper) {
        TestSupport.buildFloor(helper);
        GuardEntity guard = TestSupport.spawnGuard(helper, new BlockPos(3, 1, 3));
        guard.setVillagePos(null);
        guard.setFactionId(null);
        guard.setHomePos(helper.absolutePos(new BlockPos(3, 1, 3)).offset(WorldConfig.CHASE_RADIUS.get() * 4, 0, 0));
        Husk husk = helper.spawn(EntityType.HUSK, new BlockPos(6, 1, 3));
        guard.setTarget(husk);

        TestSupport.succeedWhenAndRemove(helper, () -> {
            helper.assertTrue(guard.getTarget() == null, "The guard must drop the target");
            helper.assertTrue(husk.isAlive(), "The guard must not kill the target");
        }, guard, husk);
    }

    /** An attack on one guard alerts the other guards in the alert radius. */
    @GameTest(template = "arena", timeoutTicks = 100, batch = "guard_alert")
    public static void attackOnGuardAlertsOtherGuards(GameTestHelper helper) {
        TestSupport.buildFloor(helper);
        GuardEntity attacked = TestSupport.spawnGuard(helper, new BlockPos(3, 1, 3));
        GuardEntity other = TestSupport.spawnGuard(helper, new BlockPos(12, 1, 12));
        // A pig is not a monster. Only the alert can make the second guard target it.
        Pig attacker = helper.spawn(EntityType.PIG, new BlockPos(5, 1, 3));
        // The pig must stay alive during the test: a guard drops a dead target.
        // An invulnerable pig does not work: mobs cannot target an invulnerable entity.
        AttributeInstance pigHealth = attacker.getAttribute(Attributes.MAX_HEALTH);
        if (pigHealth != null) {
            pigHealth.setBaseValue(500.0);
        }
        attacker.setHealth(500.0F);

        // Wait some ticks before the attack. HurtByTargetGoal ignores an attack at tick 0 of the guard.
        helper.runAfterDelay(5, () -> attacked.hurt(helper.getLevel().damageSources().mobAttack(attacker), 1.0F));

        TestSupport.succeedWhenAndRemove(helper, () -> helper.assertTrue(other.getTarget() == attacker,
                "The second guard must target the attacker of the first guard. First guard target: "
                        + attacked.getTarget() + ", last attacker: " + attacked.getLastHurtByMob()
                        + ", second guard target: " + other.getTarget()), attacked, other, attacker);
    }

    /**
     * A hostile monster targets a guard before the guard attacks it. The monster looks for a guard only near a
     * loaded village heart: the test registers one.
     */
    @GameTest(template = "arena", timeoutTicks = 200, batch = "monster_targets_guard")
    public static void monsterTargetsGuardFirst(GameTestHelper helper) {
        TestSupport.buildFloor(helper);
        BlockPos heart = helper.absolutePos(new BlockPos(1, 1, 1));
        VillageHearts.register(helper.getLevel(), heart);
        GuardEntity guard = TestSupport.spawnGuard(helper, new BlockPos(3, 1, 3));
        // The guard has no AI in this test. Then only the husk can start the fight,
        // and the guard cannot kill the husk before the check.
        guard.setNoAi(true);
        Husk husk = helper.spawn(EntityType.HUSK, new BlockPos(10, 1, 10));

        TestSupport.succeedWhenAndRemove(helper, () -> {
            boolean targeted = husk.getTarget() == guard;
            if (targeted) {
                VillageHearts.unregister(helper.getLevel(), heart);
            }
            helper.assertTrue(targeted, "The husk must target the guard. Husk target: " + husk.getTarget()
                    + ", husk alive: " + husk.isAlive());
        }, guard, husk);
    }

    /**
     * A hostile monster at the edge of a city targets a guard. The heart of the test is farther from the arena than
     * {@link MonsterTargeting#gateRadius()}, and the arena is in its structure area.
     */
    @GameTest(template = "arena", timeoutTicks = 200, batch = "monster_targets_guard_at_city_edge")
    public static void monsterAtTheEdgeOfACityTargetsAGuard(GameTestHelper helper) {
        TestSupport.buildFloor(helper);
        ServerLevel level = helper.getLevel();
        BlockPos corner = helper.absolutePos(new BlockPos(0, 1, 0));
        int distance = (int) MonsterTargeting.gateRadius() + 100;
        BlockPos heart = corner.west(distance);
        VillageHearts.register(level, heart, Optional.of(new BoundingBox(heart.getX() - 8, heart.getY() - 8,
                corner.getZ(), corner.getX() + 16, heart.getY() + 8, corner.getZ() + 16)));
        TestSupport.atTestEnd(helper, () -> VillageHearts.unregister(level, heart));
        GuardEntity guard = TestSupport.spawnGuard(helper, new BlockPos(3, 1, 3));
        // The guard has no AI in this test: only the husk can start the fight.
        guard.setNoAi(true);
        Husk husk = helper.spawn(EntityType.HUSK, new BlockPos(10, 1, 10));

        TestSupport.succeedWhenAndRemove(helper, () -> helper.assertTrue(husk.getTarget() == guard,
                "The husk at the edge of the city must target the guard. Husk target: " + husk.getTarget()
                        + ", husk alive: " + husk.isAlive()), guard, husk);
    }

    /**
     * A hostile monster far from every village heart does not look for a guard. The hearts of earlier tests stay in
     * the registry, and an earlier test can be near the arena: the test removes the hearts of earlier tests at
     * {@value #FAR_HEARTS_RADIUS} blocks or nearer (see {@link TestSupport#removeEarlierHearts}). A heart can still
     * come near during the test, for example a heart in a chunk that loads. Thus at each tick the test finds the heart
     * that the husk is near with the rule of the monsters (see {@link MonsterTargeting#heartNear}). With such a heart,
     * the husk can target the guard.
     */
    @GameTest(template = "arena", timeoutTicks = 100, batch = "monster_far_from_villages")
    public static void monsterFarFromTheVillagesIgnoresGuards(GameTestHelper helper) {
        TestSupport.buildFloor(helper);
        ServerLevel level = helper.getLevel();
        BlockPos center = helper.absolutePos(new BlockPos(8, 1, 8));
        List<BlockPos> removed = TestSupport.removeEarlierHearts(helper, center, FAR_HEARTS_RADIUS);
        GuardEntity guard = TestSupport.spawnGuard(helper, new BlockPos(3, 1, 3));
        guard.setNoAi(true);
        Husk husk = helper.spawn(EntityType.HUSK, new BlockPos(10, 1, 10));
        List<BlockPos> near = new ArrayList<>();
        MonsterTargeting.heartNear(level, center).ifPresent(near::add);
        helper.onEachTick(() -> {
            if (near.isEmpty() && husk.isAlive()) {
                MonsterTargeting.heartNear(level, husk.blockPosition()).ifPresent(near::add);
            }
        });

        helper.runAfterDelay(60, () -> {
            boolean targeted = husk.getTarget() == guard;
            guard.discard();
            husk.discard();
            List<BlockPos> registered = VillageHearts.registered(level).stream()
                    .filter(heart -> heart.closerThan(center, FAR_HEARTS_RADIUS)).toList();
            helper.assertTrue(!near.isEmpty() || !targeted, "A monster far from the hearts must not target a guard."
                    + " Removed hearts of earlier tests: " + removed + ", registered hearts near the arena: "
                    + registered);
            helper.succeed();
        });
    }

    /** TEMP UT: copies of the new test and of the old test (the old one logs and does not fail). */
    @net.minecraft.gametest.framework.GameTestGenerator
    public static List<net.minecraft.gametest.framework.TestFunction> utCopies() {
        List<net.minecraft.gametest.framework.TestFunction> tests = new ArrayList<>();
        for (int i = 0; i < 30; i++) {
            tests.add(new net.minecraft.gametest.framework.TestFunction("ut_monster_new_" + i,
                    "guardgametests.utmonsternew_" + i, FolkholdWorld.MOD_ID + ":arena",
                    net.minecraft.world.level.block.Rotation.NONE, 100, 0L, true,
                    GuardGameTests::monsterFarFromTheVillagesIgnoresGuards));
            tests.add(new net.minecraft.gametest.framework.TestFunction("ut_monster_old_" + i,
                    "guardgametests.utmonsterold_" + i, FolkholdWorld.MOD_ID + ":arena",
                    net.minecraft.world.level.block.Rotation.NONE, 100, 0L, true, GuardGameTests::utOld));
        }
        return tests;
    }

    /** TEMP UT: the old test, with logs in place of the assertion. */
    private static void utOld(GameTestHelper helper) {
        TestSupport.buildFloor(helper);
        ServerLevel level = helper.getLevel();
        BlockPos center = helper.absolutePos(new BlockPos(8, 1, 8));
        boolean heartNear = VillageHearts.findNearest(level, center, MonsterTargeting.gateRadius()).isPresent();
        Optional<BlockPos> ruleStart = MonsterTargeting.heartNear(level, center);
        GuardEntity guard = TestSupport.spawnGuard(helper, new BlockPos(3, 1, 3));
        guard.setNoAi(true);
        Husk husk = helper.spawn(EntityType.HUSK, new BlockPos(10, 1, 10));
        helper.runAfterDelay(60, () -> {
            boolean targeted = husk.getTarget() == guard;
            Optional<BlockPos> ruleEnd = MonsterTargeting.heartNear(level, husk.blockPosition());
            Optional<BlockPos> nearestEnd = VillageHearts.findNearest(level, center, MonsterTargeting.gateRadius());
            FolkholdWorld.LOGGER.info("UTDBG monster old {}: targeted {} heartNearStart {} ruleStart {} ruleEnd {}"
                    + " nearestEnd {} oldFail {}", center.toShortString(), targeted, heartNear, ruleStart, ruleEnd,
                    nearestEnd, !heartNear && targeted);
            guard.discard();
            husk.discard();
            helper.succeed();
        });
    }

    /**
     * A guard goes through a closed fence gate in a wall: it opens the gate, passes, and closes the gate again.
     * The wall is 2 blocks high, so the gate is the only way. The test removes the village of the guard: a heart
     * of another test can be in the village radius and give the guard a night watch position. The home position
     * of the guard is the goal, and the guard has no stroll goal: a random stroll can send the guard back through
     * the gate, and the test then depends on the random strolls.
     */
    @GameTest(template = "arena", timeoutTicks = 300, batch = "guard_gate")
    public static void guardOpensAndClosesFenceGate(GameTestHelper helper) {
        TestSupport.buildFloor(helper);
        BlockPos gate = new BlockPos(8, 1, 8);
        for (int x = 0; x < TestSupport.ARENA_SIZE; x++) {
            helper.setBlock(new BlockPos(x, 1, 8), Blocks.COBBLESTONE);
            helper.setBlock(new BlockPos(x, 2, 8), Blocks.COBBLESTONE);
        }
        helper.setBlock(gate, Blocks.SPRUCE_FENCE_GATE.defaultBlockState()
                .setValue(FenceGateBlock.FACING, Direction.NORTH).setValue(FenceGateBlock.OPEN, false));
        helper.setBlock(gate.above(), Blocks.AIR);
        GuardEntity guard = TestSupport.spawnGuard(helper, new BlockPos(8, 1, 3));
        guard.setVillagePos(null);
        guard.setFactionId(null);
        guard.setNightPos(null);
        BlockPos goal = helper.absolutePos(new BlockPos(8, 1, 13));
        guard.setHomePos(goal);
        guard.goalSelector.getAvailableGoals().removeIf(wrapped -> wrapped.getGoal() instanceof AnchorStrollGoal);
        helper.startSequence()
                .thenExecute(() -> guard.getNavigation().moveTo(goal.getX() + 0.5, goal.getY(), goal.getZ() + 0.5, 1.0))
                .thenWaitUntil(() -> {
                    if (guard.getTarget() == null && guard.getNavigation().isDone()
                            && guard.blockPosition().getZ() < goal.getZ() - 2) {
                        guard.getNavigation().moveTo(goal.getX() + 0.5, goal.getY(), goal.getZ() + 0.5, 1.0);
                    }
                    helper.assertTrue(guard.blockPosition().getZ() >= goal.getZ() - 2,
                            "The guard must go through the gate. Guard at " + guard.blockPosition()
                                    + ", target " + guard.getTarget());
                    helper.assertBlockProperty(gate, FenceGateBlock.OPEN, false);
                })
                .thenExecute(guard::discard)
                .thenSucceed();
    }

    /**
     * Two guards go one after the other through a closed wooden door in a wall, 2 blocks apart. The first guard
     * does not close the door on the second guard. The door is closed again at most 5 seconds after the second
     * guard. The guards have no stroll goal: the test depends on the passage goal only.
     */
    @GameTest(template = "arena", timeoutTicks = 400, batch = "guard_door")
    public static void guardsPassADoorAndCloseIt(GameTestHelper helper) {
        TestSupport.buildFloor(helper);
        BlockPos door = new BlockPos(8, 1, 8);
        for (int x = 0; x < TestSupport.ARENA_SIZE; x++) {
            helper.setBlock(new BlockPos(x, 1, 8), Blocks.COBBLESTONE);
            helper.setBlock(new BlockPos(x, 2, 8), Blocks.COBBLESTONE);
        }
        BlockState lower = Blocks.OAK_DOOR.defaultBlockState().setValue(DoorBlock.FACING, Direction.NORTH)
                .setValue(DoorBlock.OPEN, false);
        helper.setBlock(door, lower.setValue(DoorBlock.HALF, DoubleBlockHalf.LOWER));
        helper.setBlock(door.above(), lower.setValue(DoorBlock.HALF, DoubleBlockHalf.UPPER));
        GuardEntity first = TestSupport.spawnGuard(helper, new BlockPos(8, 1, 4));
        GuardEntity second = TestSupport.spawnGuard(helper, new BlockPos(8, 1, 2));
        BlockPos goal = helper.absolutePos(new BlockPos(8, 1, 13));
        for (GuardEntity guard : new GuardEntity[] {first, second}) {
            guard.setVillagePos(null);
            guard.setFactionId(null);
            guard.setNightPos(null);
            // The home position is behind the door, so the anchor goal pulls the guard through the door.
            guard.setHomePos(goal);
            guard.goalSelector.getAvailableGoals().removeIf(wrapped -> wrapped.getGoal() instanceof AnchorStrollGoal);
        }
        long[] passedAt = {0L};
        helper.startSequence()
                .thenWaitUntil(() -> {
                    for (GuardEntity guard : new GuardEntity[] {first, second}) {
                        if (guard.getNavigation().isDone() && guard.blockPosition().getZ() < goal.getZ() - 2) {
                            guard.getNavigation().moveTo(goal.getX() + 0.5, goal.getY(), goal.getZ() + 0.5, 1.0);
                        }
                        helper.assertTrue(guard.blockPosition().getZ() >= goal.getZ() - 3,
                                "Both guards must go through the door. Guard at " + guard.blockPosition());
                    }
                })
                .thenExecute(() -> passedAt[0] = helper.getLevel().getGameTime())
                .thenWaitUntil(() -> helper.assertBlockProperty(door, DoorBlock.OPEN, false))
                .thenExecute(() -> {
                    long delay = helper.getLevel().getGameTime() - passedAt[0];
                    helper.assertTrue(delay <= 100, "The door must close at most 5 seconds after the second guard, "
                            + "not " + delay + " ticks");
                })
                .thenExecute(first::discard)
                .thenExecute(second::discard)
                .thenSucceed();
    }

    /**
     * A guard with a home that it cannot reach (fenced in) waits between two path searches: at most one search for
     * each retry delay, not one search on each tick.
     */
    @GameTest(template = "arena", timeoutTicks = 200, batch = "guard_unreachable_home")
    public static void unreachableHomeDoesNotSearchAPathOnEachTick(GameTestHelper helper) {
        TestSupport.buildFloor(helper);
        BlockPos cell = new BlockPos(7, 1, 7);
        for (int dx = -1; dx <= 1; dx++) {
            for (int dz = -1; dz <= 1; dz++) {
                if (dx != 0 || dz != 0) {
                    helper.setBlock(cell.offset(dx, 0, dz), Blocks.OAK_FENCE);
                }
            }
        }
        GuardEntity guard = TestSupport.spawnGuard(helper, cell);
        guard.setVillagePos(null);
        guard.setFactionId(null);
        guard.setNightPos(null);
        // The home is outside the patrol radius, so the guard tries to go back to it.
        guard.setHomePos(helper.absolutePos(new BlockPos(-WorldConfig.PATROL_RADIUS.get(), 1, -8)));
        guard.goalSelector.getAvailableGoals().removeIf(wrapped -> wrapped.getGoal() instanceof AnchorStrollGoal);
        UnitNavigation navigation = (UnitNavigation) guard.getNavigation();
        int ticks = 100;
        helper.runAfterDelay(ticks, () -> {
            long searches = navigation.searches();
            boolean inCell = guard.blockPosition().equals(helper.absolutePos(cell));
            guard.discard();
            helper.assertTrue(inCell, "The guard must stay in its cell, found at " + guard.blockPosition());
            helper.assertTrue(searches <= ticks / 20 + 2, "At most one path search for each retry delay, found "
                    + searches + " in " + ticks + " ticks");
            helper.assertTrue(searches >= 2, "The guard must try again, found " + searches + " searches");
            helper.succeed();
        });
    }

    /**
     * A guard that watches a gate at night strolls on the heart side of its watch position only. By day, the guard
     * strolls all around its home position.
     */
    @GameTest(template = "arena", timeoutTicks = 20, batch = "guard_night_stroll")
    public static void gateWatchStrollsOnTheHeartSide(GameTestHelper helper) {
        TestSupport.buildFloor(helper);
        GuardEntity guard = TestSupport.spawnGuard(helper, new BlockPos(8, 1, 8));
        BlockPos heart = helper.absolutePos(new BlockPos(8, 1, 14));
        BlockPos watch = helper.absolutePos(new BlockPos(8, 1, 4));
        guard.setVillagePos(heart);
        guard.setHomePos(heart);
        guard.setNightPos(watch);
        Vec3 inside = Vec3.atBottomCenterOf(watch.south(2));
        Vec3 outside = Vec3.atBottomCenterOf(watch.north(2));
        long dayTime = helper.getLevel().getDayTime();
        boolean[] night = new boolean[2];
        // The level updates the sky darkness on its next tick: the checks come one tick after the time change.
        helper.startSequence()
                .thenExecute(() -> TestSupport.setDayTimeForTest(helper, 18_000L))
                .thenExecuteAfter(2, () -> {
                    night[0] = AnchorStrollGoal.accepts(guard, inside);
                    night[1] = AnchorStrollGoal.accepts(guard, outside);
                    TestSupport.setDayTimeForTest(helper, 6_000L);
                })
                .thenExecuteAfter(2, () -> {
                    boolean dayNear = AnchorStrollGoal.accepts(guard, Vec3.atBottomCenterOf(heart.north(3)));
                    TestSupport.setDayTimeForTest(helper, dayTime);
                    guard.discard();
                    helper.assertTrue(night[0], "At night, the guard strolls on the heart side of the watch position");
                    helper.assertTrue(!night[1], "At night, the guard does not stroll beyond the gate");
                    helper.assertTrue(dayNear, "By day, the guard strolls around its home position");
                })
                .thenSucceed();
    }

    /**
     * A building sign is not passable for the path finder. A guard goes through the gap of a line of signs, and does
     * not jump against a sign.
     */
    @GameTest(template = "arena", timeoutTicks = 500, batch = "guard_signs")
    public static void guardGoesAroundBuildingSigns(GameTestHelper helper) {
        TestSupport.buildFloor(helper);
        BlockState sign = ModBlocks.buildingSign(BuildingSignKind.HOUSE).defaultBlockState()
                .setValue(BuildingSignBlock.FACING, Direction.NORTH);
        for (int x = 0; x < TestSupport.ARENA_SIZE; x++) {
            if (x != 13) {
                helper.setBlock(new BlockPos(x, 1, 8), sign);
            }
        }
        helper.assertTrue(!sign.isPathfindable(PathComputationType.LAND), "A building sign must not be passable");
        GuardEntity guard = TestSupport.spawnGuard(helper, new BlockPos(4, 1, 4));
        guard.setVillagePos(null);
        guard.setFactionId(null);
        guard.setNightPos(null);
        BlockPos goal = helper.absolutePos(new BlockPos(4, 1, 13));
        // The home position is behind the signs too, so the anchor goals do not pull the guard back.
        guard.setHomePos(goal);
        helper.startSequence()
                .thenWaitUntil(() -> {
                    if (guard.getNavigation().isDone() && guard.blockPosition().getZ() < goal.getZ() - 2) {
                        guard.getNavigation().moveTo(goal.getX() + 0.5, goal.getY(), goal.getZ() + 0.5, 1.0);
                    }
                    helper.assertTrue(guard.blockPosition().getZ() >= goal.getZ() - 2,
                            "The guard must go through the gap of the signs. Guard at " + guard.blockPosition());
                })
                .thenExecute(guard::discard)
                .thenSucceed();
    }

    /**
     * A melee hit of a unit does not hurt a villager: a guard and a golem hit a villager, and the villager keeps its
     * full health. Control: a hit of a vindicator hurts a villager.
     */
    @GameTest(template = "arena", timeoutTicks = 100, batch = "guard_villager")
    public static void unitHitDoesNotHurtAVillager(GameTestHelper helper) {
        TestSupport.buildFloor(helper);
        GuardEntity guard = TestSupport.spawnGuard(helper, new BlockPos(2, 1, 2));
        FactionGolemEntity golem = TestSupport.spawnUnit(helper, ModEntities.FACTION_GOLEM.get(), new BlockPos(2, 1, 8));
        Vindicator vindicator = helper.spawn(EntityType.VINDICATOR, new BlockPos(2, 1, 14));
        Villager guarded = helper.spawn(EntityType.VILLAGER, new BlockPos(3, 1, 2));
        Villager near = helper.spawn(EntityType.VILLAGER, new BlockPos(4, 1, 8));
        Villager victim = helper.spawn(EntityType.VILLAGER, new BlockPos(3, 1, 14));
        for (var mob : List.of(guard, golem, vindicator, guarded, near, victim)) {
            mob.setNoAi(true);
        }

        helper.startSequence()
                .thenExecuteAfter(1, () -> {
                    guard.doHurtTarget(guarded);
                    golem.doHurtTarget(near);
                    vindicator.doHurtTarget(victim);
                })
                .thenExecuteAfter(5, () -> {
                    helper.assertTrue(guarded.getHealth() == guarded.getMaxHealth(),
                            "A hit of a guard must not hurt a villager, health: " + guarded.getHealth());
                    helper.assertTrue(near.getHealth() == near.getMaxHealth(),
                            "A hit of a golem must not hurt a villager, health: " + near.getHealth());
                    helper.assertTrue(victim.getHealth() < victim.getMaxHealth(),
                            "A hit of a vindicator must hurt a villager");
                })
                .thenExecute(() -> List.of(guard, golem, vindicator, guarded, near, victim).forEach(Entity::discard))
                .thenSucceed();
    }
}
