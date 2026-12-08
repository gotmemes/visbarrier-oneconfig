package io.github.gotmemes.visbarrier.test.mixin;

import java.util.Queue;
import net.minecraft.client.particle.ParticleGroup;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

/** Test-only: the particles in one group. */
@Mixin(ParticleGroup.class)
public interface ParticleGroupAccessor {

    @Accessor("particles")
    Queue<?> visbarrierTest$particles();
}
