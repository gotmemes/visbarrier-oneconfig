package io.github.gotmemes.visbarrier.test.mixin;

import io.github.gotmemes.visbarrier.test.RenderCounters;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import net.minecraft.client.renderer.LevelRenderer;

/**
 * Test-only: counts full geometry invalidations. {@code LevelExtractor.allChanged()} (the forced
 * reload) always ends here; a smooth toggle must never reach it.
 */
@Mixin(LevelRenderer.class)
public abstract class LevelRendererInvalidateCounterMixin {

    @Inject(method = "invalidateCompiledGeometry", at = @At("HEAD"))
    private void visbarrierTest$count(CallbackInfo ci) {
        RenderCounters.INVALIDATIONS.incrementAndGet();
    }
}
