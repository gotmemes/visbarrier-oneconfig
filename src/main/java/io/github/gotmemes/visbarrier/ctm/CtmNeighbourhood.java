package io.github.gotmemes.visbarrier.ctm;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.block.Blocks;

/**
 * Barrier neighbour lookups for CTM. Port of the 1.8.9 {@code CTMUtil_v1_8}; the tile math itself is
 * in {@link CtmMath}.
 *
 * <p>The 3x3x3 barrier neighbourhood is read <b>once per block</b> ({@link #compute}, 18 lookups;
 * the 8 pure 3D corners are never needed by any face) and packed into an int. Each face then reads
 * its 8 in-plane neighbour flags out of that mask ({@link #faceFlags}) with no further world access.
 */
public final class CtmNeighbourhood {
    private CtmNeighbourhood() {
    }

    /**
     * Face-local axes: [0] is the texture-right (U+) direction, [1] is texture-down (V+). They match
     * the vertex table in {@link BarrierCtmModel}, which is the 1.8.9 one.
     *
     * <pre>
     * DOWN  : U+ = EAST,  V+ = NORTH
     * UP    : U+ = EAST,  V+ = SOUTH
     * NORTH : U+ = WEST,  V+ = DOWN
     * SOUTH : U+ = EAST,  V+ = DOWN
     * WEST  : U+ = SOUTH, V+ = DOWN
     * EAST  : U+ = NORTH, V+ = DOWN
     * </pre>
     */
    private static final Direction[][] FACE_AXES = new Direction[6][];

    /** Per face, the neighbourhood bit for each CtmMath flag index (RIGHT .. BOTTOM_LEFT). */
    private static final int[][] FACE_CELL_BITS = new int[6][8];

    static {
        FACE_AXES[Direction.DOWN.get3DDataValue()] = new Direction[]{Direction.EAST, Direction.NORTH};
        FACE_AXES[Direction.UP.get3DDataValue()] = new Direction[]{Direction.EAST, Direction.SOUTH};
        FACE_AXES[Direction.NORTH.get3DDataValue()] = new Direction[]{Direction.WEST, Direction.DOWN};
        FACE_AXES[Direction.SOUTH.get3DDataValue()] = new Direction[]{Direction.EAST, Direction.DOWN};
        FACE_AXES[Direction.WEST.get3DDataValue()] = new Direction[]{Direction.SOUTH, Direction.DOWN};
        FACE_AXES[Direction.EAST.get3DDataValue()] = new Direction[]{Direction.NORTH, Direction.DOWN};

        for (Direction face : Direction.values()) {
            Direction right = FACE_AXES[face.get3DDataValue()][0];
            Direction down = FACE_AXES[face.get3DDataValue()][1];
            Direction left = right.getOpposite();
            Direction up = down.getOpposite();
            int[] bits = FACE_CELL_BITS[face.get3DDataValue()];
            bits[CtmMath.RIGHT] = cellBit(right, null);
            bits[CtmMath.LEFT] = cellBit(left, null);
            bits[CtmMath.UP] = cellBit(up, null);
            bits[CtmMath.DOWN] = cellBit(down, null);
            bits[CtmMath.TOP_RIGHT] = cellBit(right, up);
            bits[CtmMath.TOP_LEFT] = cellBit(left, up);
            bits[CtmMath.BOTTOM_RIGHT] = cellBit(right, down);
            bits[CtmMath.BOTTOM_LEFT] = cellBit(left, down);
        }
    }

    /** Bit index of a relative cell (dx, dy, dz each in [-1, 1]) within the packed neighbourhood. */
    private static int cellIndex(int dx, int dy, int dz) {
        return (dx + 1) * 9 + (dy + 1) * 3 + (dz + 1);
    }

    private static int cellBit(Direction a, Direction b) {
        int dx = a.getStepX(), dy = a.getStepY(), dz = a.getStepZ();
        if (b != null) {
            dx += b.getStepX();
            dy += b.getStepY();
            dz += b.getStepZ();
        }
        return cellIndex(dx, dy, dz);
    }

    /**
     * Which of the 18 face/edge neighbours of {@code pos} are barriers. The 8 pure 3D corners are
     * skipped, because every face's in-plane neighbours are at most 2D diagonals.
     */
    public static int compute(BlockGetter level, BlockPos pos) {
        BlockPos.MutableBlockPos cursor = new BlockPos.MutableBlockPos();
        int mask = 0;
        for (int dx = -1; dx <= 1; dx++) {
            for (int dy = -1; dy <= 1; dy++) {
                for (int dz = -1; dz <= 1; dz++) {
                    if (dx == 0 && dy == 0 && dz == 0) continue; // the block itself
                    if (dx != 0 && dy != 0 && dz != 0) continue; // 3D corner: no face reads it
                    if (level.getBlockState(cursor.setWithOffset(pos, dx, dy, dz)).is(Blocks.BARRIER)) {
                        mask |= 1 << cellIndex(dx, dy, dz);
                    }
                }
            }
        }
        return mask;
    }

    /** The 8 in-plane neighbour flags of one face, packed by the CtmMath flag indices. */
    public static int faceFlags(int neighbourhood, Direction face) {
        int[] bits = FACE_CELL_BITS[face.get3DDataValue()];
        int flags = 0;
        for (int flag = 0; flag < 8; flag++) {
            if ((neighbourhood & (1 << bits[flag])) != 0) {
                flags |= 1 << flag;
            }
        }
        return flags;
    }
}
