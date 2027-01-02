package io.github.nicolasgoyon.folkhold.world.mixin;

import io.github.nicolasgoyon.folkhold.world.level.SourceRouter;
import net.minecraft.world.level.levelgen.NoiseRouter;
import net.minecraft.world.level.levelgen.RandomState;
import org.objectweb.asm.Opcodes;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.At.Shift;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Keeps the noise router of the game before another mod replaces it (see {@link SourceRouter}). */
@Mixin(RandomState.class)
public abstract class RandomStateMixin implements SourceRouter {
    @Shadow
    @Final
    private NoiseRouter router;

    @Unique
    private NoiseRouter folkhold_world$sourceRouter;

    @Inject(method = "<init>", at = @At(value = "FIELD", opcode = Opcodes.PUTFIELD, shift = Shift.AFTER,
            target = "Lnet/minecraft/world/level/levelgen/RandomState;"
                    + "router:Lnet/minecraft/world/level/levelgen/NoiseRouter;"))
    protected void folkhold_world$keepSourceRouter(CallbackInfo callback) {
        folkhold_world$sourceRouter = router;
    }

    @Override
    public NoiseRouter folkhold_world$sourceRouter() {
        return folkhold_world$sourceRouter;
    }
}
