package io.github.nicolasgoyon.folkhold.world.command;

import com.mojang.brigadier.CommandDispatcher;
import com.mojang.brigadier.arguments.StringArgumentType;
import com.mojang.brigadier.context.CommandContext;
import io.github.nicolasgoyon.folkhold.blocks.block.SignFrame;
import io.github.nicolasgoyon.folkhold.blocks.block.SignSize;
import io.github.nicolasgoyon.folkhold.world.admin.AdminActions;
import io.github.nicolasgoyon.folkhold.world.village.GroundTraps;
import io.github.nicolasgoyon.folkhold.world.village.VillageHearts;
import io.github.nicolasgoyon.folkhold.world.village.building.BuildingCatalogue;
import java.util.Arrays;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.commands.SharedSuggestionProvider;
import net.minecraft.commands.arguments.coordinates.BlockPosArgument;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.levelgen.structure.BoundingBox;

/**
 * The debug commands of the world mod (permission level 2), for the visual checks of the playtests:
 *
 * <ul>
 *   <li>{@code /folkhold debug buildings <style> [variant]}: a grid of the buildings of a style and a biome variant
 *       near the source. One row for each building, one column for each step (see {@link DebugBuildings}). The
 *       default variant is {@value DebugBuildings#DEFAULT_VARIANT}. The style {@value DebugBuildings#CAVE} has no
 *       variant.</li>
 *   <li>{@code /folkhold debug buildings compare <building>}: one row with the template of this name in each style
 *       and each biome variant, for example {@code job_baker} or {@code job_baker_step2}.</li>
 *   <li>{@code /folkhold debug buildings files [filter]}: the building files of the catalogue, with one or more rows
 *       for each type and the building id on the name sign. The filter is the start of an id (for example
 *       {@code folkhold_world:village/valeholm/}), a type, a style or a namespace (see
 *       {@link DebugBuildings#catalogueRows}). With no filter, the grid has all the building files.</li>
 *   <li>{@code /folkhold debug signs [frame] [size]}: a row of all the signs in the 3 forms near the source, with the
 *       frame of a culture (default {@code ashmark}) and a size (default {@code standard}), see
 *       {@link DebugSigns}.</li>
 *   <li>{@code /folkhold debug traps [heart]}: the ground traps of the village of a heart, or of the nearest heart in
 *       {@value #TRAP_SEARCH} blocks (see {@link DebugTraps}). The log has one line for each group of trap cells. The
 *       check changes no block.</li>
 * </ul>
 *
 * <p>The grid changes the blocks of its box with no undo: use it in a test world. One grid runs at a time.
 */
public final class DebugCommands {
    private static final String KEY = "commands.folkhold_world.debug.buildings.";
    private static final String SIGNS = "commands.folkhold_world.debug.signs.";
    private static final String TRAPS = "commands.folkhold_world.debug.traps.";
    /** The command with no heart checks the nearest heart in this number of blocks. */
    static final int TRAP_SEARCH = 256;

    private DebugCommands() {
    }

    static void register(CommandDispatcher<CommandSourceStack> dispatcher) {
        dispatcher.register(Commands.literal("folkhold")
                .then(Commands.literal("debug")
                        .requires(source -> source.hasPermission(AdminActions.PERMISSION_LEVEL))
                        .then(Commands.literal("traps")
                                .executes(context -> traps(context.getSource(), VillageHearts.findNearest(
                                        context.getSource().getLevel(),
                                        BlockPos.containing(context.getSource().getPosition()), TRAP_SEARCH)))
                                .then(Commands.argument("heart", BlockPosArgument.blockPos())
                                        .executes(context -> traps(context.getSource(),
                                                Optional.of(BlockPosArgument.getBlockPos(context, "heart"))))))
                        .then(Commands.literal("signs")
                                .executes(context -> signs(context, "ashmark", "standard"))
                                .then(Commands.argument("frame", StringArgumentType.word())
                                        .suggests((context, builder) -> SharedSuggestionProvider.suggest(
                                                Arrays.stream(SignFrame.values()).map(SignFrame::getSerializedName),
                                                builder))
                                        .executes(context -> signs(context,
                                                StringArgumentType.getString(context, "frame"), "standard"))
                                        .then(Commands.argument("size", StringArgumentType.word())
                                                .suggests((context, builder) -> SharedSuggestionProvider.suggest(
                                                        Arrays.stream(SignSize.values())
                                                                .map(SignSize::getSerializedName), builder))
                                                .executes(context -> signs(context,
                                                        StringArgumentType.getString(context, "frame"),
                                                        StringArgumentType.getString(context, "size"))))))
                        .then(Commands.literal("buildings")
                                .then(Commands.literal("files")
                                        .executes(context -> files(context, ""))
                                        .then(Commands.argument("filter", StringArgumentType.greedyString())
                                                .executes(context -> files(context,
                                                        StringArgumentType.getString(context, "filter")))))
                                .then(Commands.literal("compare")
                                        .then(Commands.argument("building", StringArgumentType.word())
                                                .suggests((context, builder) -> SharedSuggestionProvider.suggest(
                                                        DebugBuildings.buildingNames(context.getSource().getLevel()
                                                                .getStructureManager().listTemplates()), builder))
                                                .executes(DebugCommands::compare)))
                                .then(Commands.argument("style", StringArgumentType.word())
                                        .suggests((context, builder) -> SharedSuggestionProvider.suggest(
                                                DebugBuildings.STYLES, builder))
                                        .executes(context -> style(context, DebugBuildings.DEFAULT_VARIANT))
                                        .then(Commands.argument("variant", StringArgumentType.word())
                                                .suggests((context, builder) -> SharedSuggestionProvider.suggest(
                                                        DebugBuildings.VARIANTS, builder))
                                                .executes(context -> style(context,
                                                        StringArgumentType.getString(context, "variant"))))))));
    }

    private static int traps(CommandSourceStack source, Optional<BlockPos> heart) {
        Optional<GroundTraps.Result> result = heart.flatMap(pos -> DebugTraps.check(source.getLevel(), pos));
        if (result.isEmpty()) {
            source.sendFailure(Component.translatable(TRAPS + "no_heart"));
            return 0;
        }
        BlockPos pos = heart.get();
        int cells = result.get().trapCells();
        int groups = result.get().traps().size();
        source.sendSuccess(() -> Component.translatable(TRAPS + "success", cells, groups, pos.getX(), pos.getY(),
                pos.getZ()), true);
        return cells;
    }

    private static int signs(CommandContext<CommandSourceStack> context, String frameName, String sizeName) {
        CommandSourceStack source = context.getSource();
        Optional<SignFrame> frame = DebugSigns.frame(frameName);
        if (frame.isEmpty()) {
            source.sendFailure(Component.translatable(SIGNS + "unknown_frame", frameName));
            return 0;
        }
        Optional<SignSize> size = SignSize.byName(sizeName);
        if (size.isEmpty()) {
            source.sendFailure(Component.translatable(SIGNS + "unknown_size", sizeName));
            return 0;
        }
        BlockPos origin = BlockPos.containing(source.getPosition()).offset(2, 0, 4);
        BoundingBox box = DebugSigns.place(source.getLevel(), origin, frame.get(), size.get());
        int count = DebugSigns.columns().size();
        source.sendSuccess(() -> Component.translatable(SIGNS + "success", count, frameName, origin.getX(),
                origin.getY(), origin.getZ(), box.maxX(), box.maxY(), box.maxZ()), true);
        return count;
    }

    private static int style(CommandContext<CommandSourceStack> context, String variant) {
        CommandSourceStack source = context.getSource();
        String style = StringArgumentType.getString(context, "style");
        if (!DebugBuildings.STYLES.contains(style)) {
            source.sendFailure(Component.translatable(KEY + "unknown_style", style,
                    String.join(", ", DebugBuildings.STYLES)));
            return 0;
        }
        if (!DebugBuildings.VARIANTS.contains(variant)
                || (style.equals(DebugBuildings.CAVE) && !variant.equals(DebugBuildings.DEFAULT_VARIANT))) {
            source.sendFailure(Component.translatable(KEY + "unknown_variant", variant, style));
            return 0;
        }
        String folder = DebugBuildings.folder(style, variant);
        List<Map<Integer, ResourceLocation>> rows = DebugBuildings.styleRows(source.getLevel().getStructureManager()
                .listTemplates(), folder);
        return start(source, rows, folder);
    }

    private static int compare(CommandContext<CommandSourceStack> context) {
        CommandSourceStack source = context.getSource();
        String building = StringArgumentType.getString(context, "building");
        List<Map<Integer, ResourceLocation>> rows = DebugBuildings.compareRow(source.getLevel().getStructureManager()
                .listTemplates(), building);
        return start(source, rows, building);
    }

    private static int files(CommandContext<CommandSourceStack> context, String filter) {
        DebugBuildings.CatalogueGrid grid = DebugBuildings.catalogueRows(BuildingCatalogue.all().values(), filter,
                Optional.empty());
        return start(context.getSource(), grid.rows(), grid.labels(), filter.isEmpty() ? "*" : filter);
    }

    private static int start(CommandSourceStack source, List<Map<Integer, ResourceLocation>> rows, String what) {
        return start(source, rows, Map.of(), what);
    }

    private static int start(CommandSourceStack source, List<Map<Integer, ResourceLocation>> rows,
            Map<ResourceLocation, String> labels, String what) {
        if (rows.isEmpty()) {
            source.sendFailure(Component.translatable(KEY + "no_templates", what));
            return 0;
        }
        ServerLevel level = source.getLevel();
        BlockPos origin = DebugBuildings.originNear(BlockPos.containing(source.getPosition()));
        boolean started = DebugBuildings.start(level, origin, rows, labels,
                message -> source.sendSuccess(() -> message, false),
                (end, result) -> {
                    BoundingBox box = result.box();
                    switch (end) {
                        case PLACED -> source.sendSuccess(() -> Component.translatable(KEY + "success",
                                result.cells().size(), what, box.minX(), box.minY(), box.minZ(), box.maxX(),
                                box.maxY(), box.maxZ()), true);
                        case TIMEOUT -> source.sendFailure(Component.translatable(KEY + "timeout",
                                DebugBuildings.TIMEOUT_SECONDS));
                    }
                });
        if (!started) {
            source.sendFailure(Component.translatable(KEY + "busy"));
            return 0;
        }
        int templates = rows.stream().mapToInt(Map::size).sum();
        source.sendSuccess(() -> Component.translatable(KEY + "started", templates, what, rows.size()), false);
        return templates;
    }
}
