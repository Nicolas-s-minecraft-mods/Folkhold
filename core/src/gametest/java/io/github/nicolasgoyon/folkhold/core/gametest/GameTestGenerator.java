package io.github.nicolasgoyon.folkhold.core.gametest;

import java.lang.annotation.ElementType;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;

/**
 * A test generator: a public static method of a {@link GameTestHolder} class, with no parameter, that returns a
 * collection of {@link TestFunction}.
 */
@Retention(RetentionPolicy.RUNTIME)
@Target(ElementType.METHOD)
public @interface GameTestGenerator {
}
