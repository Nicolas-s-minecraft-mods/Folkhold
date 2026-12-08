package io.github.nicolasgoyon.folkhold.world.mixin;

import net.minecraft.core.BlockPos;
import net.minecraft.core.SectionPos;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.CarvedPumpkinBlock;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * The golem check of a carved pumpkin or a jack o'lantern. When such a block goes into a level, {@code onPlace} looks
 * for the snow golem and the iron golem patterns around it. This occurs for each placement in a loaded level, also for
 * the placement of a template or of a structure piece, with all the update flags. The iron golem pattern reads the
 * block state of each cell with no null check, and the state of a block in a chunk that is not loaded is null. Thus the
 * check stops the placement with a {@link NullPointerException} near a chunk that is not loaded.
 *
 * <p>This mixin does the golem check only when the level has all the chunks that the check reads. A player cannot place a
 * block near a chunk that is not loaded, thus the golems that a player builds do not change.
 */
@Mixin(CarvedPumpkinBlock.class)
// Mixin calls the injected method.
@SuppressWarnings("UnusedMethod")
abstract class CarvedPumpkinBlockMixin {
    /**
     * The distances to the blocks that the golem check reads. {@code BlockPattern.find} tries each corner from the
     * head to 2 blocks more on each axis. A pattern of 3 x 3 cells goes 2 blocks from its corner in each direction.
     */
    @Unique
    private static final int FOLKHOLD_WORLD$NEAR = 2;
    @Unique
    private static final int FOLKHOLD_WORLD$FAR = 4;

    @Inject(method = "trySpawnGolem", at = @At("HEAD"), cancellable = true)
    private void folkhold_world$onlyInLoadedChunks(Level level, BlockPos pos, CallbackInfo info) {
        for (int x = SectionPos.blockToSectionCoord(pos.getX() - FOLKHOLD_WORLD$NEAR);
                x <= SectionPos.blockToSectionCoord(pos.getX() + FOLKHOLD_WORLD$FAR); x++) {
            for (int z = SectionPos.blockToSectionCoord(pos.getZ() - FOLKHOLD_WORLD$NEAR);
                    z <= SectionPos.blockToSectionCoord(pos.getZ() + FOLKHOLD_WORLD$FAR); z++) {
                if (!level.hasChunk(x, z)) {
                    info.cancel();
                    return;
                }
            }
        }
    }
}
