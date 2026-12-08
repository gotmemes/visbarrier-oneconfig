package io.github.gotmemes.visbarrier.mixin;

import io.github.gotmemes.visbarrier.VisbarrierState;
import io.github.gotmemes.visbarrier.config.VisbarrierConfig;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * No barrier marker particles while barriers are visible (the 1.8.9 {@code BarrierMixin}): in
 * creative, holding a barrier makes {@code doAnimateTick} spawn a marker on every nearby barrier,
 * which would sit on top of the rendered block. Light-block markers are untouched.
 */
@Mixin(ClientLevel.class)
public abstract class ClientLevelMixin {

  @Inject(method = "getMarkerParticleTarget", at = @At("RETURN"), cancellable = true)
  private void visbarrier$noBarrierMarkersWhileVisible(CallbackInfoReturnable<Block> cir) {
    if (VisbarrierConfig.hideParticles
        && VisbarrierState.barriersVisible()
        && cir.getReturnValue() == Blocks.BARRIER) {
      cir.setReturnValue(null);
    }
  }
}
