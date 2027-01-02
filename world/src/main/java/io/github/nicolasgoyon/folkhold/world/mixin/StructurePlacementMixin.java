package io.github.nicolasgoyon.folkhold.world.mixin;

import com.llamalad7.mixinextras.injector.ModifyReturnValue;
import io.github.nicolasgoyon.folkhold.world.village.structure.VillageClearance;
import net.minecraft.world.level.chunk.ChunkGeneratorStructureState;
import net.minecraft.world.level.levelgen.structure.placement.StructurePlacement;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

/**
 * Keeps the structure sets of the tag {@code #folkhold_world:away_from_villages} away from the faction villages. The
 * exclusion zone of a placement accepts one other set only, and some of these sets use it for the vanilla villages.
 */
@Mixin(StructurePlacement.class)
public abstract class StructurePlacementMixin {
    @ModifyReturnValue(method = "isStructureChunk", at = @At("RETURN"))
    protected boolean folkhold$awayFromVillages(boolean original, ChunkGeneratorStructureState state, int x, int z) {
        return original && !VillageClearance.isTooClose(state, (StructurePlacement) (Object) this, x, z);
    }
}
