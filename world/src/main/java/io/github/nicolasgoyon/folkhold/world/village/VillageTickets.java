package io.github.nicolasgoyon.folkhold.world.village;

import net.minecraft.core.BlockPos;
import net.minecraft.core.SectionPos;
import net.minecraft.core.Vec3i;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.TicketType;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.levelgen.structure.BoundingBox;

/**
 * The chunk tickets of a village: while a player is near the heart, the heart keeps all the chunks of its village
 * loaded (see {@code VillageHeartBlockEntity#holdArea}).
 *
 * <p>The work of a heart (the clearing, the scan, the garrison, the villagers) starts only when all the chunks of its
 * box are ready. The game loads the chunks around a player to the view distance and 2 chunks more. The box of a city
 * or a capital goes farther than this from the heart with a view distance of 8 or less. The tickets of the heart load
 * the chunks of its box, so the heart works at all the view distances.
 *
 * <p>Each ticket keeps one chunk at the full status: the level has the complete chunk, its block entities and its
 * entities, but its blocks, its block entities and its entities do not tick. The worker threads of the world
 * generation generate a chunk that is not complete. The game does not send these chunks to the
 * players. A ticket expires {@link #LIFESPAN} ticks after its last refresh: when no player is near the heart, the
 * heart does not refresh its tickets, and the chunks unload. The game does not save the tickets: after a restart, the
 * heart adds them again when a player comes near.
 */
public final class VillageTickets {
    /** A ticket expires after this number of ticks with no refresh. */
    public static final int LIFESPAN = 600;
    /** The type of the tickets. The value is the position of the heart: the tickets of two hearts are different. */
    public static final TicketType<BlockPos> TYPE = TicketType.create("folkhold_world_village", Vec3i::compareTo,
            LIFESPAN);

    private VillageTickets() {
    }

    /**
     * Adds a ticket to each chunk with a part of the box, or refreshes it.
     *
     * @param level the level
     * @param heart the position of the heart
     * @param box   the box of the village
     * @return the number of chunks with a ticket
     */
    public static int hold(ServerLevel level, BlockPos heart, BoundingBox box) {
        int count = 0;
        for (int chunkX = SectionPos.blockToSectionCoord(box.minX());
                chunkX <= SectionPos.blockToSectionCoord(box.maxX()); chunkX++) {
            for (int chunkZ = SectionPos.blockToSectionCoord(box.minZ());
                    chunkZ <= SectionPos.blockToSectionCoord(box.maxZ()); chunkZ++) {
                // Distance 0: the level of the ticket is the full status, with no ticking.
                level.getChunkSource().addRegionTicket(TYPE, new ChunkPos(chunkX, chunkZ), 0, heart.immutable());
                count++;
            }
        }
        return count;
    }
}
