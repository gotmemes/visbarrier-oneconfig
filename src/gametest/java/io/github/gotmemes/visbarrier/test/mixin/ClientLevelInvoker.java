package io.github.gotmemes.visbarrier.test.mixin;

import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.world.level.block.Block;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Invoker;

/** Test-only: reads which block {@code doAnimateTick} would put marker particles on. */
@Mixin(ClientLevel.class)
public interface ClientLevelInvoker {

    @Invoker("getMarkerParticleTarget")
    Block visbarrierTest$getMarkerParticleTarget();
}
