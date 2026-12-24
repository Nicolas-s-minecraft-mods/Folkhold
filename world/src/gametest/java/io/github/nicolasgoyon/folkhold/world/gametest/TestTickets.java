package io.github.nicolasgoyon.folkhold.world.gametest;

import io.github.nicolasgoyon.folkhold.world.FolkholdWorld;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.level.TicketType;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.registries.RegisterEvent;

/** The chunk ticket types of the GameTests. They exist only in the GameTest runs. */
@EventBusSubscriber(modid = FolkholdWorld.MOD_ID)
public final class TestTickets {
    /** Keeps the chunks of a raid trial loaded and ticking (see {@code RaidBalanceGameTests}). It does not expire. */
    static final ResourceKey<TicketType> RAID_TRIAL = ResourceKey.create(Registries.TICKET_TYPE,
            Identifier.fromNamespaceAndPath(FolkholdWorld.MOD_ID, "raid_trial"));

    private TestTickets() {
    }

    /** Registers the ticket types. */
    @SubscribeEvent
    public static void onRegister(RegisterEvent event) {
        event.register(Registries.TICKET_TYPE, RAID_TRIAL.identifier(),
                () -> new TicketType(TicketType.NO_TIMEOUT, TicketType.FLAG_LOADING | TicketType.FLAG_SIMULATION));
    }

    /** The ticket type of the raid trials. */
    static TicketType raidTrial() {
        return BuiltInRegistries.TICKET_TYPE.getValueOrThrow(RAID_TRIAL);
    }
}
