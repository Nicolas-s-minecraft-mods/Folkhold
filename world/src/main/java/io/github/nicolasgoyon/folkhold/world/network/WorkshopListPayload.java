package io.github.nicolasgoyon.folkhold.world.network;

import io.github.nicolasgoyon.folkhold.world.FolkholdWorld;
import java.util.List;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.Identifier;

/**
 * Server to client: all the plots of the building workshop (see
 * {@link io.github.nicolasgoyon.folkhold.world.workshop.WorkshopActions}).
 *
 * @param entries    the plots, in the order of the indexes
 * @param schematics the schematics that the workshop can load, as paths in the schematics folder
 * @param jobs       the ids of the jobs
 * @param author     the author of the buildings of the mod
 * @param open       true to open the screen of the workshop
 */
public record WorkshopListPayload(List<WorkshopEntry> entries, List<String> schematics, List<String> jobs,
        String author, boolean open) implements CustomPacketPayload {

    public static final Type<WorkshopListPayload> TYPE =
            new Type<>(Identifier.fromNamespaceAndPath(FolkholdWorld.MOD_ID, "workshop_list"));

    public static final StreamCodec<RegistryFriendlyByteBuf, WorkshopListPayload> STREAM_CODEC =
            StreamCodec.composite(
                    WorkshopEntry.STREAM_CODEC.apply(ByteBufCodecs.list()), WorkshopListPayload::entries,
                    ByteBufCodecs.STRING_UTF8.apply(ByteBufCodecs.list()), WorkshopListPayload::schematics,
                    ByteBufCodecs.STRING_UTF8.apply(ByteBufCodecs.list()), WorkshopListPayload::jobs,
                    ByteBufCodecs.STRING_UTF8, WorkshopListPayload::author,
                    ByteBufCodecs.BOOL, WorkshopListPayload::open,
                    WorkshopListPayload::new);

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }
}
