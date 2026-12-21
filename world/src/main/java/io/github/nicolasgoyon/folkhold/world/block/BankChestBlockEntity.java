package io.github.nicolasgoyon.folkhold.world.block;

import io.github.nicolasgoyon.folkhold.world.registry.ModBlockEntities;
import io.github.nicolasgoyon.folkhold.world.village.BankChests;
import java.util.HashMap;
import java.util.Map;
import java.util.UUID;
import javax.annotation.Nullable;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.Container;
import net.minecraft.world.SimpleContainer;
import net.minecraft.world.entity.ContainerUser;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.storage.ValueInput;
import net.minecraft.world.level.storage.ValueOutput;

/**
 * Content of a bank chest.
 *
 * <ul>
 *   <li>Active village: the content is a view of the stocks. It comes from the stocks of the village when the player
 *       opens the chest (see {@link BankChests}). When the player closes the chest, the changes go back to the stocks
 *       and to the treasury, and the chest becomes empty. One player at a time has the chest open: the chest records
 *       its viewer.</li>
 *   <li>No active village (ruins): the chest holds real items, as a normal chest. The content is saved.</li>
 * </ul>
 */
public class BankChestBlockEntity extends BlockEntity {
    public static final int SIZE = 27;
    private static final String ITEMS_TAG = "Items";

    private final Map<String, Integer> snapshot = new HashMap<>();
    private final Content container = new Content();
    @Nullable
    private UUID viewer;

    /**
     * The items of a bank chest. The container records the player who opens it, settles the session when the player
     * closes it, and closes the menu of a player who goes away from the chest.
     */
    public final class Content extends SimpleContainer {
        private Content() {
            super(SIZE);
        }

        /** The chest that holds this content. */
        public BankChestBlockEntity chest() {
            return BankChestBlockEntity.this;
        }

        @Override
        public void startOpen(ContainerUser user) {
            super.startOpen(user);
            viewer = user.getLivingEntity().getUUID();
        }

        @Override
        public void stopOpen(ContainerUser user) {
            super.stopOpen(user);
            if (user.getLivingEntity().getUUID().equals(viewer)) {
                viewer = null;
            }
            if (user.getLivingEntity() instanceof Player player) {
                BankChests.onClose(BankChestBlockEntity.this, player);
            }
        }

        @Override
        public boolean stillValid(Player player) {
            return Container.stillValidBlockEntity(BankChestBlockEntity.this, player);
        }
    }

    public BankChestBlockEntity(BlockPos pos, BlockState state) {
        super(ModBlockEntities.BANK_CHEST.get(), pos, state);
    }

    @Override
    protected void saveAdditional(ValueOutput output) {
        super.saveAdditional(output);
        if (!container.isEmpty()) {
            container.storeAsItemList(output.list(ITEMS_TAG, ItemStack.CODEC));
        }
    }

    @Override
    protected void loadAdditional(ValueInput input) {
        super.loadAdditional(input);
        container.fromItemList(input.listOrEmpty(ITEMS_TAG, ItemStack.CODEC));
    }

    /** The items of the chest. */
    public Content container() {
        return container;
    }

    /** Quantity of each item id when the player opened the chest. */
    public Map<String, Integer> snapshot() {
        return snapshot;
    }

    /**
     * The player who opened the chest with a chest menu and did not close it, or null. The value is not saved. Use
     * {@link BankChests#viewerOf} to get the player: a player who left the game stays recorded here until then.
     */
    @Nullable
    public UUID viewer() {
        return viewer;
    }

    /** Forgets the viewer. */
    public void clearViewer() {
        viewer = null;
    }

    /**
     * With no active village, the chest drops its items. In an active village, its items go into the stocks (see
     * {@link BankChests#onChestRemoved}).
     */
    @Override
    public void preRemoveSideEffects(BlockPos pos, BlockState state) {
        if (level instanceof ServerLevel serverLevel) {
            BankChests.onChestRemoved(serverLevel, pos, this);
        }
    }
}
