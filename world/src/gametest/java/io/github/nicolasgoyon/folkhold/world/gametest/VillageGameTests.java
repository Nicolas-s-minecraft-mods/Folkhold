package io.github.nicolasgoyon.folkhold.world.gametest;

import io.github.nicolasgoyon.folkhold.blocks.registry.ModBlocks;
import io.github.nicolasgoyon.folkhold.core.gametest.GameTest;
import io.github.nicolasgoyon.folkhold.core.gametest.GameTestHolder;
import io.github.nicolasgoyon.folkhold.world.FolkholdWorld;
import io.github.nicolasgoyon.folkhold.world.block.VillageHeartBlockEntity;
import io.github.nicolasgoyon.folkhold.world.config.WorldConfig;
import io.github.nicolasgoyon.folkhold.world.entity.GuardEntity;
import io.github.nicolasgoyon.folkhold.world.village.AlertState;
import io.github.nicolasgoyon.folkhold.world.village.VillageHearts;
import io.github.nicolasgoyon.folkhold.world.village.VillageSpawnProtection;
import java.util.Optional;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.attributes.AttributeInstance;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.animal.pig.Pig;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.levelgen.structure.BoundingBox;

/**
 * In-game tests for the village heart. See {@link TestSupport} for the templates and the helpers.
 */
@GameTestHolder(FolkholdWorld.MOD_ID)
public final class VillageGameTests {
    private static final BlockPos HEART = new BlockPos(8, 1, 8);

    private VillageGameTests() {
    }

    /** Places the heart, then waits until the heart is in the list of loaded hearts. */
    private static void placeHeartAndWait(GameTestHelper helper, Runnable then) {
        TestSupport.buildFloor(helper);
        helper.setBlock(HEART, ModBlocks.VILLAGE_HEART.get());
        BlockPos heartPos = helper.absolutePos(HEART);
        helper.startSequence()
                .thenWaitUntil(() -> helper.assertTrue(
                        VillageHearts.findNearest(helper.getLevel(), heartPos, 1.0).isPresent(),
                        "The heart is not registered"))
                .thenExecute(then)
                .thenSucceed();
    }

    /** A guard that spawns near a heart joins the village of this heart. */
    @GameTest(template = "arena", timeoutTicks = 100, batch = "village_link")
    public static void guardJoinsNearestVillage(GameTestHelper helper) {
        BlockPos heartPos = helper.absolutePos(HEART);
        placeHeartAndWait(helper, () -> {
            GuardEntity guard = TestSupport.spawnGuard(helper, new BlockPos(3, 1, 3));
            boolean linked = heartPos.equals(guard.getVillagePos());
            guard.discard();
            helper.assertTrue(linked, "The guard must join the village of the heart at " + heartPos);
        });
    }

    /** Hostile monsters cannot spawn naturally near a heart. */
    @GameTest(template = "arena", timeoutTicks = 100, batch = "village_spawn")
    public static void heartBlocksMonsterSpawnNearby(GameTestHelper helper) {
        BlockPos heartPos = helper.absolutePos(HEART);
        placeHeartAndWait(helper, () -> {
            helper.assertTrue(VillageSpawnProtection.isProtected(helper.getLevel(),
                    heartPos.getX() + 10, heartPos.getY(), heartPos.getZ()),
                    "A position near the heart must be protected");
            helper.assertTrue(!VillageSpawnProtection.isProtected(helper.getLevel(),
                    heartPos.getX() + 1000, heartPos.getY(), heartPos.getZ()), "A far position must not be protected");
        });
    }

    /**
     * Hostile monsters cannot spawn naturally in the structure area of a heart, also out of the spawn protection
     * radius. The test registers a heart with a structure area of 300 blocks to the east, as the wall of a city.
     */
    @GameTest(template = "arena", timeoutTicks = 100, batch = "village_spawn_structure_area")
    public static void structureAreaBlocksMonsterSpawn(GameTestHelper helper) {
        ServerLevel level = helper.getLevel();
        BlockPos heart = helper.absolutePos(HEART);
        int radius = WorldConfig.SPAWN_PROTECTION_RADIUS.get();
        int edge = radius + 200;
        VillageHearts.register(level, heart, Optional.of(new BoundingBox(heart.getX() - 8, heart.getY() - 8,
                heart.getZ() - 8, heart.getX() + edge, heart.getY() + 8, heart.getZ() + 8)));
        TestSupport.atTestEnd(helper, () -> VillageHearts.unregister(level, heart));

        helper.assertTrue(VillageSpawnProtection.isProtected(level, heart.getX() + edge, heart.getY(), heart.getZ()),
                "A position at the edge of the structure area must be protected");
        helper.assertTrue(!VillageSpawnProtection.isProtected(level, heart.getX() + edge + 1, heart.getY(),
                heart.getZ()), "A position out of the structure area and of the radius must not be protected");
        helper.assertTrue(!VillageSpawnProtection.isProtected(level, heart.getX() + edge, heart.getY(),
                heart.getZ() + radius), "A position at the side of the structure area must not be protected");
        helper.succeed();
    }

    /** An attack on a guard puts the village in alert, and the other guards of the village target the attacker. */
    @GameTest(template = "arena", timeoutTicks = 200, batch = "village_alert")
    public static void attackOnGuardAlertsVillage(GameTestHelper helper) {
        TestSupport.buildFloor(helper);
        helper.setBlock(HEART, ModBlocks.VILLAGE_HEART.get());
        BlockPos heartPos = helper.absolutePos(HEART);
        GuardEntity attacked = TestSupport.spawnGuard(helper, new BlockPos(3, 1, 3));
        GuardEntity other = TestSupport.spawnGuard(helper, new BlockPos(13, 1, 13));
        attacked.setVillagePos(heartPos);
        other.setVillagePos(heartPos);
        Pig attacker = helper.spawn(EntityType.PIG, new BlockPos(5, 1, 3));
        AttributeInstance pigHealth = attacker.getAttribute(Attributes.MAX_HEALTH);
        if (pigHealth != null) {
            pigHealth.setBaseValue(500.0);
        }
        attacker.setHealth(500.0F);

        helper.runAfterDelay(5, () -> attacked.hurtServer(helper.getLevel(), helper.getLevel().damageSources()
                .mobAttack(attacker), 1.0F));

        TestSupport.succeedWhenAndRemove(helper, () -> {
            VillageHeartBlockEntity heart = (VillageHeartBlockEntity) helper.getLevel()
                    .getBlockEntity(helper.absolutePos(HEART));
            helper.assertTrue(heart.getAlertState() == AlertState.ALERT,
                    "The village must be in alert, not " + heart.getAlertState());
            helper.assertTrue(other.getTarget() == attacker, "The other guard must target the attacker");
        }, attacked, other, attacker);
    }

    /** When the heart is removed, its units have no village. */
    @GameTest(template = "arena", timeoutTicks = 100, batch = "village_destroy")
    public static void removedHeartUnlinksUnits(GameTestHelper helper) {
        TestSupport.buildFloor(helper);
        helper.setBlock(HEART, ModBlocks.VILLAGE_HEART.get());
        GuardEntity guard = TestSupport.spawnGuard(helper, new BlockPos(3, 1, 3));
        guard.setVillagePos(helper.absolutePos(HEART));

        helper.runAfterDelay(5, () -> helper.setBlock(HEART, Blocks.AIR));

        TestSupport.succeedWhenAndRemove(helper,
                () -> helper.assertTrue(guard.getVillagePos() == null, "The guard must have no village"), guard);
    }

    /** A unit with a target gives it to a unit of the village at the other side, which has no target. */
    @GameTest(template = "arena", timeoutTicks = 100, batch = "village_share_target")
    public static void targetIsSharedWithTheFarUnits(GameTestHelper helper) {
        TestSupport.buildFloor(helper);
        helper.setBlock(HEART, ModBlocks.VILLAGE_HEART.get());
        VillageHeartBlockEntity heart = (VillageHeartBlockEntity) helper.getLevel()
                .getBlockEntity(helper.absolutePos(HEART));
        GuardEntity near = TestSupport.spawnGuard(helper, new BlockPos(2, 1, 2));
        GuardEntity far = TestSupport.spawnGuard(helper, new BlockPos(13, 1, 13));
        near.setVillagePos(helper.absolutePos(HEART));
        far.setVillagePos(helper.absolutePos(HEART));
        Pig pig = helper.spawn(EntityType.PIG, new BlockPos(2, 1, 5));
        near.setTarget(pig);

        heart.shareTarget(pig);

        LivingEntity farTarget = far.getTarget();
        near.discard();
        far.discard();
        pig.discard();
        helper.assertTrue(farTarget == pig, "The far guard must get the target");
        helper.succeed();
    }
}
