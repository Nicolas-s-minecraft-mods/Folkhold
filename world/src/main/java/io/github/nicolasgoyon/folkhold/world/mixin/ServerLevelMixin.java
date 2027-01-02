package io.github.nicolasgoyon.folkhold.world.mixin;

import io.github.nicolasgoyon.folkhold.world.village.VillageRaids;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.raid.Raid;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * A server level. A raid at a large faction village also covers the outer wall of the village: the players there see
 * the raid, and the villagers go to their beds (see {@link VillageRaids#raidOfVillage}).
 */
@Mixin(ServerLevel.class)
abstract class ServerLevelMixin {
    // Mixin calls the injected method.
    @SuppressWarnings("UnusedMethod")
    @Inject(method = "getRaidAt", at = @At("RETURN"), cancellable = true)
    private void folkhold_world$raidOfVillage(BlockPos pos, CallbackInfoReturnable<Raid> info) {
        if (info.getReturnValue() == null) {
            VillageRaids.raidOfVillage((ServerLevel) (Object) this, pos).ifPresent(info::setReturnValue);
        }
    }
}
