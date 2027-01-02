package io.github.nicolasgoyon.folkhold.core.sim.village.freeplan;

import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

/**
 * The types of building of a village, in the order of the placement. The spaces between the lanes come from the home.
 */
public final class Catalogue {
    private final Map<String, BuildingType> types = new LinkedHashMap<>();
    private final BuildingType home;

    /**
     * Makes a catalogue.
     *
     * @param types the types
     * @param home  the name of the type of the common home
     */
    public Catalogue(List<BuildingType> types, String home) {
        types.stream().sorted(Comparator.comparingInt(BuildingType::priority).thenComparing(BuildingType::name))
                .forEach(type -> this.types.put(type.name(), type));
        if (this.types.size() != types.size()) {
            throw new IllegalArgumentException("Two types have the same name");
        }
        this.home = type(home);
        for (BuildingType type : types) {
            type.withoutWater().flatMap(BuildingType.Replacement::type).ifPresent(this::type);
        }
    }

    /** The types, in the order of the placement. */
    public List<BuildingType> types() {
        return List.copyOf(types.values());
    }

    /** The type with a name. */
    public BuildingType type(String name) {
        return Optional.ofNullable(types.get(name))
                .orElseThrow(() -> new IllegalArgumentException("No type of building has the name " + name));
    }

    /** The type of the common home. */
    public BuildingType home() {
        return home;
    }
}
