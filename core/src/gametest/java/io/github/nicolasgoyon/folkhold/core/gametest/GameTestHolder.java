package io.github.nicolasgoyon.folkhold.core.gametest;

import java.lang.annotation.ElementType;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;

/** A class with GameTests ({@link GameTest}) and test generators ({@link GameTestGenerator}). */
@Retention(RetentionPolicy.RUNTIME)
@Target(ElementType.TYPE)
public @interface GameTestHolder {
    /** The mod id: the namespace of the tests, of the batches and of the structures. */
    String value();
}
