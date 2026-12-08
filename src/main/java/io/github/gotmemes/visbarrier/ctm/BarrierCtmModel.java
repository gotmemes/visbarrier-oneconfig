package io.github.gotmemes.visbarrier.ctm;

import io.github.gotmemes.visbarrier.config.VisbarrierConfig;
import java.util.function.Predicate;
import net.fabricmc.fabric.api.client.model.loading.v1.wrapper.WrapperBlockStateModel;
import net.fabricmc.fabric.api.client.renderer.v1.mesh.MutableQuadView;
import net.fabricmc.fabric.api.client.renderer.v1.mesh.QuadEmitter;
import net.fabricmc.fabric.api.util.TriState;
import net.minecraft.client.renderer.block.BlockAndTintGetter;
import net.minecraft.client.renderer.block.dispatch.BlockStateModel;
import net.minecraft.client.resources.model.sprite.Material;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.block.state.BlockState;

/**
 * The barrier model with connected textures. It wraps the plain bordered cube
 * ({@code assets/minecraft/models/block/barrier.json}), which it falls back to while connected
 * textures are off.
 *
 * <p>With CTM on, each visible face is split into 4 quadrants, and each quadrant shows the matching
 * quarter of one of the 5 tiles, picked from the barrier neighbourhood (the 1.8.9 algorithm). When all
 * four quadrants pick the same tile, the face is emitted as one whole-tile quad instead. Fabric's
 * renderer hands us the level and position directly, so the 1.8.9 {@code BlockPosCapture}
 * ThreadLocal and its {@code BlockModelRenderer} mixin are gone. The chunk layer comes from the
 * tile's transparency in {@code postMaterialBake}, which puts the bundled alpha-90 tiles in
 * TRANSLUCENT.</p>
 */
public final class BarrierCtmModel extends WrapperBlockStateModel {

    private static final Direction[] DIRECTIONS = Direction.values();

    private final Material.Baked[] tiles;

    public BarrierCtmModel(BlockStateModel wrapped, Material.Baked[] tiles) {
        super(wrapped);
        if (tiles.length != CtmMath.TILE_COUNT) {
            throw new IllegalArgumentException("expected " + CtmMath.TILE_COUNT + " tiles, got " + tiles.length);
        }
        this.tiles = tiles.clone();
    }

    @Override
    public void emitQuads(QuadEmitter emitter, BlockAndTintGetter level, BlockPos pos, BlockState state,
                          RandomSource random, Predicate<Direction> cullTest) {
        if (!VisbarrierConfig.connectedTextures) {
            super.emitQuads(emitter, level, pos, state, random, cullTest);
            return;
        }

        boolean haveNeighbourhood = false;
        int neighbourhood = 0;
        for (Direction face : DIRECTIONS) {
            if (cullTest.test(face)) {
                continue;
            }
            if (!haveNeighbourhood) {
                // Computed once per block, on the first visible face, and shared by the rest.
                neighbourhood = CtmNeighbourhood.compute(level, pos);
                haveNeighbourhood = true;
            }
            int flags = CtmNeighbourhood.faceFlags(neighbourhood, face);
            int tl = CtmMath.quadrantTile(flags, CtmMath.QUADRANT_TL);
            int tr = CtmMath.quadrantTile(flags, CtmMath.QUADRANT_TR);
            int bl = CtmMath.quadrantTile(flags, CtmMath.QUADRANT_BL);
            int br = CtmMath.quadrantTile(flags, CtmMath.QUADRANT_BR);
            if (tl == tr && tl == bl && tl == br) {
                // Four quarters of one tile are that whole tile: one quad, same pixels. This is the
                // common case (every interior face of a large surface, every face of an isolated
                // barrier) and cuts translucent geometry, upload and sorting by 4x there.
                emitRect(emitter, face, 0f, 0f, 1f, 1f, this.tiles[tl]);
            } else {
                emitRect(emitter, face, 0f, 0f, 0.5f, 0.5f, this.tiles[tl]);
                emitRect(emitter, face, 0.5f, 0f, 1f, 0.5f, this.tiles[tr]);
                emitRect(emitter, face, 0f, 0.5f, 0.5f, 1f, this.tiles[bl]);
                emitRect(emitter, face, 0.5f, 0.5f, 1f, 1f, this.tiles[br]);
            }
        }
    }

    /**
     * The geometry depends on the neighbours, so it must never be cached by model identity. Null is
     * the {@code FabricBlockStateModel} default for "no key".
     */
    @Override
    public Object createGeometryKey(BlockAndTintGetter level, BlockPos pos, BlockState state, RandomSource random) {
        return null;
    }

    /**
     * The face-local rectangle (u0, v0)..(u1, v1) of a face, textured with the same rectangle of the
     * tile: a quadrant samples that quarter of its tile, the whole face samples the whole tile.
     */
    private static void emitRect(QuadEmitter emitter, Direction face, float u0, float v0, float u1, float v1,
                                 Material.Baked tile) {
        // Same vertex order as 1.8.9 (and vanilla's face winding): (u0,v0) (u0,v1) (u1,v1) (u1,v0).
        vertex(emitter, 0, face, u0, v0);
        vertex(emitter, 1, face, u0, v1);
        vertex(emitter, 2, face, u1, v1);
        vertex(emitter, 3, face, u1, v0);

        emitter.nominalFace(face);
        emitter.cullFace(face);
        emitter.materialBake(tile, MutableQuadView.BAKE_NORMALIZED);
        emitter.color(-1, -1, -1, -1);
        emitter.ambientOcclusion(TriState.FALSE);
        emitter.emit();
    }

    /**
     * Writes one vertex. The face-local (u, v) is both the position within the face and the
     * normalized texture coordinate, so each quadrant samples the matching quarter of its tile.
     *
     * <pre>
     *   DOWN  : x = u,     y = 0,     z = 1 - v
     *   UP    : x = u,     y = 1,     z = v
     *   NORTH : x = 1 - u, y = 1 - v, z = 0
     *   SOUTH : x = u,     y = 1 - v, z = 1
     *   WEST  : x = 0,     y = 1 - v, z = u
     *   EAST  : x = 1,     y = 1 - v, z = 1 - u
     * </pre>
     */
    private static void vertex(QuadEmitter emitter, int index, Direction face, float u, float v) {
        float x, y, z;
        switch (face) {
            case DOWN -> { x = u; y = 0f; z = 1f - v; }
            case UP -> { x = u; y = 1f; z = v; }
            case NORTH -> { x = 1f - u; y = 1f - v; z = 0f; }
            case SOUTH -> { x = u; y = 1f - v; z = 1f; }
            case WEST -> { x = 0f; y = 1f - v; z = u; }
            case EAST -> { x = 1f; y = 1f - v; z = 1f - u; }
            default -> throw new IllegalStateException("face " + face);
        }
        emitter.pos(index, x, y, z);
        emitter.uv(index, u, v);
    }
}
