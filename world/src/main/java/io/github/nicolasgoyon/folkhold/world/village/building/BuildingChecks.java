package io.github.nicolasgoyon.folkhold.world.village.building;

import io.github.nicolasgoyon.folkhold.world.economy.EconomyData;
import io.github.nicolasgoyon.folkhold.world.village.TemplateSigns;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Vec3i;
import net.minecraft.resources.Identifier;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.JigsawBlock;
import net.minecraft.world.level.levelgen.structure.templatesystem.StructurePlaceSettings;
import net.minecraft.world.level.levelgen.structure.templatesystem.StructureTemplate;
import net.minecraft.world.level.levelgen.structure.templatesystem.StructureTemplateManager;

/**
 * The checks of a building file against its templates.
 *
 * <ul>
 *   <li>Errors: a template that does not exist, a template with another size than the metadata, a job that the
 *       server does not know, a door connector that is not at the entrance.</li>
 *   <li>Warnings: other counts of beds than the metadata, another job sign than the metadata, no door connector.</li>
 * </ul>
 */
public final class BuildingChecks {
    /** The name of the jigsaw connector of the door of a building: the connector of a plot targets it. */
    public static final Identifier HOUSE_FRONT = Identifier.fromNamespaceAndPath("folkhold_world",
            "house_front");

    private BuildingChecks() {
    }

    /**
     * The problems of a building.
     *
     * @param meta      the metadata of the building
     * @param templates the structure templates of the server
     * @return the problems, the errors first
     */
    public static List<BuildingCatalogue.Problem> check(BuildingMeta meta, StructureTemplateManager templates) {
        List<BuildingCatalogue.Problem> problems = new ArrayList<>();
        Vec3i size = new Vec3i(meta.width(), meta.height(), meta.depth());
        Optional<StructureTemplate> base = templates.get(BuildingCatalogue.template(meta.structure()));
        if (base.isEmpty()) {
            problems.add(error(meta, "no template " + meta.structure()));
            return problems;
        }
        if (!base.get().getSize().equals(size)) {
            problems.add(error(meta, "the template " + meta.structure() + " has the size "
                    + base.get().getSize().toShortString() + ", not " + size.toShortString()));
        }
        for (Map.Entry<String, Identifier> variant : meta.variants().entrySet()) {
            Optional<StructureTemplate> template = templates.get(BuildingCatalogue.template(variant.getValue()));
            if (template.isEmpty()) {
                problems.add(error(meta, "no template " + variant.getValue() + " for the variant "
                        + variant.getKey()));
            } else if (!template.get().getSize().equals(size)) {
                problems.add(error(meta, "the template " + variant.getValue() + " of the variant " + variant.getKey()
                        + " has another size than the base template"));
            }
        }
        for (Identifier step : meta.steps().values()) {
            if (templates.get(step).isEmpty()) {
                problems.add(error(meta, "no template " + step + " for a step"));
            }
        }
        meta.cellar().filter(cellar -> templates.get(cellar).isEmpty())
                .ifPresent(cellar -> problems.add(error(meta, "no template " + cellar + " for the cellar")));
        if (meta.job().isPresent() && !EconomyData.jobs().isEmpty()
                && !EconomyData.jobs().containsKey(meta.job().get())) {
            problems.add(error(meta, "unknown job " + meta.job().get()));
        }
        meta.entrance().ifPresent(entrance -> {
            List<StructureTemplate.StructureBlockInfo> fronts = base.get().filterBlocks(BlockPos.ZERO,
                    new StructurePlaceSettings(), Blocks.JIGSAW).stream()
                    .filter(info -> info.nbt() != null
                            && HOUSE_FRONT.toString().equals(info.nbt().getStringOr("name", "")))
                    .toList();
            if (fronts.isEmpty()) {
                problems.add(warning(meta, "no door connector " + HOUSE_FRONT + ": the village plan adds one at the"
                        + " entrance"));
            } else if (fronts.stream().noneMatch(info -> info.pos().equals(entrance.pos())
                    && JigsawBlock.getFrontFacing(info.state()) == entrance.side())) {
                problems.add(error(meta, "the door connector is not at the entrance "
                        + entrance.pos().toShortString() + " " + entrance.side().getName()));
            }
        });
        TemplateSigns signs = TemplateSigns.of(meta.structure(), base.get());
        if (signs.beds() != meta.beds()) {
            problems.add(warning(meta, "the template has " + signs.beds() + " beds, the metadata says "
                    + meta.beds()));
        }
        // A building of a higher tier has one job sign of its job on each storey.
        if (meta.job().isPresent() && !signs.jobs().stream().allMatch(meta.job().get()::equals)) {
            problems.add(warning(meta, "the job signs of the template are " + signs.jobs() + ", the metadata says "
                    + meta.job().get()));
        }
        problems.sort((a, b) -> Boolean.compare(b.error(), a.error()));
        return problems;
    }

    private static BuildingCatalogue.Problem error(BuildingMeta meta, String message) {
        return new BuildingCatalogue.Problem(meta.id(), true, message);
    }

    private static BuildingCatalogue.Problem warning(BuildingMeta meta, String message) {
        return new BuildingCatalogue.Problem(meta.id(), false, message);
    }
}
