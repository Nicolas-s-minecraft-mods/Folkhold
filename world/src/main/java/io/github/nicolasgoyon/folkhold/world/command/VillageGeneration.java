package io.github.nicolasgoyon.folkhold.world.command;

import io.github.nicolasgoyon.folkhold.core.sim.village.StreetStyle;
import io.github.nicolasgoyon.folkhold.core.sim.village.VillageSite;
import io.github.nicolasgoyon.folkhold.world.FolkholdWorld;
import io.github.nicolasgoyon.folkhold.world.registry.ModTickets;
import io.github.nicolasgoyon.folkhold.world.settlement.SettlementData;
import io.github.nicolasgoyon.folkhold.world.settlement.Settlements;
import io.github.nicolasgoyon.folkhold.world.village.structure.FortifiedVillageStructure;
import io.github.nicolasgoyon.folkhold.world.village.structure.RingDistrictHolds;
import io.github.nicolasgoyon.folkhold.world.village.structure.VillageReach;
import io.github.nicolasgoyon.folkhold.world.village.structure.VillageRings;
import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;
import java.util.function.Predicate;
import javax.annotation.Nullable;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.Registries;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.Util;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.chunk.ChunkAccess;
import net.minecraft.world.level.chunk.ImposterProtoChunk;
import net.minecraft.world.level.chunk.status.ChunkStatus;
import net.minecraft.world.level.levelgen.structure.BoundingBox;
import net.minecraft.world.level.levelgen.structure.Structure;
import net.minecraft.world.level.levelgen.structure.StructureStart;
import net.minecraft.world.level.levelgen.structure.pieces.PiecesContainer;
import net.neoforged.neoforge.event.server.ServerStoppingEvent;
import net.neoforged.neoforge.event.tick.ServerTickEvent;

/**
 * The work of the command {@code /folkhold village generate} (see {@link VillageCommands}), spread over the server
 * ticks. The server thread does not wait for the layout or for the chunks. One generation runs at a time.
 *
 * <p>At the end of each server tick, the generation does one part of its work, in this order:
 *
 * <ol>
 *   <li>{@link Phase#SEARCH}: it looks for the next {@link #BATCH} start chunks that are far from the other
 *       villages (see {@link VillageSpace}), the nearest first, for {@link #TICK_BUDGET_NANOS} at most in a tick.
 *       The source gets the progress of the search each {@link #SEARCH_TICKS} ticks.</li>
 *   <li>{@link Phase#LAYOUT}: a background thread calculates the layout of the village at the first of these start
 *       chunks that accepts one, and the rings of its tier (see {@link VillageRings#planOfLevel}), as a worker thread
 *       of the world generation does.
 *       The layout reads the noise of the terrain and no chunk. With no layout, or with a box that contains the
 *       source, the search continues. The generation counts the sites that the water rule of the heart refuses (see
 *       {@link io.github.nicolasgoyon.folkhold.world.village.structure.SiteWater}).</li>
 *   <li>{@link Phase#STARTS}: the structure start of the village goes into the start chunk at the status
 *       {@code STRUCTURE_STARTS}, before the references of the other chunks. Each ring district with pieces is a
 *       structure start of the ring structure in its anchor chunk, as at the generation. The settlement of the start
 *       chunk gets the start level at this time, before a chunk of the boxes loads. Thus a heart that searches its
 *       village during the generation finds the settlement, and its reference has the pieces of the ring districts
 *       (see {@link io.github.nicolasgoyon.folkhold.world.village.VillageReference#find}). Then each chunk of the
 *       boxes goes to this status at least, some chunks in each tick. A chunk that is already past
 *       {@code STRUCTURE_REFERENCES} gets its references from this class.</li>
 *   <li>{@link Phase#CHUNKS}: each chunk of the boxes gets a chunk ticket at the full status. The world generation
 *       then adds the references, the terrain adaptation and the pieces on its worker threads, as for a natural
 *       village. The source gets the progress each {@link #PROGRESS_TICKS} ticks. The wait stops after
 *       {@link #TIMEOUT_SECONDS} seconds of real time.</li>
 *   <li>{@link Phase#PIECES}: a chunk that was already past {@code FEATURES} gets its pieces from this class, with no
 *       terrain adaptation, some chunks in each tick. With no structures in the world settings, the world generation
 *       places no pieces, and all the chunks of the box get their pieces in this way.</li>
 *   <li>The tickets go away, and the source gets the result. A generation that stops after the phase
 *       {@link Phase#STARTS} keeps its settlement: its structure starts are in their chunks.</li>
 * </ol>
 *
 * <p>All the methods run on the server thread.
 */
public final class VillageGeneration {
    /** The work of the generation on the server thread stops for the tick after this time, in nanoseconds. */
    static final long TICK_BUDGET_NANOS = 10_000_000L;
    /** The maximum time of the wait for the chunks of the box, in seconds of real time. */
    static final int TIMEOUT_SECONDS = 300;
    /** The source gets the progress of the chunks each time this number of ticks passes. */
    static final int PROGRESS_TICKS = 100;
    /** The number of start chunks that one layout task tries. */
    private static final int BATCH = 16;
    /** The source gets the progress of the search each time this number of ticks passes. */
    static final int SEARCH_TICKS = 200;
    /** The distance of the ticket: 0 gives the full status to the chunk of the ticket only. */
    private static final int TICKET_DISTANCE = 0;

    /** The generation that runs, or null. */
    @Nullable
    private static VillageGeneration running;
    /** The longest work of the last generation on the server thread in one tick, in nanoseconds. */
    private static long lastLongestTickNanos;

    /** The parts of the work, in their order. */
    enum Phase { SEARCH, LAYOUT, STARTS, CHUNKS, PIECES }

    /**
     * A placed village.
     *
     * @param start  the start chunk
     * @param center the middle of the plaza
     * @param level  the start level
     * @param style  the name of the style
     * @param box    the box of the village structure, with no rings
     * @param districts the number of ring districts with pieces
     */
    record Generated(ChunkPos start, BlockPos center, int level, String style, BoundingBox box, int districts) {
    }

    /**
     * A structure start of the generation.
     *
     * @param structure the structure: the village or the ring structure
     * @param start     the structure start
     */
    private record Placed(Structure structure, StructureStart start) {
        /** True if the box of the start has blocks in a chunk. */
        boolean isIn(ChunkPos pos) {
            return start.getBoundingBox().intersects(pos.getMinBlockX(), pos.getMinBlockZ(), pos.getMaxBlockX(),
                    pos.getMaxBlockZ());
        }
    }

    /** The end of a generation: a village, no site, the time limit of the chunks, or an error. */
    enum End { PLACED, NO_SITE, TIMEOUT, FAILED }

    /** Gets the progress of a generation. */
    interface Progress {
        /**
         * Gets the progress of the search for a site.
         *
         * @param percent the share of the start chunks that the search used, in percent
         */
        void search(int percent);

        /**
         * Gets the progress of the wait for the chunks of the village.
         *
         * @param percent the share of the ready chunks of the box, in percent
         */
        void chunks(int percent);
    }

    /** Gets the end of a generation. */
    @FunctionalInterface
    interface Ended {
        /**
         * Gets the end of a generation.
         *
         * @param end      the end
         * @param village  the village, if the generation places one
         * @param wetSites the number of the tried start chunks that the water rule of the heart refuses (see
         *                 {@link io.github.nicolasgoyon.folkhold.world.village.structure.SiteWater})
         */
        void accept(End end, Optional<Generated> village, int wetSites);
    }

    /**
     * The result of the layout task at some start chunks.
     *
     * @param plan  the plan of the first village, or empty if no village starts there
     * @param index the index of the last tried start chunk: the chunk of the village, if there is one
     * @param wet   the number of the sites that the water rule of the heart refuses
     */
    private record Tried(Optional<VillageRings.Planned> plan, int index, int wet) {
    }

    private final ServerLevel level;
    private final FortifiedVillageStructure structure;
    /** The structure of the ring districts, or null if the data packs have no such structure. */
    @Nullable
    private final Structure ringStructure;
    private final BlockPos origin;
    private final int startLevel;
    private final Optional<String> style;
    private final Progress progress;
    private final Ended ended;
    private final List<ChunkPos> candidates;
    private final VillageSpace space;
    private final boolean structures;
    private Phase phase = Phase.SEARCH;
    /** The indexes of the start chunks with free space that the next layout task tries. */
    private final List<Integer> batch = new ArrayList<>();
    /** The index of the next start chunk of the search. */
    private int candidate;
    private int searchTicks;
    private ChunkPos startChunk;
    private CompletableFuture<Tried> layoutTask;
    /** The number of the tried start chunks that the water rule of the heart refuses. */
    private int wetSites;
    private FortifiedVillageStructure.Layout layout;
    /** The structure starts to place: the village first, then its ring districts. */
    private final List<Placed> starts = new ArrayList<>();
    /** The chunks of the boxes of the structure starts. */
    private final List<ChunkPos> chunks = new ArrayList<>();
    /** The chunks of the boxes that get their pieces from this class. */
    private final List<ChunkPos> manual = new ArrayList<>();
    /** The index of the next chunk of the current phase. */
    private int next;
    private boolean tickets;
    private long deadline;
    private int waitTicks;
    private long longestTickNanos;

    private VillageGeneration(ServerLevel level, FortifiedVillageStructure structure, BlockPos origin, int startLevel,
            Optional<String> style, Progress progress, Ended ended) {
        this.level = level;
        this.structure = structure;
        this.origin = origin;
        this.startLevel = startLevel;
        this.style = style;
        this.progress = progress;
        this.ended = ended;
        this.ringStructure = level.registryAccess().lookupOrThrow(Registries.STRUCTURE)
                .getValue(VillageRings.STRUCTURE);
        this.space = new VillageSpace(level, structure);
        this.candidates = VillageCommands.candidates(ChunkPos.containing(origin));
        // With no structures in the world settings, the world generation places no pieces: this class does it.
        this.structures = level.structureManager().shouldGenerateStructures();
    }

    /** True if a generation runs. */
    public static boolean isRunning() {
        return running != null;
    }

    /** The longest work of the last complete generation on the server thread in one tick, in nanoseconds. */
    public static long lastLongestTickNanos() {
        return lastLongestTickNanos;
    }

    /**
     * Starts the generation of a village of a start level near a position.
     *
     * @param level      the Overworld
     * @param structure  the village structure
     * @param origin     the position of the source: the box of the village does not contain it
     * @param startLevel the start level
     * @param style      the name of the style, or empty for the style of the site
     * @param progress   gets the progress of the search and of the wait for the chunks
     * @param ended      gets the end of the generation, the village if the generation places one, and the number of
     *                   the sites that the water rule of the heart refuses
     * @return false if a generation runs already: this generation does not start
     */
    static boolean start(ServerLevel level, FortifiedVillageStructure structure, BlockPos origin, int startLevel,
            Optional<String> style, Progress progress, Ended ended) {
        if (running != null) {
            return false;
        }
        running = new VillageGeneration(level, structure, origin, startLevel, style, progress, ended);
        return true;
    }

    /** Does one part of the work of the generation that runs. */
    public static void onServerTick(ServerTickEvent.Post event) {
        VillageGeneration generation = running;
        if (generation == null) {
            return;
        }
        long startNanos = Util.getNanos();
        try {
            generation.tick(startNanos);
        } catch (RuntimeException e) {
            FolkholdWorld.LOGGER.error("The command could not generate a village near {}", generation.origin, e);
            generation.end(End.FAILED, Optional.empty());
        }
        generation.longestTickNanos = Math.max(generation.longestTickNanos, Util.getNanos() - startNanos);
        if (running != generation) {
            lastLongestTickNanos = generation.longestTickNanos;
        }
    }

    /** Stops the generation that runs and releases its tickets. The source gets no result. */
    public static void onServerStopping(ServerStoppingEvent event) {
        if (running != null) {
            running.release();
            running = null;
        }
    }

    private void tick(long startNanos) {
        if ((phase == Phase.SEARCH || phase == Phase.LAYOUT) && ++searchTicks % SEARCH_TICKS == 0) {
            progress.search(candidate * 100 / candidates.size());
        }
        switch (phase) {
            case SEARCH -> search(startNanos);
            case LAYOUT -> readLayout();
            case STARTS -> prepareChunks(startNanos);
            case CHUNKS -> waitForChunks();
            case PIECES -> placePieces(startNanos);
            default -> throw new IllegalStateException("Unknown phase " + phase);
        }
    }

    private int reach(boolean maritime) {
        return VillageReach.of(structure, startLevel, maritime);
    }

    private static boolean hasTime(long startNanos) {
        return Util.getNanos() - startNanos < TICK_BUDGET_NANOS;
    }

    /** Looks for the next start chunks with free space, and starts the layout of the first village of them. */
    private void search(long startNanos) {
        while (candidate < candidates.size() && batch.size() < BATCH) {
            if (space.isFree(candidates.get(candidate), reach(isMaritime(style)))) {
                batch.add(candidate);
            }
            candidate++;
            if (!hasTime(startNanos)) {
                return;
            }
        }
        if (batch.isEmpty()) {
            end(End.NO_SITE, Optional.empty());
            return;
        }
        List<Integer> tries = List.copyOf(batch);
        batch.clear();
        layoutTask = CompletableFuture.supplyAsync(() -> firstVillage(tries), Util.backgroundExecutor());
        phase = Phase.LAYOUT;
    }

    /**
     * The plan of the village at the first start chunk that accepts one. A background thread runs the method. It checks
     * the sites at the same time on the other background threads: a layout comes only after the check of its site.
     */
    private Tried firstVillage(List<Integer> tries) {
        Predicate<FortifiedVillageStructure.Variant> variant = site -> !site.cave() && style.map(
                name -> FortifiedVillageStructure.styleOf(site).name().equals(name)).orElse(true);
        List<Site> sites = tries.parallelStream().map(index -> {
            Structure.GenerationContext context = space.context(candidates.get(index));
            boolean accepted = structure.canStart(context, startLevel, variant);
            return new Site(index, accepted, !accepted
                    && structure.site(context).equals(Optional.of(VillageSite.Result.WET_HEART)));
        }).toList();
        int wet = 0;
        for (Site site : sites) {
            wet += site.wet() ? 1 : 0;
            Optional<VillageRings.Planned> plan = site.accepted() ? VillageRings.planOfLevel(structure,
                    space.context(candidates.get(site.index())), startLevel, variant) : Optional.empty();
            if (plan.isPresent()) {
                return new Tried(plan, site.index(), wet);
            }
        }
        return new Tried(Optional.empty(), tries.getLast(), wet);
    }

    /** The check of the site of a start chunk: a village can start there, or the site has too much water. */
    private record Site(int index, boolean accepted, boolean wet) {
    }

    private static boolean isMaritime(Optional<String> style) {
        return style.filter(StreetStyle.MARITIME.name()::equals).isPresent();
    }

    /**
     * Reads the layout when the background thread has it. A site with no village sends the search to the next chunk.
     * Else the structure starts of the village and of its ring districts go into their chunks.
     */
    private void readLayout() {
        if (!layoutTask.isDone()) {
            return;
        }
        Tried tried = layoutTask.join();
        Optional<VillageRings.Planned> found = tried.plan();
        layoutTask = null;
        wetSites += tried.wet();
        if (found.isEmpty()) {
            phase = Phase.SEARCH;
            return;
        }
        candidate = tried.index() + 1;
        startChunk = candidates.get(tried.index());
        StructureStart village = new StructureStart(structure, startChunk, 0,
                new PiecesContainer(found.get().layout().pieces()));
        BoundingBox box = village.getBoundingBox();
        // The site gives the style of the village: a maritime village can have rings, and then it needs more space.
        boolean maritime = found.get().layout().style().equals(StreetStyle.MARITIME);
        if (box.isInside(origin.getX(), box.minY(), origin.getZ())
                || (style.isEmpty() && maritime && !space.isFree(startChunk, reach(true)))) {
            phase = Phase.SEARCH;
            return;
        }
        layout = found.get().layout();
        starts.add(new Placed(structure, village));
        if (ringStructure != null) {
            found.get().districts().forEach((district, pieces) -> {
                if (!pieces.isEmpty()) {
                    starts.add(new Placed(ringStructure, new StructureStart(ringStructure, new ChunkPos(
                            district.anchorX(startChunk.x()), district.anchorZ(startChunk.z())), 0,
                            new PiecesContainer(pieces))));
                }
            });
        }
        Set<ChunkPos> all = new LinkedHashSet<>();
        for (Placed placed : starts) {
            ChunkPos pos = placed.start().getChunkPos();
            ChunkAccess first = chunk(pos.x(), pos.z());
            first.setStartForStructure(placed.structure(), placed.start());
            first.markUnsaved();
            BoundingBox area = placed.start().getBoundingBox();
            for (int x = area.minX() >> 4; x <= area.maxX() >> 4; x++) {
                for (int z = area.minZ() >> 4; z <= area.maxZ() >> 4; z++) {
                    all.add(new ChunkPos(x, z));
                }
            }
        }
        chunks.addAll(all);
        // The village has all its ring districts. The layout of its start chunk can have another level or style.
        RingDistrictHolds.holdComplete(startChunk);
        // The settlement comes before the chunks: a heart that loads during the generation finds its level.
        SettlementData data = SettlementData.get(level.getServer());
        data.registry().add(Settlements.create(level.getServer(), UUID.randomUUID(), startChunk, layout.center(),
                startLevel));
        data.setDirty();
        next = 0;
        phase = Phase.STARTS;
    }

    /**
     * Sends each chunk of the boxes to the status {@code STRUCTURE_STARTS} at least. A chunk past
     * {@code STRUCTURE_REFERENCES} gets its references, and a chunk past {@code FEATURES} is a chunk that gets its
     * pieces from this class. Then each chunk gets its ticket.
     */
    private void prepareChunks(long startNanos) {
        while (next < chunks.size()) {
            ChunkPos pos = chunks.get(next++);
            ChunkAccess chunk = chunk(pos.x(), pos.z());
            if (chunk.getPersistedStatus().isOrAfter(ChunkStatus.STRUCTURE_REFERENCES)) {
                for (Placed placed : starts) {
                    if (placed.isIn(pos)) {
                        chunk.addReferenceForStructure(placed.structure(), placed.start().getChunkPos().pack());
                    }
                }
                chunk.markUnsaved();
            }
            if (chunk.getPersistedStatus().isOrAfter(ChunkStatus.FEATURES) || !structures) {
                manual.add(pos);
            }
            if (!hasTime(startNanos)) {
                return;
            }
        }
        for (ChunkPos pos : chunks) {
            level.getChunkSource().addTicketWithRadius(ModTickets.VILLAGE_GENERATE.get(), pos, TICKET_DISTANCE);
        }
        tickets = true;
        deadline = Util.getMillis() + TIMEOUT_SECONDS * 1000L;
        waitTicks = 0;
        phase = Phase.CHUNKS;
    }

    /** Waits for the full status of each chunk of the box, with no wait on the server thread. */
    private void waitForChunks() {
        int ready = 0;
        for (ChunkPos pos : chunks) {
            if (level.getChunkSource().getChunkNow(pos.x(), pos.z()) != null) {
                ready++;
            }
        }
        if (ready == chunks.size()) {
            next = 0;
            phase = Phase.PIECES;
        } else if (Util.getMillis() >= deadline) {
            FolkholdWorld.LOGGER.warn("The chunks of the village of the start chunk {} are not ready after {} seconds:"
                    + " {} of {}", startChunk, TIMEOUT_SECONDS, ready, chunks.size());
            end(End.TIMEOUT, Optional.empty());
        } else if (++waitTicks % PROGRESS_TICKS == 0) {
            progress.chunks(ready * 100 / chunks.size());
        }
    }

    /** Places the pieces in the chunks that the world generation does not fill, then ends the generation. */
    private void placePieces(long startNanos) {
        while (next < manual.size()) {
            ChunkPos pos = manual.get(next++);
            BoundingBox area = new BoundingBox(pos.getMinBlockX(), level.getMinY(), pos.getMinBlockZ(),
                    pos.getMaxBlockX(), (level.getMaxY() + 1), pos.getMaxBlockZ());
            for (Placed placed : starts) {
                if (placed.isIn(pos)) {
                    placed.start().placeInChunk(level, level.structureManager(),
                            level.getChunkSource().getGenerator(), level.getRandom(), area, pos);
                }
            }
            if (!hasTime(startNanos)) {
                return;
            }
        }
        BlockPos center = layout.center();
        BoundingBox box = starts.get(0).start().getBoundingBox();
        FolkholdWorld.LOGGER.info("Generated a village of the level {} at {} (start chunk {}), box {}, {} ring"
                + " districts", startLevel, center, startChunk, box, starts.size() - 1);
        end(End.PLACED, Optional.of(new Generated(startChunk, center, startLevel, layout.style().name(), box,
                starts.size() - 1)));
    }

    /** Ends the generation: the tickets go away, and the listener gets the result. */
    private void end(End end, Optional<Generated> village) {
        release();
        running = null;
        ended.accept(end, village, wetSites);
    }

    private void release() {
        if (tickets) {
            for (ChunkPos pos : chunks) {
                level.getChunkSource().removeTicketWithRadius(ModTickets.VILLAGE_GENERATE.get(), pos, TICKET_DISTANCE);
            }
            tickets = false;
        }
        if (layoutTask != null) {
            layoutTask.cancel(false);
        }
    }

    /** A chunk at the status {@code STRUCTURE_STARTS} at least: the full chunk if it is full. */
    private ChunkAccess chunk(int x, int z) {
        ChunkAccess chunk = level.getChunk(x, z, ChunkStatus.STRUCTURE_STARTS, true);
        return chunk instanceof ImposterProtoChunk imposter ? imposter.getWrapped() : chunk;
    }
}
