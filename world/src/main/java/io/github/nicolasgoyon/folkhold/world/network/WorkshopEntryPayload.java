package io.github.nicolasgoyon.folkhold.world.network;

import io.github.nicolasgoyon.folkhold.world.FolkholdWorld;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.Identifier;

/**
 * Server to client: the new state of one plot of the building workshop.
 *
 * @param entry the plot
 */
public record WorkshopEntryPayload(WorkshopEntry entry) implements CustomPacketPayload {

    public static final Type<WorkshopEntryPayload> TYPE =
            new Type<>(Identifier.fromNamespaceAndPath(FolkholdWorld.MOD_ID, "workshop_entry"));

    public static final StreamCodec<RegistryFriendlyByteBuf, WorkshopEntryPayload> STREAM_CODEC =
            StreamCodec.composite(WorkshopEntry.STREAM_CODEC, WorkshopEntryPayload::entry, WorkshopEntryPayload::new);

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }
}
