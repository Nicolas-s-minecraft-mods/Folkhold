package io.github.nicolasgoyon.folkhold.world.command;

import com.mojang.brigadier.CommandDispatcher;
import com.mojang.brigadier.arguments.StringArgumentType;
import com.mojang.brigadier.context.CommandContext;
import com.mojang.brigadier.exceptions.CommandSyntaxException;
import io.github.nicolasgoyon.folkhold.world.village.building.BuildingCatalogue;
import io.github.nicolasgoyon.folkhold.world.village.building.BuildingFiles;
import io.github.nicolasgoyon.folkhold.world.village.building.BuildingMeta;
import io.github.nicolasgoyon.folkhold.world.village.building.BuildingStubs;
import io.github.nicolasgoyon.folkhold.world.village.building.BuildingTemplates;
import io.github.nicolasgoyon.folkhold.world.workshop.Workshop;
import io.github.nicolasgoyon.folkhold.world.workshop.WorkshopActions;
import java.io.IOException;
import java.nio.file.Path;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.TreeMap;
import java.util.stream.Collectors;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.commands.SharedSuggestionProvider;
import net.minecraft.commands.arguments.IdentifierArgument;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.levelgen.structure.templatesystem.JigsawReplacementProcessor;
import net.minecraft.world.level.levelgen.structure.templatesystem.StructurePlaceSettings;
import net.minecraft.world.level.levelgen.structure.templatesystem.StructureTemplate;

/**
 * The commands of the building files (permission level 2):
 *
 * <ul>
 *   <li>{@code /folkhold buildings list}: the number of buildings of each type.</li>
 *   <li>{@code /folkhold buildings list <type>}: the buildings of a type, with their size and their styles.</li>
 *   <li>{@code /folkhold buildings reload}: reads the player folder {@code config/folkhold/buildings/} again and
 *       prepares the templates (see {@link BuildingTemplates}). The chat shows the problems.</li>
 *   <li>{@code /folkhold buildings place <id>}: places the template of a building at the source, with its door layer
 *       at the level of the source. The front of the template faces the north.</li>
 *   <li>{@code /folkhold buildings stub <name>}: writes a metadata file {@code <name>.json} for the structure file
 *       {@code <name>.nbt} of the player folder (see {@link BuildingStubs}).</li>
 *   <li>{@code /folkhold buildings workshop}: opens the screen of the building workshop, in a workshop world (see
 *       {@link Workshop}).</li>
 *   <li>{@code /folkhold buildings validate [id]}: the problems of all the buildings or of one building (see
 *       {@link BuildingCatalogue#validate}). The chat shows at most {@value #MAX_LINES} lines. The log has all the
 *       lines.</li>
 * </ul>
 */
public final class BuildingCommands {
    /** The most lines of a command in the chat. */
    public static final int MAX_LINES = 40;
    private static final String KEY = "commands.folkhold_world.buildings.";

    private BuildingCommands() {
    }

    static void register(CommandDispatcher<CommandSourceStack> dispatcher) {
        dispatcher.register(Commands.literal("folkhold")
                .then(Commands.literal("buildings")
                        .requires(Commands.hasPermission(Commands.LEVEL_GAMEMASTERS))
                        .then(Commands.literal("list")
                                .executes(BuildingCommands::listTypes)
                                .then(Commands.argument("type", StringArgumentType.word())
                                        .suggests((context, builder) -> SharedSuggestionProvider.suggest(
                                                BuildingFiles.TYPES, builder))
                                        .executes(BuildingCommands::listType)))
                        .then(Commands.literal("reload").executes(BuildingCommands::reload))
                        .then(Commands.literal("place")
                                .then(Commands.argument("id", IdentifierArgument.id())
                                        .suggests((context, builder) -> SharedSuggestionProvider.suggestResource(
                                                BuildingCatalogue.all().keySet(), builder))
                                        .executes(BuildingCommands::place)))
                        .then(Commands.literal("stub")
                                .then(Commands.argument("name", StringArgumentType.string())
                                        .executes(BuildingCommands::stub)))
                        .then(Commands.literal("workshop").executes(BuildingCommands::workshop))
                        .then(Commands.literal("validate")
                                .executes(BuildingCommands::validateAll)
                                .then(Commands.argument("id", IdentifierArgument.id())
                                        .suggests((context, builder) -> SharedSuggestionProvider.suggestResource(
                                                BuildingCatalogue.all().keySet(), builder))
                                        .executes(BuildingCommands::validateOne)))));
    }

    private static int listTypes(CommandContext<CommandSourceStack> context) {
        Map<String, Long> types = BuildingCatalogue.all().values().stream()
                .collect(Collectors.groupingBy(BuildingMeta::type, TreeMap::new, Collectors.counting()));
        CommandSourceStack source = context.getSource();
        source.sendSuccess(() -> Component.translatable(KEY + "list.count", BuildingCatalogue.all().size(),
                types.size()), false);
        types.forEach((type, count) -> source.sendSuccess(() -> Component.translatable(KEY + "list.type", type,
                count), false));
        return BuildingCatalogue.all().size();
    }

    private static int listType(CommandContext<CommandSourceStack> context) {
        String type = StringArgumentType.getString(context, "type");
        List<BuildingMeta> buildings = BuildingCatalogue.all().values().stream()
                .filter(meta -> meta.type().equals(type)).toList();
        CommandSourceStack source = context.getSource();
        source.sendSuccess(() -> Component.translatable(KEY + "list.of_type", buildings.size(), type), false);
        buildings.stream().limit(MAX_LINES).forEach(meta -> source.sendSuccess(() -> Component.translatable(
                KEY + "list.building", meta.id().toString(), meta.width(), meta.depth(), meta.height(),
                meta.styles().isEmpty() ? "*" : String.join(", ", meta.styles())), false));
        more(source, buildings.size());
        return buildings.size();
    }

    private static int workshop(CommandContext<CommandSourceStack> context) throws CommandSyntaxException {
        ServerPlayer player = context.getSource().getPlayerOrException();
        if (!WorkshopActions.isAllowed(player)) {
            context.getSource().sendFailure(Component.translatable(KEY + "workshop.none"));
            return 0;
        }
        WorkshopActions.sendList(player, true);
        return 1;
    }

    private static int validateAll(CommandContext<CommandSourceStack> context) {
        CommandSourceStack source = context.getSource();
        List<BuildingCatalogue.Problem> problems = BuildingCatalogue.validate(source.getServer()
                .getStructureManager());
        return report(source, problems, BuildingCatalogue.all().size());
    }

    private static int validateOne(CommandContext<CommandSourceStack> context) {
        CommandSourceStack source = context.getSource();
        Identifier id = IdentifierArgument.getId(context, "id");
        if (!BuildingCatalogue.known(id)) {
            source.sendFailure(Component.translatable(KEY + "unknown", id.toString()));
            return 0;
        }
        return report(source, BuildingCatalogue.validate(id, source.getServer().getStructureManager()), 1);
    }

    private static int reload(CommandContext<CommandSourceStack> context) {
        CommandSourceStack source = context.getSource();
        List<BuildingCatalogue.Problem> problems = BuildingTemplates.prepare(source.getServer(),
                BuildingTemplates.folder());
        source.sendSuccess(() -> Component.translatable(KEY + "reload", BuildingCatalogue.local().size(),
                BuildingTemplates.folder().toString()), true);
        return report(source, problems, BuildingCatalogue.local().size());
    }

    private static int place(CommandContext<CommandSourceStack> context) {
        CommandSourceStack source = context.getSource();
        Identifier id = IdentifierArgument.getId(context, "id");
        BuildingMeta meta = BuildingCatalogue.all().get(id);
        if (meta == null) {
            source.sendFailure(Component.translatable(KEY + "unknown", id.toString()));
            return 0;
        }
        ServerLevel level = source.getLevel();
        Identifier template = BuildingCatalogue.template(meta.structure());
        Optional<StructureTemplate> found = level.getStructureManager().get(template);
        if (found.isEmpty()) {
            source.sendFailure(Component.translatable(KEY + "no_template", template.toString()));
            return 0;
        }
        BlockPos origin = BlockPos.containing(source.getPosition()).below(meta.groundY());
        found.get().placeInWorld(level, origin, origin, new StructurePlaceSettings()
                .addProcessor(JigsawReplacementProcessor.INSTANCE), level.getRandom(), Block.UPDATE_CLIENTS);
        source.sendSuccess(() -> Component.translatable(KEY + "placed", id.toString(), origin.getX(),
                origin.getY(), origin.getZ()), true);
        return 1;
    }

    private static int stub(CommandContext<CommandSourceStack> context) {
        CommandSourceStack source = context.getSource();
        String name = StringArgumentType.getString(context, "name");
        try {
            Path file = BuildingStubs.write(BuildingTemplates.folder(), name);
            source.sendSuccess(() -> Component.translatable(KEY + "stub", file.toString()), true);
            return 1;
        } catch (IOException | RuntimeException e) {
            source.sendFailure(Component.translatable(KEY + "stub_failed", name, String.valueOf(e.getMessage())));
            return 0;
        }
    }

    private static int report(CommandSourceStack source, List<BuildingCatalogue.Problem> problems, int buildings) {
        long errors = problems.stream().filter(BuildingCatalogue.Problem::error).count();
        long warnings = problems.size() - errors;
        if (errors > 0) {
            source.sendFailure(Component.translatable(KEY + "validate.result", buildings, errors, warnings));
        } else {
            source.sendSuccess(() -> Component.translatable(KEY + "validate.result", buildings, errors, warnings),
                    false);
        }
        problems.stream().limit(MAX_LINES).forEach(problem -> source.sendSuccess(() -> Component.literal(
                problem.line()), false));
        more(source, problems.size());
        return errors == 0 ? 1 : 0;
    }

    private static void more(CommandSourceStack source, int count) {
        if (count > MAX_LINES) {
            source.sendSuccess(() -> Component.translatable(KEY + "more", count - MAX_LINES), false);
        }
    }
}
