package io.github.gotmemes.visbarrier.mixin;

import io.github.gotmemes.visbarrier.VisbarrierState;
import io.github.gotmemes.visbarrier.config.VisbarrierConfig;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.particle.BlockMarker;
import net.minecraft.client.particle.SingleQuadParticle;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * Barrier marker particles that already exist when barriers become visible expire on their next
 * tick, as in 1.8.9 ({@code particleMaxAge = Integer.MIN_VALUE}). {@link ClientLevelMixin} stops
 * new ones from spawning; without this, markers spawned just before the toggle would float over the
 * rendered barriers for up to 4 seconds.
 */
@Mixin(BlockMarker.class)
public abstract class BlockMarkerMixin extends SingleQuadParticle {

  @Unique private boolean visbarrier$barrierMarker;

  private BlockMarkerMixin(
      ClientLevel level, double x, double y, double z, TextureAtlasSprite sprite) {
    super(level, x, y, z, sprite);
  }

  @Inject(method = "<init>", at = @At("TAIL"))
  private void visbarrier$rememberBlock(
      ClientLevel level, double x, double y, double z, BlockState state, CallbackInfo ci) {
    this.visbarrier$barrierMarker = state.is(Blocks.BARRIER);
  }

  /** BlockMarker does not declare tick(), so this is added to it as an override. */
  @Override
  public void tick() {
    if (this.visbarrier$barrierMarker
        && VisbarrierConfig.hideParticles
        && VisbarrierState.barriersVisible()) {
      this.remove();
      return;
    }
    super.tick();
  }
}
