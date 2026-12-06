package io.github.nicolasgoyon.folkhold.world.command;

import com.mojang.brigadier.CommandDispatcher;
import com.mojang.brigadier.arguments.StringArgumentType;
import com.mojang.brigadier.context.CommandContext;
import io.github.nicolasgoyon.folkhold.world.admin.AdminActions;
import io.github.nicolasgoyon.folkhold.world.village.building.BuildingCatalogue;
import io.github.nicolasgoyon.folkhold.world.village.building.BuildingFiles;
import io.github.nicolasgoyon.folkhold.world.village.building.BuildingMeta;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;
import java.util.stream.Collectors;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.commands.SharedSuggestionProvider;
import net.minecraft.commands.arguments.ResourceLocationArgument;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;

/**
 * The commands of the building files (permission level 2):
 *
 * <ul>
 *   <li>{@code /folkhold buildings list}: the number of buildings of each type.</li>
 *   <li>{@code /folkhold buildings list <type>}: the buildings of a type, with their size and their styles.</li>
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
                        .requires(source -> source.hasPermission(AdminActions.PERMISSION_LEVEL))
                        .then(Commands.literal("list")
                                .executes(BuildingCommands::listTypes)
                                .then(Commands.argument("type", StringArgumentType.word())
                                        .suggests((context, builder) -> SharedSuggestionProvider.suggest(
                                                BuildingFiles.TYPES, builder))
                                        .executes(BuildingCommands::listType)))
                        .then(Commands.literal("validate")
                                .executes(BuildingCommands::validateAll)
                                .then(Commands.argument("id", ResourceLocationArgument.id())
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

    private static int validateAll(CommandContext<CommandSourceStack> context) {
        CommandSourceStack source = context.getSource();
        List<BuildingCatalogue.Problem> problems = BuildingCatalogue.validate(source.getServer()
                .getStructureManager());
        return report(source, problems, BuildingCatalogue.all().size());
    }

    private static int validateOne(CommandContext<CommandSourceStack> context) {
        CommandSourceStack source = context.getSource();
        ResourceLocation id = ResourceLocationArgument.getId(context, "id");
        if (!BuildingCatalogue.known(id)) {
            source.sendFailure(Component.translatable(KEY + "unknown", id.toString()));
            return 0;
        }
        return report(source, BuildingCatalogue.validate(id, source.getServer().getStructureManager()), 1);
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
