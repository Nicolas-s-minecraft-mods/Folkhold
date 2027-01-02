package io.github.nicolasgoyon.folkhold.world.level;

import it.unimi.dsi.fastutil.longs.Long2ObjectMap;
import it.unimi.dsi.fastutil.longs.Long2ObjectOpenHashMap;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Holder;
import net.minecraft.core.QuartPos;
import net.minecraft.core.RegistryAccess;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.LevelHeightAccessor;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.level.chunk.CarvingMask;
import net.minecraft.world.level.chunk.ChunkAccess;
import net.minecraft.world.level.chunk.PalettedContainerFactory;
import net.minecraft.world.level.chunk.ProtoChunk;
import net.minecraft.world.level.chunk.UpgradeData;
import net.minecraft.world.level.levelgen.Aquifer;
import net.minecraft.world.level.levelgen.LegacyRandomSource;
import net.minecraft.world.level.levelgen.NoiseBasedChunkGenerator;
import net.minecraft.world.level.levelgen.RandomState;
import net.minecraft.world.level.levelgen.WorldgenRandom;
import net.minecraft.world.level.levelgen.carver.CanyonCarverConfiguration;
import net.minecraft.world.level.levelgen.carver.CarvingContext;
import net.minecraft.world.level.levelgen.carver.ConfiguredWorldCarver;

/**
 * The ravines of the cave carvers before the generation of the chunks. The noise of the terrain does not show them.
 *
 * <p>The carvers of a chunk start in the chunks around it, with a random number of the seed of the world. This class
 * runs the canyon carvers with the same random numbers on an empty chunk: the carving mask then holds the shape of the
 * ravines. It does not run the cave carvers: they start in many more chunks, and few caves make a wide hole in the
 * ground. One object serves one task on one thread, as {@link TerrainCache}.
 */
public final class Ravines {
    /** The distance between a chunk and the start chunks of its carvers, in chunks ({@code applyCarvers}). */
    private static final int RANGE = 8;
    /** The smallest depth of an open ravine, in blocks. A villager does not go down such a step. */
    private static final int MIN_DEPTH = 3;

    private final NoiseBasedChunkGenerator generator;
    private final RandomState random;
    private final LevelHeightAccessor height;
    private final RegistryAccess registries;
    private final long seed;
    private final CarvingContext context;
    private final Long2ObjectMap<List<Start>> starts = new Long2ObjectOpenHashMap<>();
    private final Long2ObjectMap<Optional<CarvingMask>> masks = new Long2ObjectOpenHashMap<>();

    /**
     * Makes the ravines of a level.
     *
     * @param generator  the chunk generator
     * @param random     the random state of the generator
     * @param height     the heights of the level
     * @param registries the registries of the level
     * @param seed       the seed of the level
     */
    // The noise chunk of the context is only for the grass at the bottom of a carved block: an empty chunk has none.
    @SuppressWarnings("NullAway")
    public Ravines(NoiseBasedChunkGenerator generator, RandomState random, LevelHeightAccessor height,
            RegistryAccess registries, long seed) {
        this.generator = generator;
        this.random = random;
        this.height = height;
        this.registries = registries;
        this.seed = seed;
        this.context = new CarvingContext(generator, registries, height, null, random,
                generator.generatorSettings().value().surfaceRule());
    }

    /**
     * True if a ravine opens the ground at a position. The ground can have 1 block of error: a roof of 1 block is open
     * too.
     *
     * @param x       the X of the column
     * @param z       the Z of the column
     * @param surface the Y of the first free block above the ground
     * @return true for an open ravine of {@link #MIN_DEPTH} blocks or more
     */
    public boolean open(int x, int z, int surface) {
        Optional<CarvingMask> mask = masks.computeIfAbsent(ChunkPos.pack(x >> 4, z >> 4),
                key -> carve(new ChunkPos(x >> 4, z >> 4)));
        if (mask.isEmpty()) {
            return false;
        }
        int top = surface - 1;
        if (!carved(mask.get(), x, top, z)) {
            top--;
        }
        for (int y = top; y > top - MIN_DEPTH; y--) {
            if (!carved(mask.get(), x, y, z)) {
                return false;
            }
        }
        return true;
    }

    private boolean carved(CarvingMask mask, int x, int y, int z) {
        return !height.isOutsideBuildHeight(y) && mask.get(x, y, z);
    }

    /** The mask of the canyon carvers in a chunk, or empty with no carver near the chunk. */
    private Optional<CarvingMask> carve(ChunkPos pos) {
        CarvingMask mask = null;
        ChunkAccess chunk = null;
        for (int dx = -RANGE; dx <= RANGE; dx++) {
            for (int dz = -RANGE; dz <= RANGE; dz++) {
                ChunkPos source = new ChunkPos(pos.x() + dx, pos.z() + dz);
                for (Start start : starts.computeIfAbsent(source.pack(), key -> starts(source))) {
                    if (mask == null || chunk == null) {
                        mask = new CarvingMask(height.getHeight(), height.getMinY());
                        chunk = new ProtoChunk(pos, UpgradeData.EMPTY, height,
                                PalettedContainerFactory.create(registries), null);
                    }
                    WorldgenRandom carverRandom = random(start.index(), source);
                    if (start.carver().isStartChunk(carverRandom)) {
                        start.carver().carve(context, chunk, this::biome, carverRandom,
                                Aquifer.createDisabled(generator.globalFluidPicker.get()), source, mask);
                    }
                }
            }
        }
        return Optional.ofNullable(mask);
    }

    /** The canyon carvers that start in a chunk. */
    // The chunk generator reads the carvers of a biome with the same method.
    @SuppressWarnings("deprecation")
    private List<Start> starts(ChunkPos source) {
        List<Start> found = new ArrayList<>();
        int index = 0;
        Holder<Biome> biome = generator.getBiomeSource().getNoiseBiome(QuartPos.fromBlock(source.getMinBlockX()), 0,
                QuartPos.fromBlock(source.getMinBlockZ()), random.sampler());
        for (Holder<ConfiguredWorldCarver<?>> holder : generator.getBiomeGenerationSettings(biome).getCarvers()) {
            ConfiguredWorldCarver<?> carver = holder.value();
            if (carver.config() instanceof CanyonCarverConfiguration && carver.isStartChunk(random(index, source))) {
                found.add(new Start(index, carver));
            }
            index++;
        }
        return List.copyOf(found);
    }

    /** The random numbers of a carver in its start chunk, as {@code NoiseBasedChunkGenerator.applyCarvers}. */
    private WorldgenRandom random(int index, ChunkPos source) {
        WorldgenRandom carverRandom = new WorldgenRandom(new LegacyRandomSource(0L));
        carverRandom.setLargeFeatureSeed(seed + index, source.x(), source.z());
        return carverRandom;
    }

    private Holder<Biome> biome(BlockPos pos) {
        return generator.getBiomeSource().getNoiseBiome(QuartPos.fromBlock(pos.getX()), QuartPos.fromBlock(pos.getY()),
                QuartPos.fromBlock(pos.getZ()), random.sampler());
    }

    /** A carver that starts in a chunk, with its index in the carvers of the biome. */
    private record Start(int index, ConfiguredWorldCarver<?> carver) {
    }
}
