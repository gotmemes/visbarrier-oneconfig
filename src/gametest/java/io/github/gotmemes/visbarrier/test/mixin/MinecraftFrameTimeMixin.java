package io.github.gotmemes.visbarrier.test.mixin;

import io.github.gotmemes.visbarrier.test.RenderCounters;
import net.minecraft.client.Minecraft;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Test-only: records the slowest frame since the last reset, to log how smooth a refresh is. */
@Mixin(Minecraft.class)
public abstract class MinecraftFrameTimeMixin {

    @Shadow
    public abstract long getFrameTimeNs();

    @Inject(method = "renderFrame", at = @At("RETURN"))
    private void visbarrierTest$recordFrame(boolean advanceGameTime, CallbackInfo ci) {
        RenderCounters.recordFrame(this.getFrameTimeNs());
    }
}
