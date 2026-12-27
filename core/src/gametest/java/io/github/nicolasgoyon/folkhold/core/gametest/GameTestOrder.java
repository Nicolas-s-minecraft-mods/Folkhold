package io.github.nicolasgoyon.folkhold.core.gametest;

import io.github.nicolasgoyon.folkhold.core.FolkholdCore;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.function.Function;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import net.minecraft.gametest.framework.GameTestBatch;
import net.minecraft.gametest.framework.GameTestServer;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.fml.util.ObfuscationReflectionHelper;
import net.neoforged.neoforge.event.server.ServerStartingEvent;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * Runs the batches of a list only, in the order of the list. The GameTest server runs the batches in a random order,
 * and all the tests use the same area of the level. Thus a test can fail only after some other tests.
 *
 * <p>The system property {@value #ORDER_PROPERTY} gives the file of the list. The file is the log of a GameTest server
 * or a job of the CI: the batches of the lines "Running test environment" run in the same order.
 */
@EventBusSubscriber(modid = FolkholdCore.MOD_ID)
public final class GameTestOrder {
    static final String ORDER_PROPERTY = "folkhold.gametest.order";
    private static final Pattern BATCH = Pattern.compile("Running test environment '([^']+)' batch (\\d+)");
    private static final Logger LOGGER = LoggerFactory.getLogger("Folkhold GameTest order");

    private GameTestOrder() {
    }

    /** Sorts the batches of the server before its first test. */
    @SubscribeEvent
    public static void onServerStarting(ServerStartingEvent event) {
        String file = System.getProperty(ORDER_PROPERTY, "").trim();
        if (file.isEmpty() || !(event.getServer() instanceof GameTestServer server)) {
            return;
        }
        List<String> order;
        try {
            order = parse(Files.readAllLines(Path.of(file)));
        } catch (IOException e) {
            throw new UncheckedIOException("The order of the batches is not readable: " + file, e);
        }
        List<GameTestBatch> batches = ObfuscationReflectionHelper.getPrivateValue(GameTestServer.class, server,
                "testBatches");
        List<GameTestBatch> selected = select(batches, GameTestOrder::name, order);
        LOGGER.info("{} of {} batches run, in the order of {}", selected.size(), batches.size(), file);
        ObfuscationReflectionHelper.setPrivateValue(GameTestServer.class, server, selected, "testBatches");
    }

    /** The name of a batch in the log of the server: its environment and its number. */
    private static String name(GameTestBatch batch) {
        return batch.environment().getRegisteredName() + " " + batch.index();
    }

    /** The batches of a log, in the order of their first line. */
    static List<String> parse(List<String> log) {
        List<String> order = new ArrayList<>();
        for (String line : log) {
            Matcher matcher = BATCH.matcher(line);
            if (matcher.find()) {
                order.add(matcher.group(1) + " " + matcher.group(2));
            }
        }
        return order.stream().distinct().toList();
    }

    /** The batches with a name in the order, sorted by the order. */
    static <T> List<T> select(List<T> batches, Function<T, String> name, List<String> order) {
        return batches.stream().filter(batch -> order.contains(name.apply(batch)))
                .sorted(Comparator.comparingInt(batch -> order.indexOf(name.apply(batch)))).toList();
    }
}
