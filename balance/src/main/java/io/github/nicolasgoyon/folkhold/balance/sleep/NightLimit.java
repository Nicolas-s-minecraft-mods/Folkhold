package io.github.nicolasgoyon.folkhold.balance.sleep;

/**
 * The limit of the real time of a fast night.
 *
 * <p>The extra ticks of a fast night are full level ticks. The speed of the night is the number of level ticks that
 * the server can run. In a slow world, the night can take more real time than the players want to wait. This limit
 * measures the real time from the first server tick of a sleep. A server tick that does not follow the last server
 * tick of the sleep starts a new sleep.
 *
 * <p>Not thread-safe: use one limit on the server thread only.
 */
public final class NightLimit {
    private boolean started;
    private int lastServerTick;
    private long startNanos;

    /**
     * Tells if the sleep of this server tick has reached the limit.
     *
     * @param serverTick the number of the server tick ({@code MinecraftServer.getTickCount()})
     * @param nowNanos   the current time, in nanoseconds ({@link System#nanoTime()})
     * @param maxNanos   the maximum real time of the sleep, in nanoseconds (0 or less: no limit)
     * @return true if the sleep started {@code maxNanos} or more before {@code nowNanos}
     */
    public boolean reached(int serverTick, long nowNanos, long maxNanos) {
        boolean sameSleep = started && serverTick == lastServerTick + 1;
        if (!sameSleep) {
            started = true;
            startNanos = nowNanos;
        }
        lastServerTick = serverTick;
        return maxNanos > 0L && nowNanos - startNanos >= maxNanos;
    }

    /** The real time from the start of the current sleep to {@code nowNanos}, in nanoseconds. 0 with no sleep. */
    public long elapsedNanos(long nowNanos) {
        return started ? nowNanos - startNanos : 0L;
    }
}
