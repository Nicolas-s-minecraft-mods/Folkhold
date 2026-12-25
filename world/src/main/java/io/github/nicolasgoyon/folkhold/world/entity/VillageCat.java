package io.github.nicolasgoyon.folkhold.world.entity;

import java.util.EnumSet;
import javax.annotation.Nullable;
import net.minecraft.core.BlockPos;
import net.minecraft.world.DifficultyInstance;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.SpawnGroupData;
import net.minecraft.world.entity.ai.goal.Goal;
import net.minecraft.world.entity.animal.feline.Cat;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.ServerLevelAccessor;
import net.minecraft.world.level.block.FenceGateBlock;
import net.minecraft.world.level.storage.ValueInput;
import net.minecraft.world.level.storage.ValueOutput;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

/**
 * Cat of a faction village. It stays near its anchor (a gate or the center of the village), and does not stay in a
 * fence gate. The creepers run away from it, as from all cats. The player cannot tame it or breed it: fish does
 * nothing. The cat does not despawn.
 */
public class VillageCat extends Cat {
    /** The cat goes back to its anchor when it is farther than this distance, in blocks. */
    public static final double ANCHOR_RADIUS = 10.0;
    /**
     * The walk back to the anchor stops at this distance from the anchor or nearer, in blocks. The anchor of a gate
     * cat is 2 blocks from the gate: a walk back from outside the gate does not stop in the gate.
     */
    public static final double ARRIVE_DISTANCE = 1.0;
    private static final String ANCHOR_TAG = "Anchor";
    private static final String VILLAGE_TAG = "Village";

    @Nullable
    private BlockPos anchorPos;
    @Nullable
    private BlockPos villagePos;

    public VillageCat(EntityType<? extends Cat> type, Level level) {
        super(type, level);
    }

    @Override
    protected void registerGoals() {
        super.registerGoals();
        goalSelector.addGoal(4, new StayNearAnchorGoal(this));
    }

    /** The position where the cat stays, or null. */
    @Nullable
    public BlockPos getAnchorPos() {
        return anchorPos;
    }

    public void setAnchorPos(@Nullable BlockPos pos) {
        anchorPos = pos == null ? null : pos.immutable();
    }

    /** The position of the heart of the village of the cat, or null. */
    @Nullable
    public BlockPos getVillagePos() {
        return villagePos;
    }

    public void setVillagePos(@Nullable BlockPos pos) {
        villagePos = pos == null ? null : pos.immutable();
    }

    /** Fish does nothing: the player cannot tame or breed a village cat. */
    @Override
    public InteractionResult mobInteract(Player player, InteractionHand hand) {
        if (isFood(player.getItemInHand(hand))) {
            return InteractionResult.PASS;
        }
        return super.mobInteract(player, hand);
    }

    @Override
    public boolean canBeLeashed() {
        return false;
    }

    @Override
    public boolean requiresCustomPersistence() {
        return true;
    }

    @Override
    public boolean removeWhenFarAway(double distanceToClosestPlayer) {
        return false;
    }

    /** Override only: callers use {@link net.neoforged.neoforge.event.EventHooks#finalizeMobSpawn}. */
    @Deprecated
    @Override
    @Nullable
    public SpawnGroupData finalizeSpawn(ServerLevelAccessor level, DifficultyInstance difficulty,
            EntitySpawnReason spawnType, @Nullable SpawnGroupData spawnGroupData) {
        setPersistenceRequired();
        return super.finalizeSpawn(level, difficulty, spawnType, spawnGroupData);
    }

    @Override
    public void addAdditionalSaveData(ValueOutput tag) {
        super.addAdditionalSaveData(tag);
        if (anchorPos != null) {
            tag.store(ANCHOR_TAG, BlockPos.CODEC, anchorPos);
        }
        if (villagePos != null) {
            tag.store(VILLAGE_TAG, BlockPos.CODEC, villagePos);
        }
    }

    @Override
    public void readAdditionalSaveData(ValueInput tag) {
        super.readAdditionalSaveData(tag);
        anchorPos = tag.read(ANCHOR_TAG, BlockPos.CODEC).orElse(null);
        villagePos = tag.read(VILLAGE_TAG, BlockPos.CODEC).orElse(null);
    }

    /**
     * Moves the cat back to its anchor when it is farther than {@link #ANCHOR_RADIUS}, or when it stands still in a
     * fence gate. The walk stops at {@link #ARRIVE_DISTANCE} from the anchor or nearer. A cat in a fence gate of a
     * village keeps the gate open at night (see
     * {@link io.github.nicolasgoyon.folkhold.world.entity.ai.UsePassageGoal#isFree}).
     */
    private static final class StayNearAnchorGoal extends Goal {
        private final VillageCat cat;

        StayNearAnchorGoal(VillageCat cat) {
            this.cat = cat;
            setFlags(EnumSet.of(Flag.MOVE));
        }

        private double distanceToAnchor() {
            return Math.sqrt(cat.distanceToSqr(Vec3.atBottomCenterOf(cat.anchorPos)));
        }

        @Override
        public boolean canUse() {
            return cat.anchorPos != null && !cat.isOrderedToSit()
                    && (distanceToAnchor() > ANCHOR_RADIUS || (cat.getNavigation().isDone() && isInFenceGate()));
        }

        /** True if the box of the cat is in a fence gate. */
        private boolean isInFenceGate() {
            AABB box = cat.getBoundingBox();
            for (BlockPos pos : BlockPos.betweenClosed(BlockPos.containing(box.minX, box.minY, box.minZ),
                    BlockPos.containing(box.maxX, box.maxY, box.maxZ))) {
                if (cat.level().getBlockState(pos).getBlock() instanceof FenceGateBlock) {
                    return true;
                }
            }
            return false;
        }

        @Override
        public boolean canContinueToUse() {
            return cat.anchorPos != null && distanceToAnchor() > ARRIVE_DISTANCE && !cat.getNavigation().isDone();
        }

        /**
         * Starts the walk to the anchor. The path ends at the anchor: the vanilla walk to a position ends at 1 block
         * from it, and this block can be the fence gate next to the anchor of a gate cat.
         */
        @Override
        public void start() {
            cat.getNavigation().moveTo(cat.getNavigation().createPath(cat.anchorPos, 0), 1.0);
        }

        @Override
        public void stop() {
            cat.getNavigation().stop();
        }
    }
}
