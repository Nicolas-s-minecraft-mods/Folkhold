package io.github.nicolasgoyon.folkhold.world.gametest;

import io.github.nicolasgoyon.folkhold.blocks.registry.ModBlocks;
import io.github.nicolasgoyon.folkhold.core.gametest.GameTest;
import io.github.nicolasgoyon.folkhold.core.gametest.GameTestHolder;
import io.github.nicolasgoyon.folkhold.core.sim.faction.FactionSpec;
import io.github.nicolasgoyon.folkhold.core.sim.level.Experience;
import io.github.nicolasgoyon.folkhold.core.sim.settlement.Settlement;
import io.github.nicolasgoyon.folkhold.world.FolkholdWorld;
import io.github.nicolasgoyon.folkhold.world.block.VillageHeartBlockEntity;
import io.github.nicolasgoyon.folkhold.world.config.WorldConfig;
import io.github.nicolasgoyon.folkhold.world.faction.FactionData;
import io.github.nicolasgoyon.folkhold.world.faction.ReputationData;
import io.github.nicolasgoyon.folkhold.world.settlement.LevelTables;
import io.github.nicolasgoyon.folkhold.world.settlement.SettlementLevels;
import io.github.nicolasgoyon.folkhold.world.settlement.Settlements;
import io.github.nicolasgoyon.folkhold.world.village.RaidEffects;
import io.github.nicolasgoyon.folkhold.world.village.RaidHelpers;
import io.github.nicolasgoyon.folkhold.world.village.VillageHearts;
import io.github.nicolasgoyon.folkhold.world.village.VillageRaids;
import java.util.Optional;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.gametest.framework.GameTestSequence;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.raid.Raid;
import net.minecraft.world.entity.raid.Raider;
import net.minecraft.world.level.block.Blocks;

/**
 * In-game tests for the effects of the end of a raid at a faction village ({@link RaidEffects}). Each test makes a
 * village of level {@link #LEVEL} with {@link #EXPERIENCE} experience and known stocks, and a raid at its last wave
 * (see {@link RaidRewardGameTests}). A helper kills the raider, an idle player in the raid area does nothing. The test
 * ticks the raid until its end, then waits for the effects at the next server tick. The simulation cycle, the
 * reputation for the kill of a monster and the loss for the death of the captain are off during the tests: only the
 * raid changes the values.
 */
@GameTestHolder(FolkholdWorld.MOD_ID)
public final class RaidEffectGameTests {
    private static final int LEVEL = 5;
    private static final int EXPERIENCE = 30;
    private static final int DIAMONDS = 40;
    private static final int BREAD = 3;
    /** A heart of an other village: farther from the center of the raid than the heart of the test. */
    private static final BlockPos OTHER_HEART = new BlockPos(26, 1, 28);

    private RaidEffectGameTests() {
    }

    /** The heart, the settlement and the players of a test. */
    private record Scene(VillageHeartBlockEntity heart, Settlement settlement, FactionSpec faction,
            ServerPlayer helper, ServerPlayer idle, int helperStart, int idleStart) {
    }

    /** A raid that ends in a loss: the settlement loses experience and stocks, the helper gets the fall change. */
    @GameTest(template = "arena_large", timeoutTicks = 100, batch = "raid_effect_loss")
    public static void fallenVillageLosesExperienceAndStocks(GameTestHelper helper) {
        // The center of the raid is far over the beds of the area: the raid ends in a loss.
        TestSupport.setConfigForTest(helper, WorldConfig.RAID_HEART_RADIUS, 96);
        Scene scene = scene(helper, RaidRewardGameTests.CENTER);
        ServerLevel level = helper.getLevel();
        BlockPos center = helper.absolutePos(RaidRewardGameTests.CENTER).above(RaidRewardGameTests.SKY);
        Raid[] raid = new Raid[1];
        waitForHeart(helper, scene)
                .thenExecute(() -> {
                    raid[0] = RaidRewardGameTests.raidAt(level, center);
                    killAndEnd(helper, scene, raid[0]);
                    helper.assertTrue(raid[0].isLoss(), "The raid must end in a loss");
                })
                .thenWaitUntil(() -> helper.assertTrue(RaidHelpers.isSettled(level, raid[0]),
                        "Waiting for the effects of the raid"))
                .thenExecute(() -> {
                    try {
                        int loss = RaidEffects.experienceLoss(LevelTables.get().traits(LEVEL).experience(),
                                WorldConfig.RAID_FALL_EXPERIENCE_PERCENT.get());
                        Experience.Progress expected = Experience.apply(LEVEL, EXPERIENCE, -loss, LevelTables.get());
                        assertProgress(helper, scene, expected.level(), expected.experience());
                        int percent = WorldConfig.RAID_FALL_STOCK_PERCENT.get();
                        assertStock(helper, scene, DIAMONDS - DIAMONDS * percent / 100, BREAD - BREAD * percent / 100);
                        assertReputation(helper, scene, WorldConfig.RAID_FALL_REPUTATION.get());
                    } finally {
                        end(level, raid[0], scene);
                    }
                })
                .thenSucceed();
    }

    /**
     * A raid that ends in a victory with a living garrison: the village holds, the settlement keeps its experience
     * and its stocks, the helper gets the hold change. A heart that is loaded but not in the registry (a chunk that
     * loads again) is not a broken heart.
     */
    @GameTest(template = "arena_large", timeoutTicks = 200, batch = "raid_effect_hold")
    public static void heldVillageKeepsItsProgress(GameTestHelper helper) {
        Scene scene = scene(helper, RaidRewardGameTests.HEART);
        ServerLevel level = helper.getLevel();
        BlockPos center = RaidRewardGameTests.placeVillageBed(helper);
        BlockPos heartPos = helper.absolutePos(RaidRewardGameTests.HEART);
        Raid[] raid = new Raid[1];
        waitForGarrison(helper, scene, center)
                .thenExecute(() -> {
                    raid[0] = RaidRewardGameTests.raidAt(level, center);
                    Raider pillager = RaidRewardGameTests.join(helper, raid[0], EntityType.PILLAGER);
                    helper.assertFalse(RaidHelpers.updateFall(level, raid[0]), "The village must stand at the start");
                    VillageHearts.unregister(level, heartPos);
                    boolean fallen = RaidHelpers.updateFall(level, raid[0]);
                    VillageHearts.register(level, heartPos);
                    helper.assertFalse(fallen, "A heart that is not in the registry must not be a broken heart");
                    pillager.hurtServer(helper.getLevel(), level.damageSources().playerAttack(scene.helper()), 1000.0F);
                    RaidRewardGameTests.tickToEnd(helper, raid[0]);
                    helper.assertTrue(raid[0].isVictory(), "The raid must end in a victory");
                })
                .thenWaitUntil(() -> helper.assertTrue(RaidHelpers.isSettled(level, raid[0]),
                        "Waiting for the effects of the raid"))
                .thenExecute(() -> {
                    try {
                        helper.assertTrue(VillageRaids.holds(level, raid[0]), "The village must hold");
                        assertProgress(helper, scene, LEVEL, EXPERIENCE);
                        assertStock(helper, scene, DIAMONDS, BREAD);
                        assertReputation(helper, scene, WorldConfig.RAID_HOLD_REPUTATION.get());
                    } finally {
                        end(level, raid[0], scene);
                    }
                })
                .thenSucceed();
    }

    /**
     * A raid keeps the heart of its village. A heart of an other village with no garrison is near the raid, and the
     * heart of the raid is not in the registry for some ticks: the raid does not take the other heart, and the village
     * does not fall.
     */
    @GameTest(template = "arena_large", timeoutTicks = 200, batch = "raid_effect_other_heart")
    public static void raidKeepsTheHeartOfItsVillage(GameTestHelper helper) {
        Scene scene = scene(helper, RaidRewardGameTests.HEART);
        ServerLevel level = helper.getLevel();
        BlockPos center = RaidRewardGameTests.placeVillageBed(helper);
        BlockPos heartPos = helper.absolutePos(RaidRewardGameTests.HEART);
        BlockPos otherPos = helper.absolutePos(OTHER_HEART);
        Raid[] raid = new Raid[1];
        waitForGarrison(helper, scene, center)
                .thenExecute(() -> {
                    raid[0] = RaidRewardGameTests.raidAt(level, center);
                    RaidRewardGameTests.join(helper, raid[0], EntityType.PILLAGER);
                    helper.assertFalse(RaidHelpers.updateFall(level, raid[0]), "The village must stand at the start");
                    helper.setBlock(OTHER_HEART, ModBlocks.VILLAGE_HEART.get());
                    VillageHearts.register(level, otherPos);
                    VillageHearts.unregister(level, heartPos);
                    try {
                        VillageHeartBlockEntity other = (VillageHeartBlockEntity) helper.getLevel()
                                .getBlockEntity(helper.absolutePos(OTHER_HEART));
                        helper.assertTrue(other.getGarrison().aliveCount() == 0,
                                "The other heart must have no garrison");
                        helper.assertTrue(VillageRaids.heartOf(raid[0], level).equals(Optional.of(otherPos)),
                                "The other heart must be the nearest registered heart");
                        helper.assertFalse(RaidHelpers.updateFall(level, raid[0]),
                                "The raid must keep its heart when the heart is not in the registry");
                    } catch (RuntimeException e) {
                        VillageHearts.register(level, heartPos);
                        end(level, raid[0], scene);
                        helper.setBlock(OTHER_HEART, Blocks.AIR);
                        throw e;
                    }
                })
                .thenIdle(5)
                .thenExecute(() -> {
                    VillageHearts.unregister(level, heartPos);
                    boolean fallen = RaidHelpers.updateFall(level, raid[0]);
                    VillageHearts.register(level, heartPos);
                    try {
                        helper.assertFalse(fallen, "The village must not fall after some ticks");
                    } finally {
                        end(level, raid[0], scene);
                        helper.setBlock(OTHER_HEART, Blocks.AIR);
                    }
                })
                .thenSucceed();
    }

    /**
     * The garrison has no living unit at the start of the raid, and the helper kills the raiders: the raid ends in a
     * victory, but the village falls. The heart stands, thus the settlement keeps its experience and its stocks. The
     * helper gets the fall change and no reward.
     */
    @GameTest(template = "arena_large", timeoutTicks = 200, batch = "raid_effect_saved")
    public static void victoryWithNoGarrisonKeepsTheProgress(GameTestHelper helper) {
        Scene scene = scene(helper, RaidRewardGameTests.HEART);
        ServerLevel level = helper.getLevel();
        BlockPos center = RaidRewardGameTests.placeVillageBed(helper);
        Raid[] raid = new Raid[1];
        waitForGarrison(helper, scene, center)
                .thenExecute(() -> scene.heart().getUnits().forEach(unit -> unit.kill(helper.getLevel())))
                .thenWaitUntil(() -> helper.assertTrue(scene.heart().getGarrison().aliveCount() == 0,
                        "Waiting for the death of the garrison"))
                .thenExecute(() -> {
                    raid[0] = RaidRewardGameTests.raidAt(level, center);
                    Raider pillager = RaidRewardGameTests.join(helper, raid[0], EntityType.PILLAGER);
                    helper.assertTrue(RaidHelpers.updateFall(level, raid[0]), "The village must fall at the start");
                    pillager.hurtServer(helper.getLevel(), level.damageSources().playerAttack(scene.helper()), 1000.0F);
                    RaidRewardGameTests.tickToEnd(helper, raid[0]);
                    helper.assertTrue(raid[0].isVictory(), "The raid must end in a victory");
                })
                .thenWaitUntil(() -> helper.assertTrue(RaidHelpers.isSettled(level, raid[0]),
                        "Waiting for the effects of the raid"))
                .thenExecute(() -> {
                    try {
                        helper.assertFalse(VillageRaids.holds(level, raid[0]), "The village must fall");
                        assertProgress(helper, scene, LEVEL, EXPERIENCE);
                        assertStock(helper, scene, DIAMONDS, BREAD);
                        assertReputation(helper, scene, WorldConfig.RAID_FALL_REPUTATION.get());
                        helper.assertFalse(scene.helper().hasEffect(MobEffects.HERO_OF_THE_VILLAGE),
                                "The helper must not get Hero of the Village after the fall");
                    } finally {
                        end(level, raid[0], scene);
                    }
                })
                .thenSucceed();
    }

    /**
     * A record that starts for a raid that is over (as a raider that loads after a restart in the 30 seconds after a
     * loss) applies no effect: the settlement keeps its experience and its stocks.
     */
    @GameTest(template = "arena_large", timeoutTicks = 100, batch = "raid_effect_once")
    public static void raidThatIsOverAppliesNoEffect(GameTestHelper helper) {
        TestSupport.setConfigForTest(helper, WorldConfig.RAID_HEART_RADIUS, 96);
        Scene scene = scene(helper, RaidRewardGameTests.CENTER);
        ServerLevel level = helper.getLevel();
        BlockPos center = helper.absolutePos(RaidRewardGameTests.CENTER).above(RaidRewardGameTests.SKY);
        Raid[] raid = new Raid[1];
        waitForHeart(helper, scene)
                .thenExecute(() -> {
                    raid[0] = RaidRewardGameTests.raidAt(level, center);
                    RaidRewardGameTests.tickToEnd(helper, raid[0]);
                    helper.assertTrue(raid[0].isLoss(), "The raid must end in a loss");
                    RaidHelpers.track(level, raid[0]);
                    helper.assertTrue(RaidHelpers.isSettled(level, raid[0]), "The record must start as settled");
                })
                .thenIdle(5)
                .thenExecute(() -> {
                    try {
                        assertProgress(helper, scene, LEVEL, EXPERIENCE);
                        assertStock(helper, scene, DIAMONDS, BREAD);
                        assertReputation(helper, scene, 0);
                    } finally {
                        end(level, raid[0], scene);
                    }
                })
                .thenSucceed();
    }

    /**
     * Two raids end in a loss within the cooldown: the settlement pays the fall penalty one time. The helper gets the
     * fall change of each raid.
     */
    @GameTest(template = "arena_large", timeoutTicks = 200, batch = "raid_effect_cooldown")
    public static void secondFallInTheCooldownPaysNoPenalty(GameTestHelper helper) {
        TestSupport.setConfigForTest(helper, WorldConfig.RAID_HEART_RADIUS, 96);
        TestSupport.setConfigForTest(helper, WorldConfig.RAID_FALL_COOLDOWN_TICKS, 24000);
        Scene scene = scene(helper, RaidRewardGameTests.CENTER);
        ServerLevel level = helper.getLevel();
        BlockPos center = helper.absolutePos(RaidRewardGameTests.CENTER).above(RaidRewardGameTests.SKY);
        Raid[] raid = new Raid[2];
        int percent = WorldConfig.RAID_FALL_STOCK_PERCENT.get();
        int diamonds = DIAMONDS - DIAMONDS * percent / 100;
        waitForHeart(helper, scene)
                .thenExecute(() -> {
                    raid[0] = RaidRewardGameTests.raidAt(level, center);
                    killAndEnd(helper, scene, raid[0]);
                    helper.assertTrue(raid[0].isLoss(), "The first raid must end in a loss");
                })
                .thenWaitUntil(() -> helper.assertTrue(RaidHelpers.isSettled(level, raid[0]),
                        "Waiting for the effects of the first raid"))
                .thenExecute(() -> {
                    helper.assertTrue(scene.settlement().lastFallPenalty() != Settlement.NO_FALL_PENALTY,
                            "The first fall must set the time of the penalty");
                    assertStock(helper, scene, diamonds, BREAD);
                    stop(raid[0]);
                    raid[1] = RaidRewardGameTests.raidAt(level, center);
                    killAndEnd(helper, scene, raid[1]);
                    helper.assertTrue(raid[1].isLoss(), "The second raid must end in a loss");
                })
                .thenWaitUntil(() -> helper.assertTrue(RaidHelpers.isSettled(level, raid[1]),
                        "Waiting for the effects of the second raid"))
                .thenExecute(() -> {
                    try {
                        int loss = RaidEffects.experienceLoss(LevelTables.get().traits(LEVEL).experience(),
                                WorldConfig.RAID_FALL_EXPERIENCE_PERCENT.get());
                        Experience.Progress expected = Experience.apply(LEVEL, EXPERIENCE, -loss, LevelTables.get());
                        assertProgress(helper, scene, expected.level(), expected.experience());
                        assertStock(helper, scene, diamonds, BREAD);
                        assertReputation(helper, scene, 2 * WorldConfig.RAID_FALL_REPUTATION.get());
                    } finally {
                        stop(raid[0]);
                        end(level, raid[1], scene);
                    }
                })
                .thenSucceed();
    }

    /**
     * A raid ends in a loss with a small population and some bread in the stocks: the food loses its part, as the
     * other items. The stock loss keeps no food for the population.
     */
    @GameTest(template = "arena_large", timeoutTicks = 100, batch = "raid_effect_food")
    public static void fallRemovesThePartOfTheFood(GameTestHelper helper) {
        TestSupport.setConfigForTest(helper, WorldConfig.RAID_HEART_RADIUS, 96);
        Scene scene = scene(helper, RaidRewardGameTests.CENTER);
        ServerLevel level = helper.getLevel();
        BlockPos center = helper.absolutePos(RaidRewardGameTests.CENTER).above(RaidRewardGameTests.SKY);
        int bread = 12;
        scene.settlement().economy().setPopulation(5);
        scene.settlement().economy().stock().set("minecraft:bread", bread);
        Raid[] raid = new Raid[1];
        waitForHeart(helper, scene)
                .thenExecute(() -> {
                    raid[0] = RaidRewardGameTests.raidAt(level, center);
                    killAndEnd(helper, scene, raid[0]);
                    helper.assertTrue(raid[0].isLoss(), "The raid must end in a loss");
                })
                .thenWaitUntil(() -> helper.assertTrue(RaidHelpers.isSettled(level, raid[0]),
                        "Waiting for the effects of the raid"))
                .thenExecute(() -> {
                    try {
                        int percent = WorldConfig.RAID_FALL_STOCK_PERCENT.get();
                        assertStock(helper, scene, DIAMONDS - DIAMONDS * percent / 100, bread - bread * percent / 100);
                    } finally {
                        end(level, raid[0], scene);
                    }
                })
                .thenSucceed();
    }

    /** Stops a raid and removes its raiders. The heart stays in the registry. */
    private static void stop(Raid raid) {
        raid.getAllRaiders().forEach(Raider::discard);
        raid.stop();
    }

    /** Makes the village and the players of a test, with the heart at a relative position. */
    private static Scene scene(GameTestHelper helper, BlockPos heartPos) {
        TestSupport.sweep(helper);
        TestSupport.setConfigForTest(helper, WorldConfig.SIMULATION_INTERVAL_TICKS, 72000);
        TestSupport.setConfigForTest(helper, WorldConfig.REPUTATION_KILL_MONSTER, 0);
        TestSupport.setConfigForTest(helper, WorldConfig.LEVEL_CAPTAIN_DEATH_LOSS, 0);
        MinecraftServer server = helper.getLevel().getServer();
        helper.setBlock(heartPos, ModBlocks.VILLAGE_HEART.get());
        VillageHeartBlockEntity heart = (VillageHeartBlockEntity) helper.getLevel()
                .getBlockEntity(helper.absolutePos(heartPos));
        TestSupport.setLevel(helper, heart, LEVEL);
        Settlement settlement = Settlements.of(server, heart).orElseThrow();
        SettlementLevels.setProgress(server, settlement, LEVEL, EXPERIENCE);
        settlement.setLastFallPenalty(Settlement.NO_FALL_PENALTY);
        TestSupport.emptyStock(settlement);
        settlement.economy().stock().set("minecraft:diamond", DIAMONDS);
        settlement.economy().stock().set("minecraft:bread", BREAD);
        FactionSpec faction = FactionData.get(server).byId(settlement.factionId()).orElseThrow();
        ServerPlayer helperPlayer = RaidRewardGameTests.playerAt(helper, new BlockPos(12, 1, 20));
        ServerPlayer idle = RaidRewardGameTests.playerAt(helper, new BlockPos(20, 1, 20));
        return new Scene(heart, settlement, faction, helperPlayer, idle, reputation(server, faction, helperPlayer),
                reputation(server, faction, idle));
    }

    /** Waits for the registration of the heart: a raid finds its village after the first tick of the heart. */
    private static GameTestSequence waitForHeart(GameTestHelper helper, Scene scene) {
        return helper.startSequence().thenWaitUntil(() -> helper.assertTrue(
                VillageHearts.findNearest(helper.getLevel(), scene.heart().getBlockPos(), 1.0).isPresent(),
                "Waiting for the registration of the heart"));
    }

    /** Waits for the village of the bed, the registration of the heart and its full garrison. */
    private static GameTestSequence waitForGarrison(GameTestHelper helper, Scene scene, BlockPos center) {
        return waitForHeart(helper, scene).thenWaitUntil(() -> {
            ServerLevel level = helper.getLevel();
            helper.assertTrue(level.isVillage(center), "Waiting for the village of the bed");
            scene.heart().ensureGarrison(level.getGameTime());
            int alive = scene.heart().getGarrison().aliveCount();
            helper.assertTrue(alive > 0 && scene.heart().getUnits().size() == alive, "Waiting for the garrison");
        });
    }

    /** A raider joins the raid, the helper kills it, and the raid ticks until its end. */
    private static void killAndEnd(GameTestHelper helper, Scene scene, Raid raid) {
        Raider pillager = RaidRewardGameTests.join(helper, raid, EntityType.PILLAGER);
        pillager.hurtServer(helper.getLevel(), helper.getLevel().damageSources().playerAttack(scene.helper()), 1000.0F);
        helper.assertTrue(RaidHelpers.helps(helper.getLevel(), raid, scene.helper().getUUID()), "The helper must help");
        RaidRewardGameTests.tickToEnd(helper, raid);
    }

    private static void assertProgress(GameTestHelper helper, Scene scene, int level, int experience) {
        helper.assertTrue(scene.settlement().level() == level && scene.settlement().experience() == experience,
                "The settlement must have level " + level + " and experience " + experience + ": level "
                        + scene.settlement().level() + ", experience " + scene.settlement().experience());
    }

    private static void assertStock(GameTestHelper helper, Scene scene, int diamonds, int bread) {
        int diamondCount = scene.settlement().economy().stock().count("minecraft:diamond");
        int breadCount = scene.settlement().economy().stock().count("minecraft:bread");
        helper.assertTrue(diamondCount == diamonds && breadCount == bread, "The stock must have " + diamonds
                + " diamonds and " + bread + " bread: " + diamondCount + " and " + breadCount);
    }

    /** The helper gets the change with the faction, the idle player gets no change. */
    private static void assertReputation(GameTestHelper helper, Scene scene, int change) {
        MinecraftServer server = helper.getLevel().getServer();
        int helperChange = reputation(server, scene.faction(), scene.helper()) - scene.helperStart();
        int idleChange = reputation(server, scene.faction(), scene.idle()) - scene.idleStart();
        helper.assertTrue(helperChange == change, "The helper must get " + change + ": " + helperChange);
        helper.assertTrue(idleChange == 0, "The idle player must get no change: " + idleChange);
    }

    private static int reputation(MinecraftServer server, FactionSpec faction, ServerPlayer player) {
        return ReputationData.get(server).get(player.getUUID()).faction(faction);
    }

    private static void end(ServerLevel level, Raid raid, Scene scene) {
        RaidRewardGameTests.end(level, raid, raid.getCenter());
        scene.heart().getUnits().forEach(LivingEntity::discard);
    }
}
