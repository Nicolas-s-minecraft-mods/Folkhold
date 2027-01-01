package io.github.nicolasgoyon.folkhold.world.gametest;

import io.github.nicolasgoyon.folkhold.core.gametest.GameTest;
import io.github.nicolasgoyon.folkhold.core.gametest.GameTestHolder;
import io.github.nicolasgoyon.folkhold.world.FolkholdWorld;
import io.github.nicolasgoyon.folkhold.world.entity.FactionUnit;
import io.github.nicolasgoyon.folkhold.world.entity.GuardEntity;
import io.github.nicolasgoyon.folkhold.world.village.RaidHunts;
import io.github.nicolasgoyon.folkhold.world.village.VillageWalls;
import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.raid.Raid;
import net.minecraft.world.entity.raid.Raider;
import net.minecraft.world.level.block.Blocks;

/** In-game tests of the moves of the garrison during a raid ({@link RaidHunts}). */
@GameTestHolder(FolkholdWorld.MOD_ID)
public final class RaidHuntGameTests {
    private RaidHuntGameTests() {
    }

    /**
     * A guard with no target gets the raider of the raid as target, but not while the raider is new. The raider stands
     * still, and the guard kills it.
     */
    @GameTest(template = "arena", timeoutTicks = 600, batch = "raid_hunt")
    public static void aGuardHuntsTheLastRaider(GameTestHelper helper) {
        TestSupport.buildFloor(helper);
        GuardEntity guard = TestSupport.spawnGuard(helper, new BlockPos(3, 1, 3));
        Raid raid = RaidRewardGameTests.raidAt(helper.getLevel(), helper.absolutePos(new BlockPos(8, 1, 8)));
        Raider raider = helper.spawn(EntityType.VINDICATOR, new BlockPos(12, 1, 12));
        raider.setNoAi(true);
        raid.joinRaid(helper.getLevel(), 1, raider, null, true);
        TestSupport.atTestEnd(helper, () -> {
            raider.discard();
            raid.stop();
        });

        VillageWalls noWalls = new VillageWalls(helper.absolutePos(new BlockPos(8, 1, 8)), List.of());
        helper.assertTrue(RaidHunts.hunt(List.of(guard), raid, noWalls, true) == 0 && guard.getTarget() == null,
                "A new raider must not be a target of the hunt");
        raider.tickCount = RaidHunts.RAIDER_AGE;
        helper.assertTrue(RaidHunts.hunt(List.of(guard), raid, noWalls, true) == 1 && guard.getTarget() == raider,
                "The guard must hunt the last raider: " + guard.getTarget());

        TestSupport.succeedWhenAndRemove(helper, () -> helper.assertTrue(!raider.isAlive(),
                "The guard must kill the last raider"), guard);
    }

    /** A raider stands on a lamp post of 2 fences: it has no way down. The guard hits it from the ground. */
    @GameTest(template = "arena", timeoutTicks = 600, batch = "raid_post")
    public static void aGuardHitsARaiderOnALampPost(GameTestHelper helper) {
        TestSupport.buildFloor(helper);
        helper.setBlock(new BlockPos(8, 1, 8), Blocks.OAK_FENCE);
        helper.setBlock(new BlockPos(8, 2, 8), Blocks.OAK_FENCE);
        // The head of the raider goes into the roof of the arena.
        helper.setBlock(new BlockPos(8, 5, 8), Blocks.AIR);
        Raider raider = helper.spawn(EntityType.PILLAGER, new BlockPos(8, 3, 8));
        raider.setNoAi(true);
        raider.setPos(raider.getX(), raider.getY() + 0.5, raider.getZ());
        GuardEntity guard = TestSupport.spawnGuard(helper, new BlockPos(3, 1, 3));
        guard.setTarget(raider);
        TestSupport.atTestEnd(helper, raider::discard);

        TestSupport.succeedWhenAndRemove(helper, () -> helper.assertTrue(!raider.isAlive(),
                "The guard must kill the raider on the post"), guard);
    }

    /**
     * A rallied guard goes to the rally position. It leaves a raider that is far from this position and from the guard,
     * and accepts the raider when the rally position is near the raider, or when the call ends.
     */
    @GameTest(template = "arena", timeoutTicks = 400, batch = "raid_rally")
    public static void aRalliedGuardStaysAtTheRallyPosition(GameTestHelper helper) {
        TestSupport.buildFloor(helper);
        GuardEntity guard = TestSupport.spawnGuard(helper, new BlockPos(2, 1, 2));
        Raider raider = helper.spawn(EntityType.VINDICATOR, new BlockPos(13, 1, 13));
        raider.setNoAi(true);

        guard.rally(guard.blockPosition().offset(-(int) FactionUnit.RALLY_RANGE, 0, 0), 100);
        helper.assertTrue(!guard.canTargetFromHome(raider),
                "The guard must leave a raider far from the rally position");
        guard.rally(guard.blockPosition(), 0);
        helper.assertTrue(!guard.isRallied() && guard.canTargetFromHome(raider),
                "A guard with no call must accept the raider");
        BlockPos rally = helper.absolutePos(new BlockPos(13, 1, 2));
        guard.rally(rally, 400);
        helper.assertTrue(guard.canTargetFromHome(raider), "The guard must accept a raider near the rally position");
        raider.discard();

        TestSupport.succeedWhenAndRemove(helper, () -> helper.assertTrue(
                guard.blockPosition().closerThan(rally, guard.getAnchorRadius() + 1.0),
                "The guard must go to the rally position"), guard);
    }
}
