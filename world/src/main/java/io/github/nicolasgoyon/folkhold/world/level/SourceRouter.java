package io.github.nicolasgoyon.folkhold.world.level;

import net.minecraft.world.level.levelgen.NoiseRouter;
import net.minecraft.world.level.levelgen.RandomState;

/**
 * The noise router that a {@link RandomState} makes from the noise settings. A mod can put other density functions in
 * {@link RandomState#router()}: C2ME puts compiled functions there, and these functions refuse the caches of other
 * mods. Each {@link RandomState} implements this interface.
 */
public interface SourceRouter {
    /** The router with the density functions of the game. */
    NoiseRouter folkhold_world$sourceRouter();

    /** The router of a random state with the density functions of the game. */
    static NoiseRouter of(RandomState random) {
        return ((SourceRouter) (Object) random).folkhold_world$sourceRouter();
    }
}
