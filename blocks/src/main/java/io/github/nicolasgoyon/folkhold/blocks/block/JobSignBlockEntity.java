package io.github.nicolasgoyon.folkhold.blocks.block;

import io.github.nicolasgoyon.folkhold.blocks.registry.ModBlockEntities;
import java.util.Optional;
import javax.annotation.Nullable;
import net.minecraft.core.BlockPos;
import net.minecraft.core.HolderLookup;
import net.minecraft.network.Connection;
import net.minecraft.core.component.DataComponentMap;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.Tag;
import net.minecraft.network.protocol.Packet;
import net.minecraft.network.protocol.game.ClientGamePacketListener;
import net.minecraft.network.protocol.game.ClientboundBlockEntityDataPacket;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.component.CustomData;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.neoforged.neoforge.client.model.data.ModelData;
import net.neoforged.neoforge.client.model.data.ModelProperty;

/**
 * The data of a {@link JobSignBlock}: the id of the job of the building, the id of the icon item and the emblem.
 *
 * <p>The data has the keys {@value #JOB}, {@value #ICON} and {@value #EMBLEM_KEY}, for example
 * {@code {job: "blacksmith", icon: "minecraft:anvil"}}. A structure template keeps the data. The client gets the
 * data to show the emblem. The item of a broken sign keeps the data.
 *
 * <p>The emblem is the model {@code models/emblem/<path>.json} of the namespace of the emblem id (see
 * {@link #emblem()}). With no {@value #EMBLEM_KEY} key, the emblem is {@code folkhold_blocks:<job path>}: the job
 * {@code folkhold_world:baker} has the emblem {@code folkhold_blocks:baker}. A building can give another emblem to the
 * sign of its job, for example the herbalist cottage of the forager.
 */
public class JobSignBlockEntity extends BlockEntity {
    /** The key of the job id in the data. */
    public static final String JOB = "job";
    /** The key of the icon item id in the data. */
    public static final String ICON = "icon";
    /** The key of the emblem id in the data. */
    public static final String EMBLEM_KEY = "emblem";
    /** The emblem id in the model data of the sign (see {@link #getModelData()}). */
    public static final ModelProperty<ResourceLocation> EMBLEM = new ModelProperty<>();
    /** The namespace of the emblem of a job with no emblem key. */
    private static final String EMBLEM_NAMESPACE = "folkhold_blocks";

    private String job = "";
    @Nullable
    private ResourceLocation icon;
    @Nullable
    private ResourceLocation emblem;
    /** The icon item for the renderer. It changes with {@link #icon}. */
    private ItemStack iconStack = ItemStack.EMPTY;

    public JobSignBlockEntity(BlockPos pos, BlockState state) {
        super(ModBlockEntities.JOB_SIGN.get(), pos, state);
    }

    /** The job id, or an empty string for a sign with no job. */
    public String job() {
        return job;
    }

    /** The id of the icon item. */
    public Optional<ResourceLocation> icon() {
        return Optional.ofNullable(icon);
    }

    /**
     * The id of the emblem: the emblem of the data, else {@code folkhold_blocks:<job path>}. Empty for a sign with no
     * job and no emblem.
     */
    public Optional<ResourceLocation> emblem() {
        if (emblem != null) {
            return Optional.of(emblem);
        }
        if (job.isEmpty()) {
            return Optional.empty();
        }
        ResourceLocation id = ResourceLocation.tryParse(job);
        return Optional.ofNullable(id).map(value -> ResourceLocation.tryBuild(EMBLEM_NAMESPACE, value.getPath()));
    }

    /** Sets the emblem id of the data, or removes it (null): then the emblem comes from the job. */
    public void setEmblem(@Nullable ResourceLocation emblem) {
        this.emblem = emblem;
        changed();
    }

    /** The icon item, or an empty stack when the sign has no icon or the item does not exist. */
    public ItemStack iconStack() {
        return iconStack;
    }

    private void updateIconStack() {
        iconStack = icon().flatMap(BuiltInRegistries.ITEM::getOptional).map(ItemStack::new).orElse(ItemStack.EMPTY);
    }

    /** Sets the job id and the icon item id, and sends them to the clients. */
    public void setJob(String job, @Nullable ResourceLocation icon) {
        this.job = job;
        this.icon = icon;
        updateIconStack();
        changed();
    }

    private void changed() {
        setChanged();
        if (level != null) {
            level.sendBlockUpdated(worldPosition, getBlockState(), getBlockState(), Block.UPDATE_CLIENTS);
        }
    }

    /** The model data: the emblem id (see {@link #EMBLEM}). The client model of the sign reads it. */
    @Override
    public ModelData getModelData() {
        return emblem().map(id -> ModelData.builder().with(EMBLEM, id).build()).orElse(ModelData.EMPTY);
    }

    /**
     * The item of a broken job sign keeps the job and the icon (the loot table copies the block entity data). Thus a
     * player that breaks a job sign and places it again keeps the job of the sign.
     */
    @Override
    protected void collectImplicitComponents(DataComponentMap.Builder components) {
        super.collectImplicitComponents(components);
        if (job.isEmpty()) {
            return;
        }
        CompoundTag tag = new CompoundTag();
        tag.putString(JOB, job);
        if (icon != null) {
            tag.putString(ICON, icon.toString());
        }
        if (emblem != null) {
            tag.putString(EMBLEM_KEY, emblem.toString());
        }
        BlockEntity.addEntityType(tag, getType());
        components.set(DataComponents.BLOCK_ENTITY_DATA, CustomData.of(tag));
    }

    @Override
    protected void saveAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        super.saveAdditional(tag, registries);
        if (!job.isEmpty()) {
            tag.putString(JOB, job);
        }
        if (icon != null) {
            tag.putString(ICON, icon.toString());
        }
        if (emblem != null) {
            tag.putString(EMBLEM_KEY, emblem.toString());
        }
    }

    @Override
    protected void loadAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        super.loadAdditional(tag, registries);
        job = tag.getString(JOB);
        icon = tag.contains(ICON, Tag.TAG_STRING) ? ResourceLocation.tryParse(tag.getString(ICON)) : null;
        emblem = tag.contains(EMBLEM_KEY, Tag.TAG_STRING) ? ResourceLocation.tryParse(tag.getString(EMBLEM_KEY))
                : null;
        updateIconStack();
    }

    @Override
    public CompoundTag getUpdateTag(HolderLookup.Provider registries) {
        return saveCustomOnly(registries);
    }

    @Override
    public Packet<ClientGamePacketListener> getUpdatePacket() {
        return ClientboundBlockEntityDataPacket.create(this);
    }

    /** On the client: the new data can change the emblem. The chunk mesh of the sign is made again. */
    @Override
    public void onDataPacket(Connection connection, ClientboundBlockEntityDataPacket packet,
            HolderLookup.Provider registries) {
        super.onDataPacket(connection, packet, registries);
        refreshModel();
    }

    @Override
    public void handleUpdateTag(CompoundTag tag, HolderLookup.Provider registries) {
        super.handleUpdateTag(tag, registries);
        refreshModel();
    }

    private void refreshModel() {
        requestModelDataUpdate();
        if (level != null && level.isClientSide) {
            level.sendBlockUpdated(worldPosition, getBlockState(), getBlockState(), Block.UPDATE_ALL_IMMEDIATE);
        }
    }
}
