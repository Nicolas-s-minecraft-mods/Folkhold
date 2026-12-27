package io.github.nicolasgoyon.folkhold.world.village;

import io.github.nicolasgoyon.folkhold.world.block.VillageHeartBlockEntity;
import io.github.nicolasgoyon.folkhold.world.config.WorldConfig;
import io.github.nicolasgoyon.folkhold.world.entity.ai.MarchOnVillageGoal;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import net.minecraft.core.BlockPos;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.raid.Raid;
import net.minecraft.world.entity.raid.Raider;
import net.minecraft.world.level.Level;
import net.neoforged.neoforge.event.entity.EntityJoinLevelEvent;
import net.neoforged.neoforge.event.server.ServerStoppedEvent;

/**
 * The vanilla raids against the faction villages. The vanilla raid stays: these rules change where its raiders spawn
 * and how they march on the village.
 *
 * <ul>
 *   <li>A raid is at a faction village when a loaded village heart is {@link WorldConfig#RAID_HEART_RADIUS} blocks
 *       or less from the center of the raid.</li>
 *   <li>Village of the raid: the village of the start position of the raid (see {@link #heartOf}). The start position
 *       is the position of the Raid Omen of the player. The vanilla center is the middle of the claimed points of
 *       interest near this position. With two villages near each other, this center can be nearer to the other
 *       village.</li>
 *   <li>Spawn: the raiders of a new wave of such a raid spawn at a position of {@link RaidSpawns}: on natural ground,
 *       out of the walls, on land, under the open sky, not in a hole or a ravine, with a path to the village. All the
 *       raiders of a wave spawn at the same position. When no position is good, the raiders keep the vanilla
 *       position.</li>
 *   <li>March: each raider gets a {@link MarchOnVillageGoal}. The goal works only in a raid at a faction village. The
 *       raider walks to the approach of the nearest gate, then through the gate to the heart. It crosses the
 *       rivers.</li>
 *   <li>Waves: a raid of level 4 or 5 at a faction village gets more raiders. Each wave of the raid gets
 *       {@link #extraRavagers} ravagers more than the vanilla wave (see {@link #reinforce}). The vanilla raids at the
 *       other villages do not change.</li>
 *   <li>Rewards: only the players who help the village get the effect Hero of the Village after a victory (see
 *       {@link RaidHelpers}).</li>
 * </ul>
 *
 * <p>The numbers of these rules are in the section {@code raid} of {@link WorldConfig}.
 */
public final class VillageRaids {
    /** The priority of the march: before the vanilla march of the raid (3). */
    private static final int MARCH_PRIORITY = 2;
    /** The walls of a village stay in the cache for this time, in ticks. */
    private static final long WALLS_CACHE_TICKS = 100;
    /**
     * A raid covers this number of blocks around the structure area of its village. Its raiders can go this number of
     * blocks farther than the spawn position of a wave.
     */
    private static final int RAID_MARGIN = 32;
    /** The cache of the spawn positions keeps the raids of this count, at most. */
    private static final int MAX_RAIDS = 64;

    /** The spawn position of the current wave of each raid. */
    private static final Map<RaidKey, WaveSpawn> WAVE_SPAWNS = new HashMap<>();
    /** The walls of the villages, with the game time of their calculation. */
    private static final Map<HeartKey, CachedWalls> WALLS = new HashMap<>();

    /** A raid of a level. A raid has no equals method: the key compares the raid instances. */
    private record RaidKey(ResourceKey<Level> dimension, Raid raid) {
    }

    private record WaveSpawn(int wave, Optional<BlockPos> pos) {
    }

    /** The start position of each raid, for the {@value #MAX_RAIDS} last raids. */
    private static final Map<RaidKey, BlockPos> STARTS = new LinkedHashMap<>() {
        @Override
        protected boolean removeEldestEntry(Map.Entry<RaidKey, BlockPos> eldest) {
            return size() > MAX_RAIDS;
        }
    };

    /** The waves that have their extra raiders, by raid. */
    private static final Map<RaidKey, Integer> REINFORCED_WAVES = new HashMap<>();

    private record HeartKey(ResourceKey<Level> dimension, BlockPos heart) {
    }

    private record CachedWalls(long time, VillageWalls walls) {
    }

    private VillageRaids() {
    }

    /**
     * The heart of the village of a raid. A raid is at a faction village when a loaded heart has the center of the raid
     * in its raid radius or in its structure area (see {@link VillageHearts#findNear}). The village of such a raid is
     * the village of its start position (see {@link VillageHearts#findAt}). With no known start position, or with a
     * start position in no village, it is the nearest heart to the center. The start positions stay in memory only:
     * after a restart of the server, a raid gets the nearest heart to its center.
     *
     * @param raid  the raid
     * @param level the level of the raid
     * @return the position of the heart, or empty if the raid is not at a faction village
     */
    public static Optional<BlockPos> heartOf(Raid raid, ServerLevel level) {
        Optional<BlockPos> nearest = VillageHearts.findNear(level, raid.getCenter(),
                WorldConfig.RAID_HEART_RADIUS.get(), 0);
        BlockPos start = STARTS.get(new RaidKey(level.dimension(), raid));
        if (nearest.isEmpty() || start == null) {
            return nearest;
        }
        return VillageHearts.findAt(level, start).or(() -> nearest);
    }

    /**
     * Records the start position of a raid: the position of the Raid Omen of the player (see {@link #heartOf}). An
     * extension of the raid keeps the first position.
     *
     * @param level the level of the raid
     * @param raid  the new or extended raid
     * @param pos   the position of the start
     */
    public static void recordStart(ServerLevel level, Raid raid, BlockPos pos) {
        STARTS.putIfAbsent(new RaidKey(level.dimension(), raid), pos.immutable());
    }

    /**
     * The id of a raid in the raids of its level.
     *
     * @param level the level of the raid
     * @param raid  the raid
     * @return the id, or -1 when the level does not keep the raid
     */
    public static int raidId(ServerLevel level, Raid raid) {
        return level.getRaids().getId(raid).orElse(-1);
    }

    /**
     * True when the village of a raid holds: the raid ends in a victory, and the village did not fall during the raid
     * ({@link RaidHelpers#isFallen}). The village of a raid at a vanilla village holds after a victory. Read the
     * result when the raid ends (victory or loss), not when it stops: the record of a raid stops with the raid, and
     * after that, this method gives the vanilla result.
     *
     * @param level the level of the raid
     * @param raid  the raid
     * @return true when the village holds
     */
    public static boolean holds(ServerLevel level, Raid raid) {
        return raid.isVictory() && !RaidHelpers.isFallen(level, raid);
    }

    /**
     * The walls of a village and their gates (see {@link VillageExits#approaches}). The method keeps them in a cache
     * for {@link #WALLS_CACHE_TICKS} ticks.
     *
     * @param level the level
     * @param heart the position of the heart
     * @return the walls, with no gate if the heart is not loaded or has no gates
     */
    public static VillageWalls walls(ServerLevel level, BlockPos heart) {
        HeartKey key = new HeartKey(level.dimension(), heart.immutable());
        CachedWalls cached = WALLS.get(key);
        long now = level.getGameTime();
        if (cached != null && now - cached.time() < WALLS_CACHE_TICKS) {
            return cached.walls();
        }
        VillageWalls walls = level.getBlockEntity(heart) instanceof VillageHeartBlockEntity entity
                ? new VillageWalls(key.heart(), VillageExits.approaches(level, heart, entity.getLayout().gates()),
                        entity.wallZones(level).grounds())
                : new VillageWalls(key.heart(), List.of());
        WALLS.put(key, new CachedWalls(now, walls));
        return walls;
    }

    /**
     * The distance from the center of a raid where the raid loses a raider. The outer wall of a large village can be
     * near the vanilla distance or farther. At a faction village, a wave spawns in this distance on each side of the
     * village, with {@link #RAID_MARGIN} blocks more.
     *
     * @param raid    the raid
     * @param level   the level of the raid
     * @param vanilla the square of the vanilla distance
     * @return the square of the distance, the vanilla square or more
     */
    public static double removalDistanceSqr(Raid raid, ServerLevel level, double vanilla) {
        return heartOf(raid, level).map(heart -> {
            double distance = Math.sqrt(heart.distSqr(raid.getCenter()))
                    + RaidSpawns.farthest(walls(level, heart)) + RAID_MARGIN;
            return Math.max(vanilla, distance * distance);
        }).orElse(vanilla);
    }

    /**
     * The raid of a village that a position is near: in the structure area of the village, or {@link #RAID_MARGIN}
     * blocks or less from it. The vanilla raid covers the positions at 96 blocks or less from its center only. The
     * outer wall of a large village can be farther.
     *
     * @param level the level
     * @param pos   the position
     * @return the active raid, or empty when the position is not near a village with a raid
     */
    public static Optional<Raid> raidOfVillage(ServerLevel level, BlockPos pos) {
        return VillageHearts.findNear(level, pos, 0, RAID_MARGIN)
                .map(heart -> level.getRaids().getNearbyRaid(heart, Raid.VALID_RAID_RADIUS_SQR))
                .filter(raid -> coversVillage(level, raid, pos));
    }

    /**
     * True if a position is near the village of a raid (see {@link #raidOfVillage}).
     *
     * @param level the level of the raid
     * @param raid  the raid
     * @param pos   the position
     * @return true near the village, false for a raid at no faction village
     */
    public static boolean coversVillage(ServerLevel level, Raid raid, BlockPos pos) {
        return heartOf(raid, level).filter(heart -> VillageHearts.isNearStructure(level, heart, pos, RAID_MARGIN))
                .isPresent();
    }

    /**
     * Gives each raider its march, and moves the raiders of a new wave of a raid at a faction village to the spawn
     * position of the wave. A raid at a faction village records its helpers ({@link RaidHelpers}).
     */
    public static void onEntityJoin(EntityJoinLevelEvent event) {
        if (!(event.getLevel() instanceof ServerLevel level) || !(event.getEntity() instanceof Raider raider)) {
            return;
        }
        boolean marches = raider.goalSelector.getAvailableGoals().stream()
                .anyMatch(goal -> goal.getGoal() instanceof MarchOnVillageGoal);
        if (!marches) {
            raider.goalSelector.addGoal(MARCH_PRIORITY, new MarchOnVillageGoal(raider));
        }
        Raid raid = raider.getCurrentRaid();
        if (raid == null) {
            return;
        }
        Optional<BlockPos> heart = heartOf(raid, level);
        if (heart.isEmpty()) {
            return;
        }
        RaidHelpers.track(level, raid);
        if (event.loadedFromDisk()) {
            return;
        }
        BlockPos vanillaPos = raider.blockPosition().below();
        waveSpawn(level, raid, raider.getWave(), heart.get()).ifPresent(pos ->
                raider.snapTo(pos.getX() + 0.5, pos.getY(), pos.getZ() + 0.5, raider.getYRot(), raider.getXRot()));
        reinforce(level, raid, raider.getWave(), vanillaPos);
    }

    /**
     * The ravagers that each wave of a raid at a faction village gets more than the vanilla wave. At the difficulty
     * Normal, a raid of level 2 to 5 has the same 6 vanilla waves: only the chance of enchanted weapons changes. These
     * ravagers make the raids of levels 4 and 5 stronger than the raids of levels 2 and 3 (balance targets in
     * {@code docs/design.md}).
     *
     * @param raidLevel the level of the raid (the Raid Omen level, 0 to 5)
     * @return the number of extra ravagers: {@link WorldConfig#RAID_EXTRA_RAVAGERS_LEVEL_4} at level 4,
     *         {@link WorldConfig#RAID_EXTRA_RAVAGERS_LEVEL_5} at level 5, else 0
     */
    public static int extraRavagers(int raidLevel) {
        return switch (raidLevel) {
            case 4 -> WorldConfig.RAID_EXTRA_RAVAGERS_LEVEL_4.get();
            case 5 -> WorldConfig.RAID_EXTRA_RAVAGERS_LEVEL_5.get();
            default -> 0;
        };
    }

    /**
     * Adds the extra ravagers of {@link #extraRavagers} to a new wave of a raid at a faction village. The first raider
     * of the wave adds them. The extra ravagers join the wave as the vanilla raiders: the wave ends when they are dead.
     * They spawn at the spawn position of the wave.
     */
    private static void reinforce(ServerLevel level, Raid raid, int wave, BlockPos vanillaPos) {
        RaidKey key = new RaidKey(level.dimension(), raid);
        Integer done = REINFORCED_WAVES.get(key);
        if (done != null && done >= wave) {
            return;
        }
        if (REINFORCED_WAVES.size() >= MAX_RAIDS) {
            REINFORCED_WAVES.clear();
        }
        REINFORCED_WAVES.put(key, wave);
        for (int i = 0; i < extraRavagers(raid.getRaidOmenLevel()); i++) {
            Raider ravager = EntityType.RAVAGER.create(level, EntitySpawnReason.EVENT);
            if (ravager == null) {
                return;
            }
            raid.joinRaid(level, wave, ravager, vanillaPos, false);
        }
    }

    /** The spawn position of a wave of a raid. The first raider of the wave calculates it. */
    private static Optional<BlockPos> waveSpawn(ServerLevel level, Raid raid, int wave, BlockPos heart) {
        RaidKey key = new RaidKey(level.dimension(), raid);
        WaveSpawn spawn = WAVE_SPAWNS.get(key);
        if (spawn == null || spawn.wave() != wave) {
            if (WAVE_SPAWNS.size() >= MAX_RAIDS) {
                WAVE_SPAWNS.clear();
            }
            spawn = new WaveSpawn(wave, RaidSpawns.find(level, walls(level, heart), level.getRandom()));
            WAVE_SPAWNS.put(key, spawn);
        }
        return spawn.pos();
    }

    public static void onServerStopped(ServerStoppedEvent event) {
        WAVE_SPAWNS.clear();
        WALLS.clear();
        REINFORCED_WAVES.clear();
        STARTS.clear();
    }
}
