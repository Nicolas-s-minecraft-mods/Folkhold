package io.github.nicolasgoyon.folkhold.world.gametest;

import io.github.nicolasgoyon.folkhold.blocks.registry.ModBlocks;
import io.github.nicolasgoyon.folkhold.core.gametest.GameTest;
import io.github.nicolasgoyon.folkhold.core.gametest.GameTestHolder;
import io.github.nicolasgoyon.folkhold.world.FolkholdWorld;
import io.github.nicolasgoyon.folkhold.world.block.VillageHeartBlockEntity;
import io.github.nicolasgoyon.folkhold.world.config.WorldConfig;
import io.github.nicolasgoyon.folkhold.world.entity.FactionUnit;
import io.github.nicolasgoyon.folkhold.world.entity.GuardEntity;
import io.github.nicolasgoyon.folkhold.world.faction.ReputationData;
import io.github.nicolasgoyon.folkhold.world.network.VillageHeartPayload;
import io.github.nicolasgoyon.folkhold.world.network.VillageInfoPayload;
import io.github.nicolasgoyon.folkhold.world.village.GarrisonRole;
import io.github.nicolasgoyon.folkhold.world.village.VillageInfo;
import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.network.chat.contents.TranslatableContents;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.Vec3;

/**
 * In-game tests for the behavior of the units from the player reputation. See {@link TestSupport}.
 */
@GameTestHolder(FolkholdWorld.MOD_ID)
public final class BehaviorGameTests {
    private static final BlockPos HEART = new BlockPos(8, 1, 8);

    private BehaviorGameTests() {
    }

    /** A village with a faction, one guard of the village and a survival player with the given reputation. */
    private record Scene(VillageHeartBlockEntity heart, GuardEntity guard, ServerPlayer player) {
        void remove(GameTestHelper helper) {
            guard.discard();
            helper.getLevel().getServer().getPlayerList().remove(player);
        }
    }

    private static Scene scene(GameTestHelper helper, int reputation) {
        TestSupport.buildFloor(helper);
        helper.setBlock(HEART, ModBlocks.VILLAGE_HEART.get());
        VillageHeartBlockEntity heart = (VillageHeartBlockEntity) helper.getLevel()
                .getBlockEntity(helper.absolutePos(HEART));
        heart.ensureSettlement();
        GuardEntity guard = TestSupport.spawnGuard(helper, new BlockPos(3, 1, 3));
        guard.setVillagePos(helper.absolutePos(HEART));
        guard.setFactionId(heart.getFactionId());
        ServerPlayer player = TestSupport.mockPlayer(helper);
        player.setGameMode(GameType.SURVIVAL);
        Vec3 pos = helper.absoluteVec(new Vec3(7.5, 1.0, 3.5));
        player.snapTo(pos.x, pos.y, pos.z);
        ReputationData data = ReputationData.get(helper.getLevel().getServer());
        data.get(player.getUUID()).setFaction(heart.getFactionId(), reputation);
        return new Scene(heart, guard, player);
    }

    /** Units attack a hostile player on sight. */
    @GameTest(template = "arena", timeoutTicks = 200, batch = "behavior_hostile")
    public static void unitsAttackHostilePlayer(GameTestHelper helper) {
        Scene scene = scene(helper, -500);
        helper.startSequence()
                .thenWaitUntil(() -> helper.assertTrue(scene.guard().getTarget() == scene.player(),
                        "The guard must target the hostile player"))
                .thenExecute(() -> scene.remove(helper))
                .thenSucceed();
    }

    /** Units do not attack a friendly player, also after an accidental hit. */
    @GameTest(template = "arena", timeoutTicks = 200, batch = "behavior_friend")
    public static void unitsIgnoreFriendlyPlayer(GameTestHelper helper) {
        Scene scene = scene(helper, 500);
        helper.startSequence()
                .thenIdle(5)
                .thenExecute(() -> scene.guard().hurtServer(helper.getLevel(),
                        helper.getLevel().damageSources().playerAttack(scene.player()), 1.0F))
                .thenIdle(60)
                .thenExecute(() -> {
                    boolean targeted = scene.guard().getTarget() == scene.player();
                    scene.remove(helper);
                    helper.assertTrue(!targeted, "The guard must not target a friendly player");
                })
                .thenSucceed();
    }

    /** A neutral player gets a warning for the first offense. The units attack after the second offense. */
    @GameTest(template = "arena", timeoutTicks = 100, batch = "behavior_neutral")
    public static void neutralPlayerIsWarnedThenAttacked(GameTestHelper helper) {
        Scene scene = scene(helper, 0);
        scene.heart().recordOffense(scene.player());
        boolean warnedOnly = scene.heart().offenseCount(scene.player()) == 1 && scene.guard().getTarget() == null;
        scene.heart().recordOffense(scene.player());
        boolean attacked = scene.guard().getTarget() == scene.player();
        scene.remove(helper);

        helper.assertTrue(warnedOnly, "The first offense must give only a warning");
        helper.assertTrue(attacked, "The second offense must make the guard attack");
        helper.succeed();
    }

    /** After an attack on the village, a unit that did not see the attack also attacks the player on sight. */
    @GameTest(template = "arena", timeoutTicks = 200, batch = "behavior_village_hostility")
    public static void villageAttacksOffenderOnSight(GameTestHelper helper) {
        Scene scene = scene(helper, 0);
        scene.heart().recordOffense(scene.player());
        scene.heart().recordOffense(scene.player());
        GuardEntity other = TestSupport.spawnGuard(helper, new BlockPos(12, 1, 12));
        other.setVillagePos(helper.absolutePos(HEART));
        other.setFactionId(scene.heart().getFactionId());
        helper.startSequence()
                .thenWaitUntil(() -> helper.assertTrue(other.getTarget() == scene.player(),
                        "A unit of the village must attack the player that attacked the village"))
                .thenExecute(() -> {
                    other.discard();
                    scene.remove(helper);
                })
                .thenSucceed();
    }

    /** The chase area is around the village heart, with the chase radius. */
    @GameTest(template = "arena", timeoutTicks = 20, batch = "behavior_chase_area")
    public static void chaseAreaIsAroundTheVillage(GameTestHelper helper) {
        Scene scene = scene(helper, 0);
        BlockPos heart = helper.absolutePos(HEART);
        int radius = WorldConfig.CHASE_RADIUS.get();
        boolean near = scene.guard().isInChaseArea(heart.offset(radius / 2, 0, 0));
        boolean far = scene.guard().isInChaseArea(heart.offset(radius + 8, 0, 0));
        scene.remove(helper);

        helper.assertTrue(near, "A position in the chase radius must be in the chase area");
        helper.assertTrue(!far, "A position outside the chase radius must not be in the chase area");
        helper.succeed();
    }

    /**
     * Deep water is out of the chase area: a target that swims away from an island or a coast is safe. Shallow water
     * stays in the area.
     */
    @GameTest(template = "arena", timeoutTicks = 20, batch = "behavior_chase_area")
    public static void deepWaterIsOutOfTheChaseArea(GameTestHelper helper) {
        Scene scene = scene(helper, 0);
        BlockPos deep = new BlockPos(3, 1 + FactionUnit.DEEP_WATER - 1, 3);
        BlockPos shallow = new BlockPos(5, 2, 3);
        for (int y = 1; y <= deep.getY(); y++) {
            helper.setBlock(new BlockPos(deep.getX(), y, deep.getZ()), Blocks.WATER);
        }
        helper.setBlock(shallow, Blocks.WATER);
        helper.setBlock(shallow.below(), Blocks.WATER);
        boolean inDeep = scene.guard().isInChaseArea(helper.absolutePos(deep));
        boolean inShallow = scene.guard().isInChaseArea(helper.absolutePos(shallow));
        scene.remove(helper);

        helper.assertTrue(!inDeep, "Deep water must be out of the chase area");
        helper.assertTrue(inShallow, "Shallow water must be in the chase area");
        helper.succeed();
    }

    /** A village with a faction gets a name from the culture of the faction. The name does not change. */
    @GameTest(template = "arena", timeoutTicks = 20, batch = "behavior_village_name")
    public static void villageHasStableName(GameTestHelper helper) {
        Scene scene = scene(helper, 0);
        String first = scene.heart().getVillageName();
        String second = scene.heart().getVillageName();
        scene.remove(helper);

        helper.assertTrue(first != null && !first.isEmpty(), "A village with a faction must have a name");
        helper.assertTrue(first.equals(second), "The village name must not change");
        helper.succeed();
    }

    /**
     * The village heart screen gives the player part (welcome, reputation, four services, advice) and the village,
     * garrison, economy (with the market first) and jobs sections, with the village name. The village section has the
     * next level and the claimed chunks.
     */
    @GameTest(template = "arena", timeoutTicks = 20, batch = "behavior_village_info")
    public static void villageInfoHasAllSections(GameTestHelper helper) {
        Scene scene = scene(helper, 0);
        ReputationData.get(helper.getLevel().getServer()).get(scene.player().getUUID())
                .setVillage(scene.heart().getVillageId().toString(), 0);
        VillageHeartPayload info = VillageInfo.build(scene.heart(), scene.player());
        String name = scene.heart().getVillageName();
        scene.remove(helper);

        helper.assertTrue(info.title().getString().equals(name), "The title must be the village name");
        helper.assertTrue(info.sections().size() == 4, "Expected 4 sections, found " + info.sections().size());
        List<String> villageRows = info.sections().get(0).rows().stream()
                .map(row -> row.label().getContents() instanceof TranslatableContents label ? label.getKey() : "")
                .toList();
        helper.assertTrue(villageRows.contains("screen.folkhold_world.village_heart.next_level")
                && villageRows.contains("screen.folkhold_world.village_heart.claimed_chunks"),
                "The village section must have the next level and the claimed chunks: " + villageRows);
        helper.assertTrue(info.sections().get(3).heading().getContents() instanceof TranslatableContents jobs
                && jobs.getKey().equals("screen.folkhold_world.village_heart.jobs"),
                "The fourth section must be the jobs section");
        helper.assertTrue(info.sections().get(2).rows().get(0).label().getContents()
                instanceof TranslatableContents market
                && market.getKey().equals("screen.folkhold_world.village_heart.market"),
                "The economy section must start with the market");
        helper.assertTrue(info.sections().get(1).rows().size() == GarrisonRole.values().length
                && info.sections().get(1).rows().stream()
                        .allMatch(row -> row.meterKind() == VillageInfoPayload.METER_SEGMENTS),
                "The garrison section must have one row with segments for each role");
        helper.assertTrue(info.services().size() == 4, "Expected 4 services, found " + info.services().size());
        helper.assertTrue(!info.welcome().getString().isEmpty() && !info.advice().getString().isEmpty(),
                "The player part must have a welcome and an advice");
        helper.assertTrue(info.playerTier().equals("neutral") && info.reputation() == 0,
                "The player has the neutral tier: " + info.playerTier());
        helper.succeed();
    }
}
