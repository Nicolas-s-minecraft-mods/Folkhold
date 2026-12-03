package io.github.nicolasgoyon.folkhold.balance.config;

import io.github.nicolasgoyon.folkhold.balance.sleep.NightLimitAction;
import net.neoforged.neoforge.common.ModConfigSpec;

/**
 * Server configuration of the balance mod: file {@code folkhold_balance-server.toml} in the {@code serverconfig}
 * folder of each world.
 */
public final class BalanceConfig {
    static final String KEY_PREFIX = "folkhold_balance.configuration.";

    public static final ModConfigSpec SPEC;

    public static final ModConfigSpec.IntValue SLEEP_MAX_EXTRA_TICKS;
    public static final ModConfigSpec.IntValue SLEEP_EXTRA_TICK_BUDGET;
    public static final ModConfigSpec.IntValue SLEEP_MAX_NIGHT_SECONDS;
    public static final ModConfigSpec.EnumValue<NightLimitAction> SLEEP_NIGHT_LIMIT_ACTION;

    static {
        ModConfigSpec.Builder builder = new ModConfigSpec.Builder();

        builder.comment("Sleep with the optional mod Slumber: while all the players sleep, Slumber runs extra game ticks",
                        "at the end of each server tick, until the morning. Each extra tick is a full tick of all the",
                        "levels: the furnaces, the crops, the mobs and the block entities of all the mods get it. The",
                        "day time advances only by these ticks. Thus the speed of the night is the number of ticks",
                        "that the server can run. These values limit the extra ticks in one server tick, so that the",
                        "server answers the players during the night. With no Slumber, these values have no effect.")
                .translation(KEY_PREFIX + "sleep")
                .push("sleep");
        SLEEP_MAX_EXTRA_TICKS = builder
                .comment("Largest number of extra game ticks in one server tick. With 20, the night goes 21 times",
                        "faster at most. 1000 gives the number of Slumber (up to about 280 at the start of a night).")
                .translation(KEY_PREFIX + "maxExtraTicks")
                .defineInRange("maxExtraTicks", 20, 1, 1000);
        SLEEP_EXTRA_TICK_BUDGET = builder
                .comment("Time budget in milliseconds for the extra ticks of one server tick. The mod measures the time",
                        "of the extra ticks and runs the number that fits in this time, 1 at least. A server tick",
                        "with no sleep has 50 ms. With 50, the server uses all its time for the ticks of the night",
                        "when a level tick takes 2.5 ms or more. A higher value makes each server tick longer and the",
                        "server answers the players more slowly. It does not make the night of a slow world shorter.")
                .translation(KEY_PREFIX + "extraTickBudget")
                .defineInRange("extraTickBudget", 50, 1, 1000);
        SLEEP_MAX_NIGHT_SECONDS = builder
                .comment("Maximum real time of a fast night in seconds, from the start of the sleep. In a slow world,",
                        "the simulation of a full night can take some minutes. When the night reaches this time,",
                        "nightLimitAction occurs. With 0, there is no limit: the players sleep until the morning.")
                .translation(KEY_PREFIX + "maxNightSeconds")
                .defineInRange("maxNightSeconds", 180, 0, 3600);
        SLEEP_NIGHT_LIMIT_ACTION = builder
                .comment("What occurs when a fast night reaches maxNightSeconds.",
                        "WAKE: all the players wake, and the night continues at the normal speed. All the ticks of",
                        "the night are simulated.",
                        "SKIP: the day time jumps to the morning, and all the players wake. The ticks of the jump are",
                        "NOT simulated: the furnaces, the crops and the mobs do not get them.")
                .translation(KEY_PREFIX + "nightLimitAction")
                .defineEnum("nightLimitAction", NightLimitAction.WAKE);
        builder.pop();

        SPEC = builder.build();
    }

    private BalanceConfig() {
    }
}
