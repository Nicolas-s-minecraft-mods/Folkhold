package io.github.nicolasgoyon.folkhold.world.level;

import io.github.nicolasgoyon.folkhold.core.sim.village.PlotTerrain;
import java.util.Arrays;
import java.util.HashMap;
import java.util.Map;
import java.util.function.Predicate;
import net.minecraft.util.KeyDispatchDataCodec;
import net.minecraft.util.Mth;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.levelgen.Aquifer;
import net.minecraft.world.level.levelgen.DensityFunction;
import net.minecraft.world.level.levelgen.DensityFunctions;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.level.levelgen.NoiseBasedChunkGenerator;
import net.minecraft.world.level.levelgen.NoiseRouter;
import net.minecraft.world.level.levelgen.NoiseSettings;
import net.minecraft.world.level.levelgen.RandomState;
import net.minecraft.world.level.material.Fluids;

/**
 * The ground of a noise generator at the corners of its cells, one column at a time. It is faster than a
 * {@link net.minecraft.world.level.levelgen.NoiseChunk}: it calculates only the final density, and only from the top of
 * the level to the ground.
 *
 * <p>The density is the density of the noise chunk at the same position. The fluid is the fluid of the sea level: the
 * aquifers are not in the columns.
 *
 * <p>It is not thread-safe.
 */
final class GroundNoise {
    private static final Predicate<BlockState> SURFACE = Heightmap.Types.WORLD_SURFACE_WG.isOpaque();

    /** The aquifers of the game compare the fluid with the surface level plus this value. */
    private static final int AQUIFER_MARGIN = 8;

    private final Position position = new Position();
    private final DensityFunction density;
    private final DensityFunction surfaceLevel;
    private final Aquifer.FluidPicker fluids;
    private final int cellHeight;
    private final int firstLevel;
    private final int levels;
    private final int minY;

    /**
     * Makes the reader of a generator.
     *
     * @param generator the generator
     * @param random    the random state of the generator
     * @param settings  the noise settings in the heights of the level
     * @param minY      the lowest Y of the level
     */
    GroundNoise(NoiseBasedChunkGenerator generator, RandomState random, NoiseSettings settings, int minY) {
        this.cellHeight = settings.getCellHeight();
        this.firstLevel = Math.floorDiv(settings.minY(), cellHeight);
        this.levels = Math.floorDiv(settings.height(), cellHeight);
        this.minY = minY;
        this.fluids = generator.globalFluidPicker.get();
        NoiseRouter router = SourceRouter.of(random);
        this.surfaceLevel = router.preliminarySurfaceLevel();
        Map<DensityFunction, DensityFunction> cached = new HashMap<>();
        this.density = router.finalDensity().mapAll(function -> cached.computeIfAbsent(function, this::cache));
    }

    /**
     * Reads a column.
     *
     * @param x the X, a multiple of the cell width
     * @param z the Z, a multiple of the cell width
     * @return the column
     */
    PlotTerrain.Column column(int x, int z) {
        position.move(x, z);
        for (int level = levels - 1; level >= 0; level--) {
            int bottom = (firstLevel + level) * cellHeight;
            if (!solid(bottom)) {
                continue;
            }
            int y = bottom + cellHeight - 1;
            while (y > bottom && !solid(y)) {
                y--;
            }
            return column(x, z, y + 1);
        }
        return column(x, z, minY);
    }

    /**
     * True if the land without its caves is as high as a fluid, or higher. Then the fluid of a hole comes from the
     * aquifers.
     */
    boolean land(int x, int z, int fluid) {
        return surfaceLevel.compute(new DensityFunction.SinglePointContext(x, 0, z)) + AQUIFER_MARGIN >= fluid;
    }

    /** The column with a floor, and with the fluid of the sea level above it. */
    private PlotTerrain.Column column(int x, int z, int floor) {
        Aquifer.FluidStatus fluid = fluids.computeFluid(x, floor, z);
        BlockState state = fluid.at(floor);
        return SURFACE.test(state)
                ? new PlotTerrain.Column(fluid.fluidLevel(), floor, state.getFluidState().getType().isSame(Fluids.LAVA))
                : new PlotTerrain.Column(floor, floor, false);
    }

    private boolean solid(int y) {
        position.y = y;
        return density.compute(position) > 0.0;
    }

    /** Puts the caches of one column in place of the cache markers. */
    private DensityFunction cache(DensityFunction function) {
        if (function instanceof DensityFunctions.Marker marker) {
            return switch (marker.type()) {
                case Interpolated -> new Levels(marker.wrapped());
                case FlatCache -> new Flat(marker.wrapped(), true);
                case Cache2D -> new Flat(marker.wrapped(), false);
                case CacheOnce -> new Once(marker.wrapped());
                case CacheAllInCell -> marker.wrapped();
            };
        }
        return function instanceof DensityFunctions.HolderHolder holder ? holder.function().value() : function;
    }

    /** The position of the calculation. */
    private static final class Position implements DensityFunction.FunctionContext {
        private int x;
        private int y;
        private int z;
        /** The number of the column: a cache with another number is old. */
        private int column;

        private void move(int newX, int newZ) {
            x = newX;
            z = newZ;
            column++;
        }

        @Override
        public int blockX() {
            return x;
        }

        @Override
        public int blockY() {
            return y;
        }

        @Override
        public int blockZ() {
            return z;
        }
    }

    /** A density function with a cache. Only {@link GroundNoise} uses it, always with its own position. */
    private abstract static class Cached implements DensityFunction.SimpleFunction {
        final DensityFunction wrapped;

        Cached(DensityFunction wrapped) {
            this.wrapped = wrapped;
        }

        @Override
        public final double minValue() {
            return wrapped.minValue();
        }

        @Override
        public final double maxValue() {
            return wrapped.maxValue();
        }

        @Override
        public final KeyDispatchDataCodec<? extends DensityFunction> codec() {
            throw new UnsupportedOperationException("A cache has no codec");
        }
    }

    /** One value for each column. */
    private final class Flat extends Cached {
        private final boolean atZero;
        private int column;
        private double value;

        Flat(DensityFunction wrapped, boolean atZero) {
            super(wrapped);
            this.atZero = atZero;
        }

        @Override
        public double compute(FunctionContext context) {
            if (column != position.column) {
                int y = position.y;
                position.y = atZero ? 0 : y;
                value = wrapped.compute(position);
                position.y = y;
                column = position.column;
            }
            return value;
        }
    }

    /** The value of the last Y. */
    private final class Once extends Cached {
        private int column;
        private int y;
        private double value;

        Once(DensityFunction wrapped) {
            super(wrapped);
        }

        @Override
        public double compute(FunctionContext context) {
            if (column != position.column || y != position.y) {
                value = wrapped.compute(position);
                column = position.column;
                y = position.y;
            }
            return value;
        }
    }

    /** The values at the corners of the cells, with an interpolation between them. */
    private final class Levels extends Cached {
        private final double[] values = new double[levels + 1];
        private int column;

        Levels(DensityFunction wrapped) {
            super(wrapped);
        }

        @Override
        public double compute(FunctionContext context) {
            if (column != position.column) {
                Arrays.fill(values, Double.NaN);
                column = position.column;
            }
            int level = Math.floorDiv(position.y, cellHeight);
            int inCell = position.y - level * cellHeight;
            double low = value(level);
            return inCell == 0 ? low : Mth.lerp(inCell / (double) cellHeight, low, value(level + 1));
        }

        private double value(int level) {
            int index = level - firstLevel;
            if (Double.isNaN(values[index])) {
                int y = position.y;
                position.y = level * cellHeight;
                values[index] = wrapped.compute(position);
                position.y = y;
            }
            return values[index];
        }
    }
}
