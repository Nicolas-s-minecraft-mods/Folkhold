package io.github.nicolasgoyon.folkhold.world.gametest;

import com.google.gson.JsonObject;
import io.github.nicolasgoyon.folkhold.core.gametest.GameTest;
import io.github.nicolasgoyon.folkhold.core.gametest.GameTestHolder;
import io.github.nicolasgoyon.folkhold.world.FolkholdWorld;
import io.github.nicolasgoyon.folkhold.world.village.building.BuildingCatalogue;
import io.github.nicolasgoyon.folkhold.world.village.building.BuildingFiles;
import io.github.nicolasgoyon.folkhold.world.village.building.BuildingMeta;
import io.github.nicolasgoyon.folkhold.world.village.building.BuildingTemplates;
import io.github.nicolasgoyon.folkhold.world.village.building.BuildingWriter;
import io.github.nicolasgoyon.folkhold.world.village.building.TemplateTags;
import io.github.nicolasgoyon.folkhold.world.workshop.Definition;
import io.github.nicolasgoyon.folkhold.world.workshop.Plot;
import io.github.nicolasgoyon.folkhold.world.workshop.PlotArea;
import io.github.nicolasgoyon.folkhold.world.workshop.PlotExport;
import io.github.nicolasgoyon.folkhold.world.workshop.PlotStatus;
import io.github.nicolasgoyon.folkhold.world.workshop.PlotStatus.Warning;
import io.github.nicolasgoyon.folkhold.world.workshop.Workshop;
import io.github.nicolasgoyon.folkhold.world.workshop.WorkshopGrid;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.OptionalInt;
import java.util.TreeMap;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Vec3i;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.resources.Identifier;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.Rotation;

/**
 * In-game tests of the building workshop: the look at a plot, the size of a building and the exported files. The plots
 * are far from the other tests.
 */
@GameTestHolder(FolkholdWorld.MOD_ID)
public final class WorkshopGameTests {
    private static final String BATCH = "building_workshop";
    /** The distance of the plots from the other tests, in blocks. */
    private static final int FAR = 20_000;
    private static final Identifier COTTAGE = id("village/house_cottage");

    private WorkshopGameTests() {
    }

    private static Identifier id(String path) {
        return Identifier.fromNamespaceAndPath(FolkholdWorld.MOD_ID, path);
    }

    /** One building of each type in each style. */
    private static List<BuildingMeta> samples() {
        Map<String, BuildingMeta> samples = new TreeMap<>();
        for (BuildingMeta meta : BuildingCatalogue.all().values()) {
            if (meta.source().equals(BuildingTemplates.SCRIPT_SOURCE) && !meta.structure().getPath()
                    .contains("test/")) {
                samples.putIfAbsent(meta.styles() + meta.type() + meta.tier(), meta);
            }
        }
        return List.copyOf(samples.values());
    }

    private static PlotArea area(GameTestHelper helper, int index) {
        return new PlotArea(helper.getLevel(), WorkshopGrid.corner(index, helper.getLevel().getMinY() + 20)
                .offset(FAR, 0, FAR), 14);
    }

    private static PlotArea placed(GameTestHelper helper, Plot plot, BuildingMeta meta) {
        PlotArea area = area(helper, plot.index());
        Workshop.placeCatalogue(area, plot, meta);
        return area;
    }

    private static Plot plot(int index, BuildingMeta meta) {
        return new Plot(index, Definition.of(meta), false);
    }

    /** A building that no player changed has no change, and its export gives the files of the catalogue. */
    @GameTest(template = "empty", batch = BATCH, timeoutTicks = 400)
    public static void unchangedBuildingGivesTheSameFiles(GameTestHelper helper) {
        List<String> problems = new ArrayList<>();
        int index = 0;
        for (BuildingMeta meta : samples()) {
            Plot plot = plot(index++, meta);
            PlotArea area = placed(helper, plot, meta);
            PlotStatus status = Workshop.look(area, plot);
            if (status.changed()) {
                problems.add(meta.id() + " is changed");
            }
            PlotExport export = Workshop.export(area, plot, status).orElseThrow();
            if (!export.size().equals(new Vec3i(meta.width(), meta.height(), meta.depth()))) {
                problems.add(meta.id() + " has the size " + export.size().toShortString());
            }
            if (!export.meta().entrance().equals(meta.entrance()) || export.meta().beds() != meta.beds()
                    || !export.meta().sign().map(BuildingMeta.Sign::pos).equals(meta.sign().map(
                            BuildingMeta.Sign::pos))) {
                problems.add(meta.id() + " has other markers: " + export.meta());
            }
            export.structures().forEach((template, tag) -> compare(helper, template, tag, problems));
        }
        helper.assertTrue(problems.isEmpty(), problems.size() + " problems: " + String.join("\n", problems.subList(0,
                Math.min(20, problems.size()))));
        helper.succeed();
    }

    /** Compares an exported template with the template of the mod. A position with no block is air in the plot. */
    private static void compare(GameTestHelper helper, Identifier template, CompoundTag tag, List<String> problems) {
        CompoundTag expected = helper.getLevel().getStructureManager().get(template).orElseThrow()
                .save(new CompoundTag());
        Map<BlockPos, String> before = TemplateTags.states(expected);
        Map<BlockPos, String> after = TemplateTags.states(tag);
        for (Map.Entry<BlockPos, String> entry : before.entrySet()) {
            String now = after.getOrDefault(entry.getKey(), "minecraft:air");
            if (!now.equals(entry.getValue())) {
                problems.add(template + " " + entry.getKey().toShortString() + ": " + entry.getValue() + " is " + now);
                return;
            }
        }
        for (Map.Entry<BlockPos, String> entry : after.entrySet()) {
            if (!before.containsKey(entry.getKey()) && !entry.getValue().equals("minecraft:air")) {
                problems.add(template + " " + entry.getKey().toShortString() + ": new block " + entry.getValue());
                return;
            }
        }
    }

    /**
     * A building of 12 × 20 in place of a cottage of 9 × 9: the export has the new size and no problem. The cottage has
     * pieces of the tiers 2 and 3, thus the plot has the warning about them.
     */
    @GameTest(template = "empty", batch = BATCH)
    public static void largerBuildingHasItsSize(GameTestHelper helper) {
        BuildingMeta meta = BuildingCatalogue.all().get(COTTAGE);
        Plot plot = plot(100, meta);
        PlotArea area = placed(helper, plot, meta);
        area.clear();
        plot.setBox(Optional.empty());
        for (int x = 0; x < 12; x++) {
            for (int z = 0; z < 20; z++) {
                set(area, 10 + x, 0, z, Blocks.OAK_PLANKS);
                if (x == 0 || z == 0 || x == 11 || z == 19) {
                    set(area, 10 + x, 1, z, x == 5 && z == 0 ? Blocks.OAK_DOOR : Blocks.OAK_LOG);
                    set(area, 10 + x, 2, z, Blocks.OAK_LOG);
                }
                set(area, 10 + x, 3, z, Blocks.OAK_SLAB);
            }
        }
        area.setDoor(area.findDoor());
        PlotStatus status = Workshop.look(area, plot);
        helper.assertTrue(status.changed(), "The plot has no change");
        helper.assertValueEqual(status.warnings(), List.of(Warning.NO_SIGN, Warning.LARGER, Warning.STEPS),
                "warnings");
        BuildingMeta exported = Workshop.export(area, plot, status).orElseThrow().meta();
        helper.assertValueEqual(new Vec3i(exported.width(), exported.height(), exported.depth()),
                new Vec3i(12, 4, 20), "size");
        helper.assertValueEqual(exported.entrance().orElseThrow().pos(), new BlockPos(5, 1, 0), "entrance");
        List<String> warnings = new ArrayList<>();
        JsonObject json = BuildingWriter.write(exported);
        helper.assertValueEqual(BuildingFiles.parse(COTTAGE, json, warnings::add), exported, "metadata");
        helper.assertTrue(warnings.isEmpty(), "Warnings: " + warnings);
        helper.succeed();
    }

    /** The box keeps its size after the removal of a wall, until the player asks for a new box. */
    @GameTest(template = "empty", batch = BATCH)
    public static void boxBecomesSmallerOnRequestOnly(GameTestHelper helper) {
        BuildingMeta meta = BuildingCatalogue.all().get(COTTAGE);
        Plot plot = plot(101, meta);
        PlotArea area = placed(helper, plot, meta);
        int west = Workshop.boxOf(meta).minX();
        for (int y = 0; y <= meta.height(); y++) {
            for (int z = 0; z < meta.depth(); z++) {
                set(area, west, y, z, y == 0 ? PlotArea.FILLER : Blocks.AIR);
            }
        }
        helper.assertValueEqual(Workshop.look(area, plot).box().orElseThrow().getXSpan(), meta.width(), "width");
        plot.setBox(Optional.empty());
        helper.assertValueEqual(Workshop.look(area, plot).box().orElseThrow().getXSpan(), meta.width() - 1,
                "new width");
        helper.succeed();
    }

    /** A turned building has its depth as its width, and an open door is not a change. */
    @GameTest(template = "empty", batch = BATCH)
    public static void turnedStructureStaysOnThePlot(GameTestHelper helper) {
        BuildingMeta meta = BuildingCatalogue.all().get(id("village/valeholm/job_baker"));
        Plot plot = plot(102, meta);
        PlotArea area = placed(helper, plot, meta);
        CompoundTag tag = area.capture(Workshop.boxOf(meta));
        helper.assertTrue(Workshop.replace(area, plot, tag, Rotation.CLOCKWISE_90, 0), "The structure is too large");
        PlotStatus status = Workshop.look(area, plot);
        helper.assertValueEqual(status.box().orElseThrow().getXSpan(), meta.depth(), "width");
        helper.assertValueEqual(status.box().orElseThrow().getZSpan(), meta.width(), "depth");
        helper.assertValueEqual(status.box().orElseThrow().minZ(), 0, "front");
        helper.assertTrue(area.door().isPresent(), "No door marker");
        area.setDoor(OptionalInt.empty());
        helper.assertTrue(Workshop.look(area, plot).warnings().contains(Warning.NO_DOOR), "No warning for the door");
        helper.succeed();
    }

    /** The top of a building is below the height limit of a building file, also for a building above the ground. */
    @GameTest(template = "empty", batch = BATCH)
    public static void buildingStaysBelowTheHeightLimit(GameTestHelper helper) {
        BuildingMeta meta = BuildingCatalogue.all().get(COTTAGE);
        Plot plot = plot(103, meta);
        PlotArea area = placed(helper, plot, meta);
        CompoundTag tag = area.capture(Workshop.boxOf(meta));
        int highest = BuildingFiles.MAX_SIZE - meta.height();
        helper.assertFalse(Workshop.replace(area, plot, tag, Rotation.NONE, highest + 1), "The building is too high");
        helper.assertFalse(Workshop.look(area, plot).changed(), "The refused move changed the plot");
        helper.assertTrue(Workshop.replace(area, plot, tag, Rotation.NONE, highest), "The building is below the limit");
        helper.assertFalse(Workshop.look(area, plot).warnings().contains(Warning.TOO_HIGH), "Warning below the limit");
        set(area, 20, BuildingFiles.MAX_SIZE, 5, Blocks.OAK_PLANKS);
        helper.assertTrue(Workshop.look(area, plot).warnings().contains(Warning.TOO_HIGH), "No warning for the height");
        helper.succeed();
    }

    private static void set(PlotArea area, int x, int y, int z, Block block) {
        area.level().setBlock(area.corner().offset(x, y, z), block.defaultBlockState(), Block.UPDATE_CLIENTS
                | Block.UPDATE_KNOWN_SHAPE);
    }
}
