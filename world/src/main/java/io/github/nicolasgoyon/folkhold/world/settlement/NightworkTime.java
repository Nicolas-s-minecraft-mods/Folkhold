package io.github.nicolasgoyon.folkhold.world.settlement;

import io.github.nicolasgoyon.nightwork.api.SleepTimeEvent;
import net.neoforged.bus.api.IEventBus;

/**
 * The connection with the optional mod Nightwork: the abstract simulation gets the time of a fast night. The game
 * loads this class only when Nightwork is present.
 */
public final class NightworkTime {
    /** The mod id of Nightwork. */
    public static final String MOD_ID = "nightwork";

    private NightworkTime() {
    }

    /** Adds the listener of the missing ticks to the game event bus. */
    public static void register(IEventBus gameBus) {
        gameBus.addListener(NightworkTime::onAdvance);
    }

    private static void onAdvance(SleepTimeEvent.Advance event) {
        SimulationTicker.advance(event.getLevel().getServer(), event.getMissingTicks());
    }
}
