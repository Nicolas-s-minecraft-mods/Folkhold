package io.github.nicolasgoyon.folkhold.world.mixin;

import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.raid.Raid;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.Constant;
import org.spongepowered.asm.mixin.injection.ModifyConstant;

import io.github.nicolasgoyon.folkhold.world.village.VillageRaids;

/**
 * A raid. At a large faction village, the raid keeps its raiders at a larger distance from its center (see
 * {@link VillageRaids#removalDistanceSqr}).
 */
@Mixin(Raid.class)
abstract class RaidMixin {
    // Mixin calls the injected method.
    @SuppressWarnings("UnusedMethod")
    @ModifyConstant(method = "updateRaiders", constant = @Constant(doubleValue = 12544.0))
    private double folkhold_world$keepRaiders(double distanceSqr, ServerLevel level) {
        return VillageRaids.removalDistanceSqr((Raid) (Object) this, level, distanceSqr);
    }
}
