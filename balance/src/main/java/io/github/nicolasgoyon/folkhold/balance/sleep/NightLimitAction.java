package io.github.nicolasgoyon.folkhold.balance.sleep;

/** What occurs when a fast night reaches its maximum real time (see {@link NightLimit}). */
public enum NightLimitAction {
    /**
     * All the players wake. The night continues at the normal speed. All the ticks of the night are simulated. The
     * players can sleep again: a new sleep starts a new fast night.
     */
    WAKE,
    /**
     * The day time jumps to the morning, and all the players wake. The ticks of the jump are not simulated: the
     * furnaces, the crops, the mobs and the block entities do not get them. The jump needs the game rule
     * {@code doDaylightCycle}. With no daylight cycle, the players only wake.
     */
    SKIP
}
