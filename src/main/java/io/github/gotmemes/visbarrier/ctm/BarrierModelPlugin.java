package io.github.gotmemes.visbarrier.ctm;

import io.github.gotmemes.visbarrier.VisbarrierClient;
import java.util.Optional;
import java.util.concurrent.CompletableFuture;
import net.fabricmc.fabric.api.client.model.loading.v1.ModelLoadingPlugin;
import net.fabricmc.fabric.api.client.model.loading.v1.PreparableModelLoadingPlugin;
import net.fabricmc.fabric.api.resource.v1.pack.ModPackResources;
import net.minecraft.client.resources.model.ModelDebugName;
import net.minecraft.client.resources.model.sprite.Material;
import net.minecraft.resources.Identifier;
import net.minecraft.server.packs.PackResources;
import net.minecraft.server.packs.resources.Resource;
import net.minecraft.server.packs.resources.ResourceManager;
import net.minecraft.world.level.block.Blocks;

/**
 * Wraps the barrier's baked model in {@link BarrierCtmModel} on every resource reload.
 *
 * <p>As in 1.8.9, a resource pack that brings its own barrier texture or model turns CTM off, so the
 * pack's barrier renders as the pack intended. The check runs on the reload's resource manager: CTM
 * stays on only while both {@code minecraft:textures/block/barrier.png} and
 * {@code minecraft:models/block/barrier.json} come from this mod's own resources. A pack can still
 * restyle CTM itself by replacing {@code assets/visbarrier/textures/block/ctm/0..4.png}.</p>
 */
public final class BarrierModelPlugin implements PreparableModelLoadingPlugin<Boolean> {

    static final Identifier BARRIER_TEXTURE = Identifier.withDefaultNamespace("textures/block/barrier.png");
    static final Identifier BARRIER_MODEL = Identifier.withDefaultNamespace("models/block/barrier.json");
    private static final ModelDebugName DEBUG_NAME = () -> VisbarrierClient.MOD_ID + ":barrier_ctm";

    private static volatile boolean ctmActive;

    private BarrierModelPlugin() {
    }

    public static void register() {
        PreparableModelLoadingPlugin.register(
                (sharedState, executor) -> CompletableFuture.supplyAsync(
                        () -> bundledBarrierInUse(sharedState.resourceManager()), executor),
                new BarrierModelPlugin());
    }

    /** Whether the last resource reload wrapped the barrier in the CTM model. */
    public static boolean isCtmActive() {
        return ctmActive;
    }

    /** {@code visbarrier:block/ctm/<index>}, the sprite id of a CTM tile in the blocks atlas. */
    public static Identifier tileSprite(int index) {
        return Identifier.fromNamespaceAndPath(VisbarrierClient.MOD_ID, "block/ctm/" + index);
    }

    @Override
    public void initialize(Boolean useCtm, ModelLoadingPlugin.Context context) {
        ctmActive = useCtm;
        if (!useCtm) {
            return;
        }
        context.modifyBlockModelAfterBake().register((model, ctx) -> {
            if (!ctx.state().is(Blocks.BARRIER)) {
                return model;
            }
            Material.Baked[] tiles = new Material.Baked[CtmMath.TILE_COUNT];
            for (int i = 0; i < tiles.length; i++) {
                tiles[i] = ctx.baker().materials().get(new Material(tileSprite(i)), DEBUG_NAME);
            }
            return new BarrierCtmModel(model, tiles);
        });
    }

    private static boolean bundledBarrierInUse(ResourceManager resources) {
        // Both checks always run so the log names every overriding pack.
        boolean texture = fromThisMod(resources, BARRIER_TEXTURE);
        boolean model = fromThisMod(resources, BARRIER_MODEL);
        return texture && model;
    }

    private static boolean fromThisMod(ResourceManager resources, Identifier id) {
        Optional<Resource> resource = resources.getResource(id);
        if (resource.isEmpty()) {
            VisbarrierClient.LOGGER.warn("{} is missing; connected textures are off", id);
            return false;
        }
        PackResources source = resource.get().source();
        boolean ours = source instanceof ModPackResources mod
                && VisbarrierClient.MOD_ID.equals(mod.getFabricModMetadata().getId());
        if (!ours) {
            VisbarrierClient.LOGGER.info("{} comes from pack '{}'; connected textures are off so the pack's barrier shows as intended",
                    id, resource.get().sourcePackId());
        }
        return ours;
    }
}
