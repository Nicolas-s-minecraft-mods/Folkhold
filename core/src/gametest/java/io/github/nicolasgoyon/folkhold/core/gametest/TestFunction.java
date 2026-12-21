package io.github.nicolasgoyon.folkhold.core.gametest;

import java.util.function.Consumer;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.world.level.block.Rotation;

/**
 * One GameTest, before its registration.
 *
 * @param batchName         the batch: the tests of one batch run in the same test environment, at the same time
 * @param testName          the name of the test, in lowercase: the path of its id
 * @param structureName     the id of the structure, {@code namespace:path}
 * @param rotation          the rotation of the structure
 * @param maxTicks          the test fails when it does not succeed in this number of ticks
 * @param setupTicks        the number of ticks before the test starts
 * @param required          a test that is not required can fail: the run stays a success
 * @param manualOnly        the test runs only with a command
 * @param maxAttempts       the maximum number of attempts
 * @param requiredSuccesses the number of attempts that must succeed
 * @param skyAccess         the test needs the sky above its structure
 * @param function          the test
 */
public record TestFunction(String batchName, String testName, String structureName, Rotation rotation, int maxTicks,
        long setupTicks, boolean required, boolean manualOnly, int maxAttempts, int requiredSuccesses,
        boolean skyAccess, Consumer<GameTestHelper> function) {

    /** A test with one attempt, that does not need the sky. */
    public TestFunction(String batchName, String testName, String structureName, Rotation rotation, int maxTicks,
            long setupTicks, boolean required, Consumer<GameTestHelper> function) {
        this(batchName, testName, structureName, rotation, maxTicks, setupTicks, required, false, 1, 1, false,
                function);
    }
}
