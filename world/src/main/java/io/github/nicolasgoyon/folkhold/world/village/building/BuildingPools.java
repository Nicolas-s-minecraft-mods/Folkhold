package io.github.nicolasgoyon.folkhold.world.village.building;

import io.github.nicolasgoyon.folkhold.world.village.VillagePlots;
import it.unimi.dsi.fastutil.objects.ObjectArrayList;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Collections;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.stream.Collectors;
import net.minecraft.core.Holder;
import net.minecraft.core.RegistryAccess;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
import net.minecraft.util.RandomSource;
import net.minecraft.util.Util;
import net.minecraft.world.level.levelgen.structure.pools.StructurePoolElement;
import net.minecraft.world.level.levelgen.structure.pools.StructureTemplatePool;
import net.minecraft.world.level.levelgen.structure.templatesystem.StructureProcessor;
import net.minecraft.world.level.levelgen.structure.templatesystem.StructureProcessorList;

/**
 * The buildings of the catalogue for the plots of one village variant, as lists of pool elements (see
 * {@link BuildingCatalogue}).
 *
 * <ul>
 *   <li>The variant comes from the folder of the pool of its homes:
 *       {@code folkhold_world:village/[style/][variant/]homes}.
 *       The style is {@code base}, {@code valeholm}, {@code sunreach} or {@code maritime}. The biome variant is
 *       {@code taiga} (no folder), {@code plains}, {@code birch}, {@code savanna}, {@code desert} or {@code swamp}.
 *       The cave village and the test pools have no catalogue lists.</li>
 *   <li>The list of a pool has each building of the style with this pool, in the order of the building ids. Each
 *       building is in the list as many times as its weight, as in a template pool. Its element is the template of
 *       the biome variant, with the processor list {@code foundation} of the variant and the projection
 *       {@code rigid}.</li>
 *   <li>A building with a culture is only in the lists of the villages of this culture. A building that it replaces
 *       (see {@link BuildingMeta#replaces}) is not in these lists.</li>
 *   <li>A building with a palette and no template for the biome variant gets the palette processor of the variant
 *       (see {@link PaletteProcessor}). Thus one file serves all the biome variants.</li>
 *   <li>A pool with no building in the catalogue has no list: the plan uses the template pool.</li>
 *   <li>Each building of the style with an entrance also has an element by its id (see {@link #building}), also with
 *       no pool: the rows {@code plan} of the building table name buildings by their ids.</li>
 *   <li>The lists of a variant stay in a cache until the next reload of the catalogue.</li>
 * </ul>
 */
public final class BuildingPools {
    /** The pools of the village plan that the catalogue gives. */
    public static final Set<String> POOLS = Set.of("houses", "jobs", "market", "bank", "cliff_houses");
    /** The biome variants with a folder. The taiga variant has no folder. */
    public static final Set<String> VARIANTS = Set.of("plains", "birch", "savanna", "desert", "swamp");
    /** The styles with a folder. The base style has no folder. */
    public static final Set<String> STYLES = Set.of("valeholm", "sunreach", BuildingFiles.MARITIME);
    private static final String FOUNDATION = "foundation";
    private static final Map<Key, Optional<BuildingPools>> CACHE = new ConcurrentHashMap<>();

    private final Map<String, List<StructurePoolElement>> lists;
    private final Map<StructurePoolElement, BuildingMeta> metas;
    private final Map<Identifier, StructurePoolElement> byId;

    private BuildingPools(Map<String, List<StructurePoolElement>> lists, Map<StructurePoolElement, BuildingMeta> metas,
            Map<Identifier, StructurePoolElement> byId) {
        this.lists = lists;
        this.metas = metas;
        this.byId = byId;
    }

    private record Key(Identifier homes, Optional<String> culture, Map<Identifier, BuildingMeta> catalogue) {
        @Override
        public boolean equals(Object other) {
            return other instanceof Key key && key.homes.equals(homes) && key.culture.equals(culture)
                    && key.catalogue == catalogue;
        }

        @Override
        public int hashCode() {
            return (homes.hashCode() * 31 + culture.hashCode()) * 31 + System.identityHashCode(catalogue);
        }
    }

    /**
     * The style and the biome variant of a pool of homes.
     *
     * @param style   the style
     * @param variant the biome variant, or empty for the taiga variant
     */
    public record Variant(String style, Optional<String> variant) {
        /**
         * The variant of a pool of the village, or empty for a pool that is not a village variant (cave, tests). The
         * folder of the pool gives the variant: the name of the pool does not matter.
         *
         * @param homes the id of a pool of the variant, for example its pool of homes
         */
        public static Optional<Variant> of(Identifier homes) {
            String[] parts = homes.getPath().split("/");
            if (parts.length < 2 || !parts[0].equals("village")) {
                return Optional.empty();
            }
            List<String> middle = new ArrayList<>(List.of(parts).subList(1, parts.length - 1));
            String style = BuildingFiles.BASE;
            if (!middle.isEmpty() && STYLES.contains(middle.get(0))) {
                style = middle.remove(0);
            }
            if (middle.size() > 1 || (middle.size() == 1 && !VARIANTS.contains(middle.get(0)))) {
                return Optional.empty();
            }
            return Optional.of(new Variant(style, middle.stream().findFirst()));
        }
    }

    /**
     * The catalogue lists of a village variant.
     *
     * @param registries the registries of the server
     * @param homes      the id of the pool of the homes of the variant
     * @param culture    the culture of the village, or empty for only the buildings of all the cultures
     * @return the lists, or empty for a variant with no catalogue lists
     */
    public static Optional<BuildingPools> of(RegistryAccess registries, Identifier homes,
            Optional<String> culture) {
        Map<Identifier, BuildingMeta> catalogue = BuildingCatalogue.all();
        if (CACHE.size() > 256) {
            CACHE.clear();
        }
        return CACHE.computeIfAbsent(new Key(homes, culture, catalogue),
                key -> build(registries, homes, culture, catalogue));
    }

    /**
     * The catalogue lists of a village on the coast: the lists of the land style of its culture, and the buildings of
     * the maritime style by their ids (see {@link #building}), for example the fish market.
     *
     * @param registries the registries of the server
     * @param homes      the id of the pool of the homes of the maritime variant
     * @param culture    the culture of the village
     * @return the lists, or empty for a variant with no catalogue lists
     */
    public static Optional<BuildingPools> ofCoast(RegistryAccess registries, Identifier homes, String culture) {
        String folder = BuildingFiles.MARITIME + "/";
        Identifier land = homes.withPath(homes.getPath().replace(folder, STYLES.contains(culture) ? culture + "/"
                : ""));
        return of(registries, land, Optional.of(culture)).map(pools -> of(registries, homes, Optional.of(culture))
                .map(pools::withBuildings).orElse(pools));
    }

    /** The same lists, with the buildings of other lists by their ids. */
    private BuildingPools withBuildings(BuildingPools other) {
        Map<StructurePoolElement, BuildingMeta> allMetas = new HashMap<>(other.metas);
        allMetas.putAll(metas);
        Map<Identifier, StructurePoolElement> all = new HashMap<>(other.byId);
        all.putAll(byId);
        return new BuildingPools(lists, allMetas, Map.copyOf(all));
    }

    private static Optional<BuildingPools> build(RegistryAccess registries, Identifier homes,
            Optional<String> culture, Map<Identifier, BuildingMeta> catalogue) {
        Optional<Variant> variant = Variant.of(homes);
        Optional<Holder.Reference<StructureProcessorList>> processors = registries
                .lookupOrThrow(Registries.PROCESSOR_LIST)
                .get(ResourceKey.create(Registries.PROCESSOR_LIST, VillagePlots.sibling(homes, FOUNDATION)));
        if (variant.isEmpty() || processors.isEmpty()) {
            return Optional.empty();
        }
        Map<String, List<StructurePoolElement>> lists = new LinkedHashMap<>();
        Map<StructurePoolElement, BuildingMeta> metas = new HashMap<>();
        Map<Identifier, StructurePoolElement> byId = new HashMap<>();
        List<BuildingMeta> buildings = catalogue.values().stream()
                .filter(meta -> meta.isFor(variant.get().style(), culture)).toList();
        Set<Identifier> replaced = buildings.stream().flatMap(meta -> meta.replaces().stream())
                .collect(Collectors.toSet());
        for (BuildingMeta meta : buildings) {
            if (replaced.contains(meta.id())) {
                continue;
            }
            StructurePoolElement element = null;
            if (meta.entrance().isPresent()) {
                element = element(meta, variant.get(), processors.get());
                metas.put(element, meta);
                byId.put(meta.id(), element);
            }
            for (Map.Entry<String, Integer> pool : meta.pools().entrySet()) {
                if (!POOLS.contains(pool.getKey()) || pool.getValue() <= 0) {
                    continue;
                }
                if (element == null) {
                    element = element(meta, variant.get(), processors.get());
                    metas.put(element, meta);
                }
                List<StructurePoolElement> list = lists.computeIfAbsent(pool.getKey(), name -> new ArrayList<>());
                for (int i = 0; i < pool.getValue(); i++) {
                    list.add(element);
                }
            }
        }
        lists.replaceAll((name, list) -> Collections.unmodifiableList(list));
        return Optional.of(new BuildingPools(lists, metas, Map.copyOf(byId)));
    }

    /**
     * The element of a building for a variant: the template of the biome variant in the metadata, else the base
     * template. A building with a palette and no template for the biome variant gets the palette
     * processor of the variant before the processors of the variant (see {@link PaletteProcessor}).
     */
    private static StructurePoolElement element(BuildingMeta meta, Variant variant,
            Holder<StructureProcessorList> processors) {
        Identifier template = BuildingCatalogue.template(meta.structure(variant.variant()));
        Holder<StructureProcessorList> list = processors;
        if (variant.variant().isPresent() && !meta.variants().containsKey(variant.variant().get())
                && meta.palette().isPresent()) {
            List<StructureProcessor> all = new ArrayList<>();
            all.add(new PaletteProcessor(meta.palette().get(), variant.variant().get(), meta.paletteKeep()));
            all.addAll(processors.value().list());
            list = Holder.direct(new StructureProcessorList(all));
        }
        return StructurePoolElement.single(template.toString(), list).apply(StructureTemplatePool.Projection.RIGID);
    }

    /** True if the catalogue has a list for a pool. */
    public boolean has(String pool) {
        return lists.containsKey(pool);
    }

    /**
     * The elements of a pool in a random order, with the weights, as {@link StructureTemplatePool#getShuffledTemplates}
     * gives them.
     *
     * @param pool   the name of the pool
     * @param random the random source
     * @return the elements, or an empty list for a pool with no list
     */
    public List<StructurePoolElement> shuffled(String pool, RandomSource random) {
        return Util.shuffledCopy(new ObjectArrayList<>(lists.getOrDefault(pool, List.of())), random);
    }

    /**
     * The element of a building of the style, by its id.
     *
     * @param id the id of the building
     * @return the element, or empty for a building with no entrance, of another style or not in the catalogue
     */
    public Optional<StructurePoolElement> building(Identifier id) {
        return Optional.ofNullable(byId.get(id));
    }

    /** The elements of the buildings of the style with an entrance, also of the buildings with no list. */
    public Collection<StructurePoolElement> elements() {
        return byId.values();
    }

    /** The building of an element of the lists, or empty for another element. */
    public Optional<BuildingMeta> meta(StructurePoolElement element) {
        return Optional.ofNullable(metas.get(element));
    }
}
