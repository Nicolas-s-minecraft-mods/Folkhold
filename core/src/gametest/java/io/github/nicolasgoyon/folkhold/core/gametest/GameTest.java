package io.github.nicolasgoyon.folkhold.core.gametest;

import java.lang.annotation.ElementType;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;

/**
 * A GameTest: a public static method of a {@link GameTestHolder} class with one {@code GameTestHelper} parameter.
 * {@link GameTestRegistrar} registers it.
 */
@Retention(RetentionPolicy.RUNTIME)
@Target(ElementType.METHOD)
public @interface GameTest {
    /** The structure of the test, in the namespace of the mod of the holder. */
    String template();

    /** The test fails when it does not succeed in this number of ticks. */
    int timeoutTicks() default 100;

    /** The batch of the test. The tests of one batch run in the same test environment, at the same time. */
    String batch() default "default";

    /** A test that is not required can fail: the run stays a success. */
    boolean required() default true;

    /** The test needs the sky above its structure. */
    boolean skyAccess() default false;

    /** The number of ticks before the test starts. */
    int setupTicks() default 0;

    /** The maximum number of attempts. */
    int attempts() default 1;

    /** The number of attempts that must succeed. */
    int requiredSuccesses() default 1;
}
