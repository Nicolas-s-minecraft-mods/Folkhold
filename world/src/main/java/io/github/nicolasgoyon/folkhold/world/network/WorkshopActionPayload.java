package io.github.nicolasgoyon.folkhold.world.network;

import io.github.nicolasgoyon.folkhold.world.FolkholdWorld;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.Identifier;

/**
 * Client to server: an action of the screen of the building workshop (see
 * {@link io.github.nicolasgoyon.folkhold.world.workshop.WorkshopActions}).
 *
 * @param action the action name
 * @param index  the index of the plot, or -1 for an action with no plot
 * @param data   the data of the action, or an empty tag
 */
public record WorkshopActionPayload(String action, int index, CompoundTag data) implements CustomPacketPayload {

    public static final Type<WorkshopActionPayload> TYPE =
            new Type<>(Identifier.fromNamespaceAndPath(FolkholdWorld.MOD_ID, "workshop_action"));

    public static final StreamCodec<RegistryFriendlyByteBuf, WorkshopActionPayload> STREAM_CODEC =
            StreamCodec.composite(
                    ByteBufCodecs.STRING_UTF8, WorkshopActionPayload::action,
                    ByteBufCodecs.INT, WorkshopActionPayload::index,
                    ByteBufCodecs.COMPOUND_TAG, WorkshopActionPayload::data,
                    WorkshopActionPayload::new);

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }
}
