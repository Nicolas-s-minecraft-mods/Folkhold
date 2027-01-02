package io.github.nicolasgoyon.folkhold.world.village.structure;

import com.mojang.serialization.MapCodec;
import io.github.nicolasgoyon.folkhold.world.registry.ModPlacementModifiers;
import net.minecraft.core.BlockPos;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.levelgen.placement.PlacementContext;
import net.minecraft.world.level.levelgen.placement.PlacementFilter;
import net.minecraft.world.level.levelgen.placement.PlacementModifierType;

/**
 * A placement modifier that removes the positions in a faction village or in a chunk beside it (see
 * {@link VillageClearance#touchesVillage}).
 *
 * <p>Type {@code folkhold_world:away_from_villages}. The JSON object has no other field.
 */
public final class AwayFromVillagesFilter extends PlacementFilter {
    public static final AwayFromVillagesFilter INSTANCE = new AwayFromVillagesFilter();
    public static final MapCodec<AwayFromVillagesFilter> CODEC = MapCodec.unit(() -> INSTANCE);

    private AwayFromVillagesFilter() {
    }

    @Override
    protected boolean shouldPlace(PlacementContext context, RandomSource random, BlockPos origin) {
        return !VillageClearance.touchesVillage(context.getLevel(), ChunkPos.containing(origin));
    }

    @Override
    public PlacementModifierType<?> type() {
        return ModPlacementModifiers.AWAY_FROM_VILLAGES.get();
    }
}
