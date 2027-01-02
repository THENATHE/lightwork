package com.thenathe.litelights.render.feature.shapes;

import org.joml.Vector3f;
import org.joml.Vector3fc;

/**
 * A four-cornered face with a picture laid on it texel by texel, and where walls have to stand on it so that what is drawn
 * can have a thickness. Texels are counted along the first edge of the face ({@code column}) and along its last ({@code row}).
 */
final class TexelFace {
    /** Whether a drawn texel at the edge of the face ends there. The edge is given by the place in the middle of its stretch. */
    interface EdgeRule {
        boolean isOpen(float middleColumn, float middleRow);
    }

    /**
     * A wall on one side of a line of texels, from the texel {@code from} up to {@code to}. {@code isColumn} is for a line
     * that runs along the rows, {@code atEnd} for its side with the higher number.
     */
    record Wall(int line, int from, int to, boolean isColumn, boolean atEnd) {
        private float edge() {
            return atEnd ? line + 1 : line;
        }

        /** The column of the wall's first end, or of its second. */
        float column(boolean isSecond) {
            return isColumn ? edge() : isSecond ? to : from;
        }

        float row(boolean isSecond) {
            return isColumn ? isSecond ? to : from : edge();
        }
    }

    interface WallOutput {
        void wall(Wall wall);
    }

    /** Texture coordinates are fractions of the picture's size. */
    interface CornerOutput {
        void corner(Vector3f position, float u, float v, Vector3fc normal);
    }

    static final EdgeRule ALWAYS_OPEN = (middleColumn, middleRow) -> true;

    /** How much of a texel is left out at its edges, so that no neighbour's colour is read. */
    private static final float TEXEL_INSET = 0.05F;
    /** Lengths below this are none, in pixels. */
    private static final float NONE = 1.0e-3F;
    /** The side of a block, in pixels. */
    private static final float BLOCK = 16.0F;

    private final TexelMask mask;
    private final Vector3f start;
    private final Vector3f alongAcross;
    private final Vector3f alongDown;
    private final float startU;
    private final float startV;
    private final float acrossU;
    private final float acrossV;
    private final float downU;
    private final float downV;
    private final int across;
    private final int down;
    private final boolean isUneven;
    private final boolean isCounterClockwise;

    /** The corners go round the face, {@code normal} is where it looks, and {@code us} and {@code vs} are fractions of the picture. */
    TexelFace(Vector3fc[] corners, float[] us, float[] vs, Vector3fc normal, TexelMask mask) {
        this.mask = mask;
        start = new Vector3f(corners[0]);
        alongAcross = new Vector3f(corners[1]).sub(start);
        alongDown = new Vector3f(corners[3]).sub(start);
        startU = us[0] * mask.width();
        startV = vs[0] * mask.height();
        acrossU = us[1] * mask.width() - startU;
        acrossV = vs[1] * mask.height() - startV;
        downU = us[3] * mask.width() - startU;
        downV = vs[3] * mask.height() - startV;
        float exactAcross = Math.abs(acrossU) + Math.abs(acrossV);
        float exactDown = Math.abs(downU) + Math.abs(downV);
        boolean hasArea = alongAcross.length() > NONE && alongDown.length() > NONE && exactAcross > NONE && exactDown > NONE;
        across = hasArea ? Math.round(exactAcross) : 0;
        down = hasArea ? Math.round(exactDown) : 0;
        isUneven = hasArea && !(isWhole(startU) && isWhole(startV) && isWhole(acrossU) && isWhole(acrossV) && isWhole(downU) && isWhole(downV));
        isCounterClockwise = alongAcross.cross(alongDown, new Vector3f()).dot(normal) > 0.0F;
    }

    private static boolean isWhole(float number) {
        return Math.abs(number - Math.round(number)) < 0.02F;
    }

    /** The texels of the picture don't start and end where the face does. */
    boolean isUneven() {
        return isUneven;
    }

    int across() {
        return across;
    }

    int down() {
        return down;
    }

    boolean isDrawn(int column, int row) {
        if (column < 0 || row < 0 || column >= across || row >= down) {
            return false;
        }
        return mask.isDrawn((int) Math.floor(u(column + 0.5F, row + 0.5F) * mask.width()), (int) Math.floor(v(column + 0.5F, row + 0.5F) * mask.height()));
    }

    boolean hasAny() {
        for (int row = 0; row < down; row++) {
            for (int column = 0; column < across; column++) {
                if (isDrawn(column, row)) {
                    return true;
                }
            }
        }
        return false;
    }

    /** Where a crossing of the texels' grid is. */
    Vector3f place(float column, float row) {
        return new Vector3f(start).fma(column / across, alongAcross).fma(row / down, alongDown);
    }

    /**
     * An end of a wall that is moved into its texels by {@code inset}. The walls it meets have moved as well, so it gets longer by as
     * much where another texel touches its end, if only with a corner, and shorter otherwise. What is at the edge of the face stays, as
     * the face itself ends there too, and never gets shorter, as a texel of the next block may touch it.
     */
    Vector3f placeInside(Wall wall, boolean isSecond, float inset) {
        boolean isAtEdge = isAtEdge(wall);
        float line = wall.atEnd() ? wall.line() + 1 : wall.line();
        if (!isAtEdge) {
            line += wall.atEnd() ? -inset : inset;
        }
        float end = isSecond ? wall.to() : wall.from();
        if (end > 0.0F && end < (wall.isColumn() ? down : across)) {
            int next = isSecond ? wall.to() : wall.from() - 1;
            int beside = wall.line() + (wall.atEnd() ? 1 : -1);
            boolean isTouched = wall.isColumn() ? isDrawn(wall.line(), next) || isDrawn(beside, next) : isDrawn(next, wall.line()) || isDrawn(next, beside);
            float longer = isTouched ? inset : isAtEdge ? 0.0F : -inset;
            end += isSecond ? longer : -longer;
        }
        return wall.isColumn() ? place(line, end) : place(end, line);
    }

    float u(float column, float row) {
        return (startU + acrossU * column / across + downU * row / down) / mask.width();
    }

    float v(float column, float row) {
        return (startV + acrossV * column / across + downV * row / down) / mask.height();
    }

    /**
     * Whether the picture, laid beside itself, goes on past the edge of the face that is given as for an {@link EdgeRule}. Only
     * where the face goes from one side of the block straight to the other, as another block with the same picture has it there.
     */
    boolean goesOnInNextBlock(float middleColumn, float middleRow) {
        if (middleColumn == 0.0F || middleColumn == across) {
            return isAcrossBlock(alongAcross, middleColumn, middleRow) && isDrawn(middleColumn == 0.0F ? across - 1 : 0, (int) middleRow);
        }
        return isAcrossBlock(alongDown, middleColumn, middleRow) && isDrawn((int) middleColumn, middleRow == 0.0F ? down - 1 : 0);
    }

    private boolean isAcrossBlock(Vector3f along, float column, float row) {
        for (int axis = 0; axis < 3; axis++) {
            if (Math.abs(Math.abs(along.get(axis)) - BLOCK) < 0.01F && Math.abs(along.length() - BLOCK) < 0.01F) {
                float edge = place(column, row).get(axis);
                return Math.abs(edge) < 0.01F || Math.abs(edge - BLOCK) < 0.01F;
            }
        }
        return false;
    }

    boolean isAtEdge(Wall wall) {
        return wall.atEnd() ? wall.line() + 1 == (wall.isColumn() ? across : down) : wall.line() == 0;
    }

    /** Every wall there has to be, the longest stretches in one piece. */
    void forEachWall(EdgeRule edges, WallOutput output) {
        for (int column = 0; column < across; column++) {
            findWalls(column, true, false, edges, output);
            findWalls(column, true, true, edges, output);
        }
        for (int row = 0; row < down; row++) {
            findWalls(row, false, false, edges, output);
            findWalls(row, false, true, edges, output);
        }
    }

    private void findWalls(int line, boolean isColumn, boolean atEnd, EdgeRule edges, WallOutput output) {
        int length = isColumn ? down : across;
        int from = -1;
        for (int texel = 0; texel <= length; texel++) {
            boolean isOpen = texel < length && isOpen(line, texel, isColumn, atEnd, edges);
            if (isOpen && from < 0) {
                from = texel;
            } else if (!isOpen && from >= 0) {
                output.wall(new Wall(line, from, texel, isColumn, atEnd));
                from = -1;
            }
        }
    }

    private boolean isOpen(int line, int texel, boolean isColumn, boolean atEnd, EdgeRule edges) {
        int column = isColumn ? line : texel;
        int row = isColumn ? texel : line;
        if (!isDrawn(column, row)) {
            return false;
        }
        int beside = line + (atEnd ? 1 : -1);
        int lines = isColumn ? across : down;
        if (beside >= 0 && beside < lines) {
            return !isDrawn(isColumn ? beside : column, isColumn ? row : beside);
        }
        float edge = atEnd ? lines : 0.0F;
        return edges.isOpen(isColumn ? edge : texel + 0.5F, isColumn ? texel + 0.5F : edge);
    }

    /**
     * Writes a wall that stands between two edges, both given from its first end to its second. It looks away from the
     * texel it belongs to, goes round the same way as the face itself, and has the colours of its texels. False if it has
     * no area.
     */
    boolean write(Wall wall, Vector3f outerFrom, Vector3f outerTo, Vector3f innerFrom, Vector3f innerTo, CornerOutput output) {
        Vector3f normal = new Vector3f(outerTo).sub(outerFrom).cross(new Vector3f(innerFrom).sub(outerFrom));
        if (normal.length() < NONE * NONE) {
            return false;
        }
        normal.normalize();
        Vector3f outwards = new Vector3f(wall.isColumn() ? alongAcross : alongDown).mul(wall.atEnd() ? 1.0F : -1.0F);
        boolean isTurned = normal.dot(outwards) > 0.0F;
        if (!isTurned) {
            normal.negate();
        }

        float nearEdge = wall.atEnd() ? wall.line() + 1 - TEXEL_INSET : wall.line() + TEXEL_INSET;
        float farEdge = wall.atEnd() ? wall.line() + TEXEL_INSET : wall.line() + 1 - TEXEL_INSET;
        float first = wall.from() + TEXEL_INSET;
        float last = wall.to() - TEXEL_INSET;
        if (isTurned == isCounterClockwise) {
            put(outerFrom, nearEdge, first, wall.isColumn(), normal, output);
            put(outerTo, nearEdge, last, wall.isColumn(), normal, output);
            put(innerTo, farEdge, last, wall.isColumn(), normal, output);
            put(innerFrom, farEdge, first, wall.isColumn(), normal, output);
        } else {
            put(outerTo, nearEdge, last, wall.isColumn(), normal, output);
            put(outerFrom, nearEdge, first, wall.isColumn(), normal, output);
            put(innerFrom, farEdge, first, wall.isColumn(), normal, output);
            put(innerTo, farEdge, last, wall.isColumn(), normal, output);
        }
        return true;
    }

    private void put(Vector3f position, float line, float texel, boolean isColumn, Vector3fc normal, CornerOutput output) {
        float column = isColumn ? line : texel;
        float row = isColumn ? texel : line;
        output.corner(position, u(column, row), v(column, row), normal);
    }
}
