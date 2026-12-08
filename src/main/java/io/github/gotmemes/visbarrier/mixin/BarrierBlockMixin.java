package io.github.gotmemes.visbarrier.mixin;

import io.github.gotmemes.visbarrier.VisbarrierState;
import net.minecraft.core.Direction;
import net.minecraft.world.level.block.BarrierBlock;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.RenderShape;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.minecraft.world.level.block.state.BlockState;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * Makes barriers meshable while they are toggled visible, and culls the faces between adjacent
 * barriers (the 1.8.9 {@code shouldSideBeRendered} rule) so a structure reads as one shape.
 *
 * <p>{@code BlockStateBase.getRenderShape()} calls straight through to the block every time (it is
 * not cached), so the new value takes effect on the next compile of each section; that is what
 * {@link io.github.gotmemes.visbarrier.render.BarrierRefresher} schedules.</p>
 */
@Mixin(BarrierBlock.class)
public abstract class BarrierBlockMixin extends Block {

    private BarrierBlockMixin(BlockBehaviour.Properties properties) {
        super(properties);
    }

    @Inject(method = "getRenderShape", at = @At("RETURN"), cancellable = true)
    private void visbarrier$renderWhenVisible(BlockState state, CallbackInfoReturnable<RenderShape> cir) {
        if (VisbarrierState.barriersVisible()) {
            cir.setReturnValue(RenderShape.MODEL);
        }
    }

    /**
     * Barriers are {@code noOcclusion}, so {@code Block.shouldRenderFace} would draw every face
     * between two barriers; this is the only check that can cull them. BarrierBlock does not
     * declare skipRendering, so this is added to it as an override.
     */
    @Override
    protected boolean skipRendering(BlockState state, BlockState neighborState, Direction direction) {
        return neighborState.is(Blocks.BARRIER) || super.skipRendering(state, neighborState, direction);
    }
}
