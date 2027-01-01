package io.github.nicolasgoyon.folkhold.world.command;

import com.mojang.brigadier.CommandDispatcher;
import com.mojang.brigadier.arguments.StringArgumentType;
import com.mojang.brigadier.context.CommandContext;
import io.github.nicolasgoyon.folkhold.core.sim.level.Tier;
import io.github.nicolasgoyon.folkhold.core.sim.village.StreetStyle;
import io.github.nicolasgoyon.folkhold.world.FolkholdWorld;
import io.github.nicolasgoyon.folkhold.world.settlement.LevelTables;
import io.github.nicolasgoyon.folkhold.world.settlement.Settlements;
import io.github.nicolasgoyon.folkhold.world.village.structure.FortifiedVillageStructure;
import io.github.nicolasgoyon.folkhold.world.village.structure.VillageRings;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Optional;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.commands.SharedSuggestionProvider;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.levelgen.structure.Structure;

/**
 * The command {@code /folkhold village generate <tier> [style]} (permission level 2): places a faction village of a
 * tier near the source, in the Overworld, for the playtests.
 *
 * <ul>
 *   <li>The start level of the village is the top level of the tier: the village has the buildings and the job posts
 *       of this level.</li>
 *   <li>The command looks for a start chunk at {@link #MIN_DISTANCE} to {@link #MAX_DISTANCE} chunks from the source,
 *       the nearest first (see {@link VillageSpace}). The chunk is far from the settlements, from the vanilla
 *       villages and from the natural faction villages. The check of the site accepts a village there, the biome at
 *       the middle of the plaza is a biome of the structure, and the variant of the site has the given style. The box
 *       of the village does not contain the source. The check of the site has the water rule of the heart of the world
 *       (see {@link io.github.nicolasgoyon.folkhold.world.village.structure.SiteWater}): the command tries the next
 *       chunk after a site with too much water. With no site, the message gives the number of these wet sites.</li>
 *   <li>The layout is the layout of the generation (see {@link FortifiedVillageStructure#layout(
 *       Structure.GenerationContext, int, java.util.function.Predicate)}). The world generation of the chunks of the
 *       box adds the references, the terrain adaptation and the pieces, as for a natural village.</li>
 *   <li>A town, a city or a capital gets all the rings of its tier (see {@link VillageRings#planOfLevel}).</li>
 *   <li>The settlement of the start chunk gets the start level before the chunks of the box load. The heart of the
 *       plaza binds to it.</li>
 * </ul>
 *
 * <p>The work goes over many server ticks (see {@link VillageGeneration}): the server keeps its tick rate. The source
 * gets a message at the start, the progress of the chunks, then the result. One generation runs at a time.
 */
public final class VillageCommands {
    private static final String KEY = "commands.folkhold_world.village.generate.";
    /** The nearest start chunk of the village, in chunks from the chunk of the source. */
    static final int MIN_DISTANCE = 16;
    /** The farthest start chunk of the village, in chunks from the chunk of the source. */
    static final int MAX_DISTANCE = 48;
    /** The distance between 2 tried start chunks, in chunks. */
    private static final int STEP = 2;

    private VillageCommands() {
    }

    static void register(CommandDispatcher<CommandSourceStack> dispatcher) {
        dispatcher.register(Commands.literal("folkhold")
                .then(Commands.literal("village")
                        .requires(Commands.hasPermission(Commands.LEVEL_GAMEMASTERS))
                        .then(Commands.literal("generate")
                                .then(Commands.argument("tier", StringArgumentType.word())
                                        .suggests((context, builder) -> SharedSuggestionProvider.suggest(
                                                LevelTables.get().tiers().stream().map(Tier::id), builder))
                                        .executes(context -> generate(context, Optional.empty()))
                                        .then(Commands.argument("style", StringArgumentType.word())
                                                .suggests((context, builder) -> SharedSuggestionProvider.suggest(
                                                        StreetStyle.ALL.stream().map(StreetStyle::name), builder))
                                                .executes(context -> generate(context, Optional.of(
                                                        StringArgumentType.getString(context, "style")))))))));
    }

    private static int generate(CommandContext<CommandSourceStack> context, Optional<String> style) {
        CommandSourceStack source = context.getSource();
        String tierId = StringArgumentType.getString(context, "tier");
        Optional<Tier> tier = LevelTables.get().tiers().stream().filter(t -> t.id().equals(tierId)).findFirst();
        if (tier.isEmpty()) {
            source.sendFailure(Component.translatable(KEY + "unknown_tier", tierId));
            return 0;
        }
        if (style.isPresent() && StreetStyle.ALL.stream().noneMatch(s -> s.name().equals(style.get()))) {
            source.sendFailure(Component.translatable(KEY + "unknown_style", style.get()));
            return 0;
        }
        ServerLevel level = source.getLevel();
        if (level.dimension() != Level.OVERWORLD) {
            source.sendFailure(Component.translatable(KEY + "wrong_dimension"));
            return 0;
        }
        if (!(level.registryAccess().lookupOrThrow(Registries.STRUCTURE).getValue(Settlements.VILLAGE_STRUCTURE)
                instanceof FortifiedVillageStructure structure)) {
            FolkholdWorld.LOGGER.warn("The structure {} is not a faction village: no village to generate",
                    Settlements.VILLAGE_STRUCTURE.identifier());
            source.sendFailure(Component.translatable(KEY + "no_structure"));
            return 0;
        }
        BlockPos origin = BlockPos.containing(source.getPosition());
        boolean started = VillageGeneration.start(level, structure, origin, tier.get().maxLevel(), style,
                new VillageGeneration.Progress() {
                    @Override
                    public void search(int percent) {
                        source.sendSuccess(() -> Component.translatable(KEY + "search", percent), false);
                    }

                    @Override
                    public void chunks(int percent) {
                        source.sendSuccess(() -> Component.translatable(KEY + "progress", percent), false);
                    }
                },
                (end, village, wetSites) -> sendEnd(source, tierId, origin, end, village, wetSites));
        if (!started) {
            source.sendFailure(Component.translatable(KEY + "busy"));
            return 0;
        }
        source.sendSuccess(() -> Component.translatable(KEY + "started", tierName(tierId)), false);
        return 1;
    }

    /** Sends the result of a generation to the source of its command. */
    private static void sendEnd(CommandSourceStack source, String tierId, BlockPos origin, VillageGeneration.End end,
            Optional<VillageGeneration.Generated> village, int wetSites) {
        switch (end) {
            case PLACED -> {
                BlockPos center = village.orElseThrow().center();
                int distance = (int) Math.round(Math.sqrt(center.distSqr(origin.atY(center.getY()))));
                source.sendSuccess(() -> Component.translatable(KEY + "success", tierName(tierId),
                        village.get().style(), village.get().level(), center.getX(), center.getY(), center.getZ(),
                        distance), true);
            }
            case NO_SITE -> source.sendFailure(wetSites > 0
                    ? Component.translatable(KEY + "no_site_water", tierName(tierId), MAX_DISTANCE * 16, wetSites)
                    : Component.translatable(KEY + "no_site", tierName(tierId), MAX_DISTANCE * 16));
            case TIMEOUT -> source.sendFailure(Component.translatable(KEY + "timeout",
                    VillageGeneration.TIMEOUT_SECONDS));
            case FAILED -> source.sendFailure(Component.translatable(KEY + "failed"));
            default -> throw new IllegalStateException("Unknown end " + end);
        }
    }

    private static Component tierName(String tier) {
        return Component.translatable("folkhold_world.settlement_tier." + tier);
    }

    /** The start chunks in the distance, every {@link #STEP} chunks, the nearest first. */
    static List<ChunkPos> candidates(ChunkPos origin) {
        List<ChunkPos> chunks = new ArrayList<>();
        for (int dx = -MAX_DISTANCE; dx <= MAX_DISTANCE; dx += STEP) {
            for (int dz = -MAX_DISTANCE; dz <= MAX_DISTANCE; dz += STEP) {
                if (Math.max(Math.abs(dx), Math.abs(dz)) >= MIN_DISTANCE) {
                    chunks.add(new ChunkPos(origin.x() + dx, origin.z() + dz));
                }
            }
        }
        chunks.sort(Comparator.comparingLong(chunk -> (long) (chunk.x() - origin.x()) * (chunk.x() - origin.x())
                + (long) (chunk.z() - origin.z()) * (chunk.z() - origin.z())));
        return chunks;
    }
}
