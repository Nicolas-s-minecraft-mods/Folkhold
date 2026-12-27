package io.github.nicolasgoyon.folkhold.world.gametest;

import io.github.nicolasgoyon.folkhold.core.gametest.GameTest;
import io.github.nicolasgoyon.folkhold.core.gametest.GameTestHolder;
import io.github.nicolasgoyon.folkhold.world.FolkholdWorld;
import io.github.nicolasgoyon.folkhold.world.entity.GuardEntity;
import io.github.nicolasgoyon.folkhold.world.village.RaidHunts;
import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.raid.Raid;
import net.minecraft.world.entity.raid.Raider;

/** In-game test of the hunt of the last raiders of a raid ({@link RaidHunts}). */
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

        helper.assertTrue(RaidHunts.hunt(List.of(guard), raid) == 0 && guard.getTarget() == null,
                "A new raider must not be a target of the hunt");
        raider.tickCount = RaidHunts.RAIDER_AGE;
        helper.assertTrue(RaidHunts.hunt(List.of(guard), raid) == 1 && guard.getTarget() == raider,
                "The guard must hunt the last raider: " + guard.getTarget());

        TestSupport.succeedWhenAndRemove(helper, () -> helper.assertTrue(!raider.isAlive(),
                "The guard must kill the last raider"), guard);
    }
}
