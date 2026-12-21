package io.github.nicolasgoyon.folkhold.world.village;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.core.SectionPos;
import net.minecraft.core.Vec3i;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.TicketType;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.levelgen.structure.BoundingBox;

/**
 * The chunk tickets of a village: while a player is near the heart, the heart keeps all the chunks of its village
 * loaded and alive (see {@code VillageHeartBlockEntity#holdArea}).
 *
 * <p>The work of a heart (the clearing, the scan, the garrison, the villagers) starts only when all the chunks of its
 * box are ready. The game loads the chunks around a player to the view distance and 2 chunks more. The box of a city
 * or a capital goes farther than this from the heart with a view distance of 8 or less. The tickets of the heart load
 * the chunks of its box, so the heart works at all the view distances.
 *
 * <p>An entity ticks only in a chunk in the simulation distance of a player, or in a chunk with a ticket at the
 * entity-ticking level. The box of a capital goes 11 chunks from the chunk of the heart. Thus with a small simulation
 * distance, a villager in the outer band of a capital stops, also with a player at the heart. The tickets of the heart
 * are at the entity-ticking level, up to a limit of chunks (the server option {@code villageTickingChunks}): the
 * entities, the block entities and the scheduled ticks of these chunks tick, as in the simulation distance of a
 * player. The other chunks of the box get a ticket at the full status: they stay loaded, but they do not tick. The random ticks and the natural spawns stay in 128 blocks around
 * a player (vanilla rule). A ticket at this level also loads the 2 rings of chunks around the box, at lower levels with
 * no ticking of the entities.
 *
 * <p>The worker threads of the world generation generate a chunk that is not complete. The game does not send the
 * chunks of the tickets to the players. A ticket expires {@link #LIFESPAN} ticks after its last refresh: when no player
 * is near the heart, the heart does not refresh its tickets, and the chunks unload. The game does not save the
 * tickets: after a restart, the heart adds them again when a player comes near.
 */
public final class VillageTickets {
    /** A ticket expires after this number of ticks with no refresh. */
    public static final int LIFESPAN = 600;
    /** The type of the tickets. The value is the position of the heart: the tickets of two hearts are different. */
    public static final TicketType<BlockPos> TYPE = TicketType.create("folkhold_world_village", Vec3i::compareTo,
            LIFESPAN);

    /** The distance of a ticket at the full status: the chunk does not tick. */
    private static final int FULL_DISTANCE = 0;
    /** The distance of a ticket at the entity-ticking level: 2 levels under the full status. */
    private static final int ENTITY_TICKING_DISTANCE = 2;

    private VillageTickets() {
    }

    /**
     * Adds a ticket to each chunk with a part of the box, or refreshes it. The chunks nearest to the chunk of the heart
     * get a ticket at the entity-ticking level, up to a limit. The other chunks get a ticket at the full status: they
     * stay loaded, but they do not tick.
     *
     * @param level   the level
     * @param heart   the position of the heart
     * @param box     the box of the village
     * @param ticking the largest number of chunks with a ticket at the entity-ticking level, 0 for none
     * @return the number of chunks with a ticket
     */
    public static int hold(ServerLevel level, BlockPos heart, BoundingBox box, int ticking) {
        List<ChunkPos> chunks = chunks(heart, box);
        for (int i = 0; i < chunks.size(); i++) {
            int distance = i < ticking ? ENTITY_TICKING_DISTANCE : FULL_DISTANCE;
            level.getChunkSource().addRegionTicket(TYPE, chunks.get(i), distance, heart.immutable());
        }
        return chunks.size();
    }

    /**
     * The chunks with a part of the box, the nearest to the chunk of the heart first. The distance is the largest
     * distance on one axis (the shape of the simulation distance), then the distance on the plane.
     *
     * @param heart the position of the heart
     * @param box   the box of the village
     * @return the chunks
     */
    public static List<ChunkPos> chunks(BlockPos heart, BoundingBox box) {
        ChunkPos center = ChunkPos.containing(heart);
        List<ChunkPos> chunks = new ArrayList<>();
        for (int chunkX = SectionPos.blockToSectionCoord(box.minX());
                chunkX <= SectionPos.blockToSectionCoord(box.maxX()); chunkX++) {
            for (int chunkZ = SectionPos.blockToSectionCoord(box.minZ());
                    chunkZ <= SectionPos.blockToSectionCoord(box.maxZ()); chunkZ++) {
                chunks.add(new ChunkPos(chunkX, chunkZ));
            }
        }
        chunks.sort(Comparator.<ChunkPos>comparingInt(chunk -> chunk.getChessboardDistance(center))
                .thenComparingInt(chunk -> (chunk.x() - center.x()) * (chunk.x - center.x)
                        + (chunk.z() - center.z()) * (chunk.z - center.z)));
        return chunks;
    }
}
