package io.github.gotmemes.visbarrier.ctm;

/**
 * Pure CTM tile math, with no Minecraft dependencies. Ported unchanged from the 1.8.9 mod's
 * {@code CTMMath}. Neighbour flag indices are public so {@link CtmNeighbourhood} fills the mask
 * using the same layout this class reads.
 */
public final class CtmMath {
    private CtmMath() {
    }

    // Tile indices, matching the ctm_compact layout of assets/visbarrier/textures/block/ctm/N.png:
    // 0 = no neighbours           - full border on all sides
    // 1 = all neighbours          - no border (fully connected interior)
    // 2 = vertical neighbours     - borders on left + right
    // 3 = horizontal neighbours   - borders on top + bottom
    // 4 = H+V neighbours, no diagonal - corner notch
    public static final int TILE_ISOLATED = 0;
    public static final int TILE_FULL = 1;
    public static final int TILE_VERTICAL = 2;
    public static final int TILE_HORIZONTAL = 3;
    public static final int TILE_CORNER = 4;
    public static final int TILE_COUNT = 5;

    // Neighbour flag indices, relative to the face-local UV axes.
    public static final int RIGHT = 0;
    public static final int LEFT = 1;
    public static final int UP = 2;
    public static final int DOWN = 3;
    public static final int TOP_RIGHT = 4;
    public static final int TOP_LEFT = 5;
    public static final int BOTTOM_RIGHT = 6;
    public static final int BOTTOM_LEFT = 7;

    // Quadrants of a face in UV space (u = 0 is left, v = 0 is top).
    public static final int QUADRANT_TL = 0;
    public static final int QUADRANT_TR = 1;
    public static final int QUADRANT_BL = 2;
    public static final int QUADRANT_BR = 3;

    /**
     * Tile index for one quadrant, read from the three relevant bits of a packed neighbour mask
     * (bit positions are the RIGHT/LEFT/UP/DOWN/diagonal constants above).
     *
     * <pre>
     *   TL: tile(mask, LEFT,  UP,   TOP_LEFT)
     *   TR: tile(mask, RIGHT, UP,   TOP_RIGHT)
     *   BL: tile(mask, LEFT,  DOWN, BOTTOM_LEFT)
     *   BR: tile(mask, RIGHT, DOWN, BOTTOM_RIGHT)
     * </pre>
     */
    public static int tile(int neighbourMask, int horizBit, int vertBit, int diagBit) {
        return getTile(
                (neighbourMask & (1 << horizBit)) != 0,
                (neighbourMask & (1 << vertBit)) != 0,
                (neighbourMask & (1 << diagBit)) != 0);
    }

    /** Tile index for quadrant {@code QUADRANT_TL..QUADRANT_BR} of a face with these neighbour flags. */
    public static int quadrantTile(int neighbourMask, int quadrant) {
        return switch (quadrant) {
            case QUADRANT_TL -> tile(neighbourMask, LEFT, UP, TOP_LEFT);
            case QUADRANT_TR -> tile(neighbourMask, RIGHT, UP, TOP_RIGHT);
            case QUADRANT_BL -> tile(neighbourMask, LEFT, DOWN, BOTTOM_LEFT);
            case QUADRANT_BR -> tile(neighbourMask, RIGHT, DOWN, BOTTOM_RIGHT);
            default -> throw new IllegalArgumentException("quadrant " + quadrant);
        };
    }

    public static int getTile(boolean horiz, boolean vert, boolean diagonal) {
        if (!horiz && !vert) return TILE_ISOLATED;
        if (horiz && !vert) return TILE_HORIZONTAL;
        if (!horiz) return TILE_VERTICAL;
        if (diagonal) return TILE_FULL;
        return TILE_CORNER;
    }
}
