package io.github.nicolasgoyon.folkhold.world.workshop;

import io.github.nicolasgoyon.folkhold.blocks.block.JobSignBlockEntity;
import io.github.nicolasgoyon.folkhold.core.sim.economy.Job;
import io.github.nicolasgoyon.folkhold.world.FolkholdWorld;
import io.github.nicolasgoyon.folkhold.world.economy.EconomyData;
import io.github.nicolasgoyon.folkhold.world.village.VillageBeds;
import io.github.nicolasgoyon.folkhold.world.village.building.BuildingChecks;
import io.github.nicolasgoyon.folkhold.world.village.building.BuildingMeta;
import io.github.nicolasgoyon.folkhold.world.village.building.BuildingStubs;
import io.github.nicolasgoyon.folkhold.world.village.building.BuildingTemplates;
import io.github.nicolasgoyon.folkhold.world.village.building.PaletteProcessor;
import io.github.nicolasgoyon.folkhold.world.village.building.TemplateTags;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.OptionalInt;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.HolderGetter;
import net.minecraft.core.Vec3i;
import net.minecraft.core.registries.Registries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.NbtUtils;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.levelgen.structure.BoundingBox;
import net.minecraft.world.level.levelgen.structure.templatesystem.StructurePlaceSettings;
import net.minecraft.world.level.levelgen.structure.templatesystem.StructureTemplate;

/**
 * The files of a building from the blocks of its plot: the metadata and the structure templates.
 *
 * <ul>
 *   <li>The size of the building comes from the box of the plot. The box always has the layer 0 of the plot, thus the
 *       floor layer of the building.</li>
 *   <li>The door marker gives the entrance. The template gets the door connector there (see
 *       {@link BuildingChecks#HOUSE_FRONT}).</li>
 *   <li>The first sign of the job or of the type gives the sign anchor. Each job sign gets the job of the definition.
 *       The heads of the beds give the number of home beds.</li>
 *   <li>A building of the catalogue keeps the ids of its templates. It gets a new template for each biome variant that
 *       it has. A block that the player did not change has the block of the variant in the catalogue. With a palette,
 *       the other blocks of the variant come from the palette rules (see {@link PaletteProcessor}). With no palette,
 *       all the variants have the same blocks.</li>
 *   <li>A building that a player made has one template and no variant.</li>
 * </ul>
 *
 * @param meta       the metadata
 * @param structures the structure tag of each template, by id
 */
public record PlotExport(BuildingMeta meta, Map<Identifier, CompoundTag> structures) {
    /** The palette rule set of the buildings of the mod. */
    static final Identifier PALETTE = Identifier.fromNamespaceAndPath(FolkholdWorld.MOD_ID, "village");

    /**
     * Makes the files of a building.
     *
     * @param area       the plot
     * @param bounds     the box of the building, relative to the plot
     * @param door       the x of the door marker
     * @param definition the definition of the building
     * @param original   the building of the catalogue, with its template, or empty for a building that a player made
     * @return the files
     */
    public static PlotExport of(PlotArea area, BoundingBox bounds, OptionalInt door, Definition definition,
            Optional<Original> original) {
        BoundingBox box = withFloor(bounds);
        CompoundTag tag = area.capture(box);
        int groundY = 1 - box.minY();
        setJob(tag, definition);
        List<BlockPos> keep = original.map(value -> value.keep(tag, box)).orElse(List.of());
        Optional<BuildingMeta.Sign> sign = sign(tag, definition);
        Optional<BuildingMeta.Entrance> entrance = entrance(box, door, definition, original).map(x ->
                new BuildingMeta.Entrance(new BlockPos(x - box.minX(), groundY, 0), Direction.NORTH));
        entrance.ifPresent(value -> TemplateTags.addConnector(tag, value.pos(), value.side(),
                BuildingChecks.HOUSE_FRONT.toString()));
        Optional<BuildingMeta> old = original.map(Original::meta);
        Identifier structure = old.map(BuildingMeta::structure).orElse(definition.id());
        Map<String, Identifier> variants = old.map(BuildingMeta::variants).orElse(Map.of());
        int beds = definition.type().equals(VillageBeds.GARRISON_TYPE) ? 0 : BuildingStubs.beds(tag);
        int workBlocks = old.filter(value -> value.job().equals(definition.job())).map(BuildingMeta::workBlocks)
                .orElse(0);
        BuildingMeta meta = new BuildingMeta(definition.id(), definition.type(), definition.job(), definition.tier(),
                old.map(BuildingMeta::steps).orElse(Map.of()), old.flatMap(BuildingMeta::cellar),
                definition.styles(),
                definition.culture(), old.flatMap(BuildingMeta::replaces), structure, variants,
                box.getXSpan(), box.getZSpan(), box.getYSpan(), entrance, groundY,
                definition.palette() ? Optional.of(PALETTE) : Optional.empty(), definition.palette() ? keep : List.of(),
                old.map(BuildingMeta::foundation).orElse(BuildingMeta.Foundation.FILL), sign, beds, workBlocks,
                definition.pools(), definition.author(), definition.source(), definition.license());
        Map<Identifier, CompoundTag> structures = new LinkedHashMap<>();
        structures.put(structure, tag);
        variants.forEach((variant, id) -> structures.put(id, definition.palette()
                ? variant(area.level(), tag, variant, original.orElseThrow().unchanged(tag, box, variant))
                : tag.copy()));
        return new PlotExport(meta, structures);
    }

    /**
     * A building of the catalogue.
     *
     * @param meta     the metadata
     * @param tag      the structure tag of its base template
     * @param variants the structure tag of the template of each biome variant
     * @param origin   the position of its template on the plot
     */
    public record Original(BuildingMeta meta, CompoundTag tag, Map<String, CompoundTag> variants, BlockPos origin) {
        /**
         * The blocks of a variant of the catalogue at the positions where the base template did not change.
         *
         * @param current the new structure tag of the base template
         * @param box     the box of the building, relative to the plot
         * @param variant the name of the biome variant
         * @return the block states, by position in the new template
         */
        private Map<BlockPos, CompoundTag> unchanged(CompoundTag current, BoundingBox box, String variant) {
            Map<BlockPos, String> before = TemplateTags.states(tag);
            Map<BlockPos, String> now = TemplateTags.states(current);
            Map<BlockPos, CompoundTag> states = new HashMap<>();
            for (TemplateTags.Entry entry : TemplateTags.entries(variants.getOrDefault(variant, new CompoundTag()))) {
                BlockPos moved = moved(entry.pos(), box);
                if (before.containsKey(entry.pos()) && before.get(entry.pos()).equals(now.get(moved))) {
                    states.put(moved, entry.state());
                }
            }
            return states;
        }

        /** The position in the new template of a position of the template of the catalogue. */
        private BlockPos moved(BlockPos pos, BoundingBox box) {
            return pos.offset(origin).offset(-box.minX(), -box.minY(), -box.minZ());
        }

        /** The positions that keep their blocks in the variants: the same block is at the same place of the plot. */
        private List<BlockPos> keep(CompoundTag current, BoundingBox box) {
            if (meta.paletteKeep().isEmpty()) {
                return List.of();
            }
            Map<BlockPos, String> before = TemplateTags.states(tag);
            Map<BlockPos, String> now = TemplateTags.states(current);
            List<BlockPos> kept = new ArrayList<>();
            for (BlockPos pos : meta.paletteKeep()) {
                BlockPos moved = moved(pos, box);
                if (now.containsKey(moved) && blockOf(now.get(moved)).equals(blockOf(before.getOrDefault(pos, "")))) {
                    kept.add(moved);
                }
            }
            return kept;
        }

        private static String blockOf(String state) {
            int properties = state.indexOf('[');
            return properties < 0 ? state : state.substring(0, properties);
        }
    }

    /** The box with the layer 0 of the plot and one layer above it, where the entrance is. */
    static BoundingBox withFloor(BoundingBox box) {
        return new BoundingBox(box.minX(), Math.min(box.minY(), 0), box.minZ(), box.maxX(), Math.max(box.maxY(), 1),
                box.maxZ());
    }

    /**
     * The x of the entrance on the plot: the door marker, or the middle of the front with no marker in front of the
     * building. A field or a mill of the catalogue has no entrance.
     */
    private static Optional<Integer> entrance(BoundingBox box, OptionalInt door, Definition definition,
            Optional<Original> original) {
        if (door.isPresent() && door.getAsInt() >= box.minX() && door.getAsInt() <= box.maxX()) {
            return Optional.of(door.getAsInt());
        }
        if (!definition.needsDoor() || original.filter(value -> value.meta().entrance().isEmpty()).isPresent()) {
            return Optional.empty();
        }
        return Optional.of((box.minX() + box.maxX()) / 2);
    }

    /** Gives each job sign the job of the building, with the icon of the job. */
    private static void setJob(CompoundTag tag, Definition definition) {
        if (definition.job().isEmpty()) {
            return;
        }
        String id = definition.job().get();
        Job job = EconomyData.jobs().get(id);
        for (TemplateTags.Entry entry : TemplateTags.entries(tag)) {
            if (!entry.state().getStringOr("Name", "").equals(BuildingTemplates.JOB_SIGN)) {
                continue;
            }
            CompoundTag nbt = entry.nbt() == null ? new CompoundTag() : entry.nbt().copy();
            if (nbt.getStringOr(JobSignBlockEntity.JOB, "").equals(id)) {
                continue;
            }
            nbt.putString("id", BuildingTemplates.JOB_SIGN);
            nbt.putString(JobSignBlockEntity.JOB, id);
            nbt.remove(JobSignBlockEntity.ICON);
            if (job != null && !job.recipe().outputs().isEmpty()) {
                nbt.putString(JobSignBlockEntity.ICON, job.recipe().outputs().get(0).item());
            }
            TemplateTags.setBlock(tag, entry.pos(), entry.state(), nbt);
        }
    }

    /** The anchor of the first sign of the job or of the type, or empty for a building with no such sign. */
    private static Optional<BuildingMeta.Sign> sign(CompoundTag tag, Definition definition) {
        Optional<String> block = signBlock(definition);
        if (block.isEmpty()) {
            return Optional.empty();
        }
        return TemplateTags.find(tag, block.get()).stream().findFirst().map(pos -> {
            CompoundTag properties = TemplateTags.blockState(tag, pos).getCompoundOrEmpty("Properties");
            Direction facing = Optional.ofNullable(Direction.byName(properties.getStringOr("facing", "")))
                    .orElse(Direction.NORTH);
            return new BuildingMeta.Sign(pos, facing, definition.job().isPresent() ? "job" : "building",
                    properties.getStringOr("form", BuildingMeta.Sign.POST), properties.getString("size"));
        });
    }

    /** The id of the sign block of a building: the job sign, or the building sign of its type. */
    static Optional<String> signBlock(Definition definition) {
        return definition.job().isPresent() ? Optional.of(BuildingTemplates.JOB_SIGN)
                : BuildingTemplates.signKind(definition.type()).map(kind -> BuildingTemplates.BUILDING_SIGN + kind);
    }

    /**
     * The template of a biome variant: the blocks of the base template with the palette rules of the variant.
     *
     * @param level   the level
     * @param base    the structure tag of the base template
     * @param variant the name of the biome variant
     * @param known   the blocks of the variant that do not come from the rules, by position
     * @return the structure tag of the variant
     */
    static CompoundTag variant(ServerLevel level, CompoundTag base, String variant,
            Map<BlockPos, CompoundTag> known) {
        HolderGetter<Block> blocks = level.registryAccess().lookupOrThrow(Registries.BLOCK);
        List<TemplateTags.Entry> entries = TemplateTags.entries(base);
        List<StructureTemplate.StructureBlockInfo> originals = entries.stream().map(entry ->
                new StructureTemplate.StructureBlockInfo(entry.pos(), NbtUtils.readBlockState(blocks, entry.state()),
                        entry.nbt())).toList();
        PaletteProcessor processor = new PaletteProcessor(PALETTE, variant, List.of());
        StructurePlaceSettings settings = new StructurePlaceSettings();
        List<StructureTemplate.StructureBlockInfo> processed = new ArrayList<>();
        for (StructureTemplate.StructureBlockInfo info : originals) {
            processed.add(processor.process(level, BlockPos.ZERO, BlockPos.ZERO, info, info, settings, null));
        }
        processed = processor.finalizeProcessing(level, BlockPos.ZERO, BlockPos.ZERO, originals, processed, settings);
        CompoundTag tag = base.copy();
        List<CompoundTag> states = new ArrayList<>();
        for (int i = 0; i < processed.size(); i++) {
            CompoundTag state = known.get(entries.get(i).pos());
            boolean same = processed.get(i).state() == originals.get(i).state();
            states.add(state != null ? state : same ? entries.get(i).state()
                    : NbtUtils.writeBlockState(processed.get(i).state()));
        }
        TemplateTags.replaceStates(tag, states);
        return tag;
    }

    /** The position of the template of a building of the catalogue on its plot: at the middle of the front. */
    static BlockPos origin(BuildingMeta meta) {
        return new BlockPos(Math.max(0, (WorkshopGrid.AREA - meta.width()) / 2), 1 - meta.groundY(), 0);
    }

    /** The size of the building. */
    public Vec3i size() {
        return new Vec3i(meta.width(), meta.height(), meta.depth());
    }
}
