package io.github.nicolasgoyon.folkhold.world.network;

import io.github.nicolasgoyon.folkhold.world.FolkholdWorld;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.ComponentSerialization;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.Identifier;

/**
 * Server to client: the result of an action of the building workshop.
 *
 * @param message the result
 * @param success true if the action occurred
 * @param select  the index of the plot that the screen selects, or -1
 */
public record WorkshopResultPayload(Component message, boolean success, int select) implements CustomPacketPayload {

    public static final Type<WorkshopResultPayload> TYPE =
            new Type<>(Identifier.fromNamespaceAndPath(FolkholdWorld.MOD_ID, "workshop_result"));

    public static final StreamCodec<RegistryFriendlyByteBuf, WorkshopResultPayload> STREAM_CODEC =
            StreamCodec.composite(
                    ComponentSerialization.TRUSTED_STREAM_CODEC, WorkshopResultPayload::message,
                    ByteBufCodecs.BOOL, WorkshopResultPayload::success,
                    ByteBufCodecs.INT, WorkshopResultPayload::select,
                    WorkshopResultPayload::new);

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }
}
