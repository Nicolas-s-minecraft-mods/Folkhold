package io.github.nicolasgoyon.folkhold.world.entity;

import static org.junit.jupiter.api.Assertions.assertNotNull;

import com.geckolib.cache.GeckoLibResources;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

/**
 * The GeckoLib files of the entities are in the folders that GeckoLib reads. An entity with no animation data stops
 * the client when it is in view.
 */
class GeckoLibFoldersTest {
    private static final String ASSETS = "/assets/folkhold_world/";

    @ParameterizedTest
    @ValueSource(strings = {"faction_unit", "animated_villager"})
    void modelAndAnimationsAreInTheFoldersOfGeckoLib(String entity) {
        assertFile(ASSETS + GeckoLibResources.MODELS_PATH.getPath() + "/entity/" + entity + ".geo.json");
        assertFile(ASSETS + GeckoLibResources.ANIMATIONS_PATH.getPath() + "/entity/" + entity + ".animation.json");
    }

    private static void assertFile(String path) {
        assertNotNull(GeckoLibFoldersTest.class.getResource(path), "No file " + path);
    }
}
