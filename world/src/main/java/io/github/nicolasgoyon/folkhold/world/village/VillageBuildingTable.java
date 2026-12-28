package io.github.nicolasgoyon.folkhold.world.village;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import io.github.nicolasgoyon.folkhold.core.sim.level.TierGate;
import io.github.nicolasgoyon.folkhold.core.sim.village.VillageBuildings;
import io.github.nicolasgoyon.folkhold.core.sim.village.VillageBuildings.Requirement;
import io.github.nicolasgoyon.folkhold.world.FolkholdWorld;
import java.io.IOException;
import java.io.Reader;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import java.util.Optional;
import net.minecraft.resources.Identifier;
import net.minecraft.server.packs.resources.Resource;
import net.minecraft.server.packs.resources.ResourceManager;
import net.minecraft.server.packs.resources.SimplePreparableReloadListener;
import net.minecraft.util.GsonHelper;
import net.minecraft.util.profiling.ProfilerFiller;
import net.neoforged.neoforge.event.AddServerReloadListenersEvent;

/**
 * The buildings that a village needs for its level (see {@link VillageBuildings}), from the data file
 * {@code data/folkhold_world/folkhold/village_buildings.json}. A data pack can replace the file. If the file is missing
 * or not valid, the villages need no building.
 *
 * <p>Format:
 * <pre>
 * {"buildings": [{"kind": "storehouse", "min_level": 3}, {"kind": "barracks", "min_level": 9}, ...],
 *  "land": [{"kind": "field", "min_level": 5}, {"kind": "mill", "min_level": 9}, ...],
 *  "next_tier": [{"tier": "hamlet", "buildings": ["market", "storehouse"]}, ...],
 *  "plan": [{"kind": "church", "min_level": 5, "max_level": 8, "buildings": [["ns:a", "ns:b"]]}, ...]}
 * </pre>
 * {@code kind} is the kind of the building sign of the building. The growth builds the piece {@code house_<kind>} of
 * the pool {@code houses} of the variant of the village. The generation uses a piece of this pool with the building
 * sign of the kind (see {@code VillagePlanPieces}): the maritime storehouse is the smokehouse. The template of the
 * market ({@link VillageBuildings#MARKET}) is the piece of the pool {@code market} of the variant. The forge is not in
 * the file: the blacksmith works in the house-workshop of its job post (see {@link VillageBeds#posts}).
 *
 * <p>{@code land} is optional: the fields and the mills outside the palisade (see {@link VillageLand}). Its kinds are
 * {@link VillageLand#FIELD} and {@link VillageLand#MILL}.
 *
 * <p>{@code next_tier} is optional: the buildings that a village needs before it leaves a tier (see
 * {@link TierGate}). A kind can come more than one time.
 *
 * <p>{@code plan} is optional: the buildings of the catalogue that the generation of a new village puts on its plots
 * (see {@link PlanRow}). Only the village plan reads these rows. The growth, the scan of the heart and the gates of
 * the tiers do not read them.
 */
public final class VillageBuildingTable extends SimplePreparableReloadListener<VillageBuildingTable.Table> {
    public static final Identifier FILE =
            Identifier.fromNamespaceAndPath(FolkholdWorld.MOD_ID, "folkhold/village_buildings.json");

    /**
     * The content of the file.
     *
     * @param buildings the buildings of the levels, in their order
     * @param land      the fields and the mills of the levels, in their order
     * @param gates     the buildings that a village needs before it leaves a tier
     */
    public record Table(List<Requirement> buildings, List<Requirement> land, List<TierGate.Gate> gates,
            List<PlanRow> plan) {
        static final Table EMPTY = new Table(List.of(), List.of(), List.of(), List.of());

        public Table {
            buildings = List.copyOf(buildings);
            land = List.copyOf(land);
            gates = List.copyOf(gates);
            plan = List.copyOf(plan);
        }
    }

    /**
     * A row of the village plan: a building of the catalogue that the generation of a new village puts on a plot.
     *
     * <ul>
     *   <li>The row applies to a village with a start level from {@code minLevel} to {@code maxLevel}.</li>
     *   <li>{@code buildings} gives the building ids in the order of preference. A group of ids has one preference:
     *       the seed of the village gives the order in the group. The plan takes the first building of the style of
     *       the village that fits a plot of the style. A row with no such building gives nothing.</li>
     *   <li>A row with the kind of a building of the level (for example {@code market}) gives the building of this
     *       kind. Else the row adds a building of this kind to the plan, for example {@code church}.</li>
     *   <li>{@code plot} is optional: the name of the plot class of the building, for example {@code plot_l_deep_edge}
     *       (see {@link io.github.nicolasgoyon.folkhold.core.sim.village.StreetStyle#CLASSES}). The class gives the
     *       place of the plot in the plan. A building of the row that is a job post is a job post on this plot. A row
     *       with a plot applies only from the plan version
     *       {@link io.github.nicolasgoyon.folkhold.core.sim.village.PlanVersion#POST_CLASSES}. With no plot, the
     *       building takes the first home of the style that it fits.</li>
     *   <li>{@code plaza} is optional, false by default: true for the building of the plaza, for example the church.
     *       From the plan version {@link io.github.nicolasgoyon.folkhold.core.sim.village.PlanVersion#PLAZA_PLOT},
     *       the building of the first such row of the level takes the plaza plot: a plot of its size on the first
     *       piece of an axis street, next to the plaza (see
     *       {@link io.github.nicolasgoyon.folkhold.core.sim.village.PlotUses#withPlaza}).</li>
     *   <li>{@code min_plan_version} is optional, 1 by default: the row applies only from this plan version (see
     *       {@link io.github.nicolasgoyon.folkhold.core.sim.village.PlanVersion}). Thus a new row changes no village
     *       of an old world. A later row of the same kind gives the building in place of an earlier row.</li>
     *   <li>{@code water} is optional, false by default: true for a building near the water, for example a watermill. A
     *       village with no free place near the water has no such building. Only a village with a free outline reads
     *       this row.</li>
     * </ul>
     *
     * @param kind      the kind of the building, for example {@code church}
     * @param minLevel  the lowest start level of the row
     * @param maxLevel  the highest start level of the row
     * @param buildings the groups of building ids, in the order of preference
     * @param plot      the name of the plot class of the building, or an empty text
     * @param plaza     true for the building of the plaza
     * @param minVersion the first plan version of the row
     * @param water     true for a building near the water
     */
    public record PlanRow(String kind, int minLevel, int maxLevel, List<List<Identifier>> buildings,
            String plot, boolean plaza, int minVersion, boolean water) {
        public PlanRow {
            Objects.requireNonNull(kind, "kind");
            Objects.requireNonNull(plot, "plot");
            if (minLevel < 1 || maxLevel < minLevel) {
                throw new IllegalArgumentException("Bad levels of the plan row " + kind + ": " + minLevel + " to "
                        + maxLevel);
            }
            buildings = buildings.stream().map(List::copyOf).toList();
        }

        /** A row with no plot class. */
        public PlanRow(String kind, int minLevel, int maxLevel, List<List<Identifier>> buildings) {
            this(kind, minLevel, maxLevel, buildings, "");
        }

        /** A row that is not the building of the plaza. */
        public PlanRow(String kind, int minLevel, int maxLevel, List<List<Identifier>> buildings, String plot) {
            this(kind, minLevel, maxLevel, buildings, plot, false);
        }

        /** A row of all the plan versions. */
        public PlanRow(String kind, int minLevel, int maxLevel, List<List<Identifier>> buildings, String plot,
                boolean plaza) {
            this(kind, minLevel, maxLevel, buildings, plot, plaza, 1, false);
        }

        /** True if the row names a plot class. */
        public boolean hasPlot() {
            return !plot.isEmpty();
        }

        /** True if the row applies to a village of a start level. */
        public boolean applies(int level) {
            return level >= minLevel && level <= maxLevel;
        }

        /** True if the row applies to a village of a start level in a world of a plan version. */
        public boolean applies(int level, int version) {
            return applies(level) && version >= minVersion;
        }
    }

    /** Volatile: the threads of the world generation read the requirements. */
    private static volatile Table current = Table.EMPTY;

    /** The current requirements of the buildings, in their order. */
    public static List<Requirement> get() {
        return current.buildings();
    }

    /** The current requirements of the land outside the palisade, in their order (see {@link VillageLand}). */
    public static List<Requirement> land() {
        return current.land();
    }

    /** The current buildings that a village needs before it leaves a tier (see {@link TierGate}). */
    public static List<TierGate.Gate> gates() {
        return current.gates();
    }

    /** The current rows of the village plan, in their order (see {@link PlanRow}). */
    public static List<PlanRow> plan() {
        return current.plan();
    }

    public static void onAddReloadListener(AddServerReloadListenersEvent event) {
        event.addListener(Identifier.fromNamespaceAndPath(FolkholdWorld.MOD_ID, "village_building_table"),
                new VillageBuildingTable());
    }

    @Override
    protected Table prepare(ResourceManager manager, ProfilerFiller profiler) {
        Optional<Resource> resource = manager.getResource(FILE);
        if (resource.isEmpty()) {
            FolkholdWorld.LOGGER.warn("No village building table {}: the villages need no building", FILE);
            return Table.EMPTY;
        }
        try (Reader reader = resource.get().openAsReader()) {
            JsonObject json = JsonParser.parseReader(reader).getAsJsonObject();
            return new Table(parse(json), parseLand(json), parseGates(json), parsePlan(json));
        } catch (IOException | RuntimeException e) {
            FolkholdWorld.LOGGER.error("The village building table {} is not valid: the villages need no building",
                    FILE, e);
            return Table.EMPTY;
        }
    }

    @Override
    protected void apply(Table table, ResourceManager manager, ProfilerFiller profiler) {
        current = table;
    }

    /**
     * Reads the requirements.
     *
     * @param json the content of the file
     * @return the requirements, in their order
     * @throws RuntimeException if the content is not valid
     */
    public static List<Requirement> parse(JsonObject json) {
        return requirements(GsonHelper.getAsJsonArray(json, "buildings"));
    }

    /**
     * Reads the requirements of the land outside the palisade.
     *
     * @param json the content of the file
     * @return the requirements, in their order. Empty when the file has no {@code land}
     * @throws RuntimeException if the content is not valid
     */
    public static List<Requirement> parseLand(JsonObject json) {
        return json.has("land") ? requirements(GsonHelper.getAsJsonArray(json, "land")) : List.of();
    }

    /**
     * Reads the buildings that a village needs before it leaves a tier.
     *
     * @param json the content of the file
     * @return the gates of the tiers. Empty when the file has no {@code next_tier}
     * @throws RuntimeException if the content is not valid
     */
    public static List<TierGate.Gate> parseGates(JsonObject json) {
        if (!json.has("next_tier")) {
            return List.of();
        }
        List<TierGate.Gate> gates = new ArrayList<>();
        for (JsonElement element : GsonHelper.getAsJsonArray(json, "next_tier")) {
            JsonObject gate = element.getAsJsonObject();
            List<String> kinds = new ArrayList<>();
            for (JsonElement kind : GsonHelper.getAsJsonArray(gate, "buildings")) {
                kinds.add(GsonHelper.convertToString(kind, "building"));
            }
            gates.add(new TierGate.Gate(GsonHelper.getAsString(gate, "tier"), kinds));
        }
        return List.copyOf(gates);
    }

    /**
     * Reads the rows of the village plan.
     *
     * @param json the content of the file
     * @return the rows, in their order. Empty when the file has no {@code plan}
     * @throws RuntimeException if the content is not valid
     */
    public static List<PlanRow> parsePlan(JsonObject json) {
        if (!json.has("plan")) {
            return List.of();
        }
        List<PlanRow> rows = new ArrayList<>();
        for (JsonElement element : GsonHelper.getAsJsonArray(json, "plan")) {
            JsonObject row = element.getAsJsonObject();
            List<List<Identifier>> groups = new ArrayList<>();
            for (JsonElement entry : GsonHelper.getAsJsonArray(row, "buildings")) {
                List<Identifier> group = new ArrayList<>();
                if (entry.isJsonArray()) {
                    entry.getAsJsonArray().forEach(id -> group.add(id(id)));
                } else {
                    group.add(id(entry));
                }
                groups.add(group);
            }
            rows.add(new PlanRow(GsonHelper.getAsString(row, "kind"), GsonHelper.getAsInt(row, "min_level"),
                    GsonHelper.getAsInt(row, "max_level", Integer.MAX_VALUE), groups,
                    GsonHelper.getAsString(row, "plot", ""), GsonHelper.getAsBoolean(row, "plaza", false),
                    GsonHelper.getAsInt(row, "min_plan_version", 1),
                    GsonHelper.getAsBoolean(row, "water", false)));
        }
        return List.copyOf(rows);
    }

    private static Identifier id(JsonElement element) {
        return Identifier.parse(GsonHelper.convertToString(element, "building"));
    }

    private static List<Requirement> requirements(JsonArray array) {
        List<Requirement> requirements = new ArrayList<>();
        for (JsonElement element : array) {
            JsonObject building = element.getAsJsonObject();
            requirements.add(new Requirement(GsonHelper.getAsString(building, "kind"),
                    GsonHelper.getAsInt(building, "min_level")));
        }
        return List.copyOf(requirements);
    }
}
