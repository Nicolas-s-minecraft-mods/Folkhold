package io.github.nicolasgoyon.folkhold.world.testing;

import java.util.stream.Stream;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.Registry;
import net.minecraft.core.component.DataComponentInitializers;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.data.registries.VanillaRegistries;
import net.minecraft.resources.ResourceKey;
import net.minecraft.tags.DamageTypeTags;
import net.neoforged.neoforge.common.CommonHooks;

/**
 * Binds the default data components of the items and the other registry elements for the unit tests.
 *
 * <p>In the game, the load of the data packs binds these components. A unit test has no data packs: it must call
 * {@link #bind()} before it makes an item stack.
 */
public final class TestComponents {
    private static boolean bound;

    private TestComponents() {
    }

    /** Binds the components one time. The next calls do nothing. */
    public static synchronized void bind() {
        if (bound) {
            return;
        }
        HolderLookup.Provider data = VanillaRegistries.createLookup();
        // The registries of the data packs have no tags: each tag is an empty named set. The components keep these
        // sets, thus their class must pass the check of the components.
        CommonHooks.markComponentClassAsValid(
                data.lookupOrThrow(Registries.DAMAGE_TYPE).getOrThrow(DamageTypeTags.IS_FIRE).getClass());
        HolderLookup.Provider registries = HolderLookup.Provider.create(Stream.concat(
                BuiltInRegistries.REGISTRY.stream().map(TestComponents::lookup),
                data.listRegistryKeys().filter(key -> !BuiltInRegistries.REGISTRY.containsKey(key.identifier()))
                        .map(key -> lookup(data, key))));
        BuiltInRegistries.DATA_COMPONENT_INITIALIZERS.build(registries)
                .forEach(DataComponentInitializers.PendingComponents::apply);
        bound = true;
    }

    private static HolderLookup.RegistryLookup<?> lookup(Registry<?> registry) {
        return registry;
    }

    private static <T> HolderLookup.RegistryLookup<T> lookup(HolderLookup.Provider provider,
            ResourceKey<? extends Registry<? extends T>> key) {
        return provider.lookupOrThrow(key);
    }
}
