package com.thenathe.litelights.render.feature.shapes;

import java.util.Arrays;
import org.jspecify.annotations.Nullable;

/**
 * Where the head and the handle of a mace are in its picture, which has them from the lower left to the upper right as all
 * tools do. The head is the wide part, whatever a resource pack paints there. All sizes are shares of the picture's width.
 *
 * @param handle what is left of the picture without the head, but for the ends of the handle that go into it
 * @param across the middle of the head from the left
 * @param down the middle of the head from the top
 * @param size how wide and long the head is, on the average of both
 * @param handleWidth how wide the handle is, across its length
 */
record MaceParts(TexelMask handle, float across, float down, float size, float handleWidth) {
    /** What is at least this much as wide as the widest place belongs to the head. */
    private static final float WIDE = 0.6F;
    /** A head much longer than wide isn't one that a cube could stand for. */
    private static final float LONGEST = 1.6F;
    private static final float DIAGONAL = (float) Math.sqrt(2.0);
    /** How far the handle goes into the head, as a share of the head's length. */
    private static final float IN_THE_HEAD = 0.25F;

    /** Null if the picture has no such head on a handle. */
    static @Nullable MaceParts of(TexelMask picture) {
        int size = picture.width();
        if (picture.height() != size || picture.isEmpty()) {
            return null;
        }
        int[] widths = widthsAlong(picture);
        int widest = 0;
        for (int step = 0; step < widths.length; step++) {
            widest = widths[step] > widths[widest] ? step : widest;
        }
        float wide = widths[widest] * WIDE;
        int from = endOfHead(widths, widest, -1, wide);
        int to = endOfHead(widths, widest, 1, wide);
        float length = to - from + 1;
        boolean isCompact = Math.max(length / widths[widest], widths[widest] / length) <= LONGEST;
        int handleWidth = middleWidthBefore(widths, from);
        if (!isCompact || handleWidth == 0) {
            return null;
        }
        int overlap = Math.round(length * IN_THE_HEAD);
        int first = from + overlap;
        int last = to - overlap;
        int middle = middleAt(picture, widest);
        TexelMask handle = picture.where((x, y) -> {
            int step = step(size, x, y);
            boolean isInHead = step >= from && step <= to;
            return (step < first || step > last) && (!isInHead || Math.abs(x + y - middle) * 2 <= handleWidth);
        });
        // across the diagonal the sum of both places stays the same, and along it their difference
        float headStep = (from + to) / 2.0F - (size - 1);
        float across = ((middle + headStep) / 2.0F + 0.5F) / size;
        float down = ((middle - headStep) / 2.0F + 0.5F) / size;
        float headSize = (float) Math.sqrt(length * widths[widest]) / DIAGONAL / size;
        return new MaceParts(handle, across, down, headSize, handleWidth / DIAGONAL / size);
    }

    private static int endOfHead(int[] widths, int widest, int direction, float wide) {
        int end = widest;
        while (end + direction >= 0 && end + direction < widths.length && widths[end + direction] >= wide) {
            end += direction;
        }
        return end;
    }

    /** The width of the picture at each step from the lower left to the upper right, in half diagonals of a texel. */
    private static int[] widthsAlong(TexelMask picture) {
        int size = picture.width();
        int[] least = new int[size * 2 - 1];
        int[] most = new int[size * 2 - 1];
        Arrays.fill(least, Integer.MAX_VALUE);
        Arrays.fill(most, Integer.MIN_VALUE);
        for (int y = 0; y < size; y++) {
            for (int x = 0; x < size; x++) {
                if (picture.isDrawn(x, y)) {
                    int step = step(size, x, y);
                    least[step] = Math.min(least[step], x + y);
                    most[step] = Math.max(most[step], x + y);
                }
            }
        }
        // the texels of every other step lie between those of its neighbours
        int[] widths = new int[least.length];
        for (int step = 0; step < widths.length; step++) {
            int from = least[step];
            int to = most[step];
            if (step + 1 < widths.length && from <= to) {
                from = Math.min(from, least[step + 1]);
                to = Math.max(to, most[step + 1]);
            }
            widths[step] = from <= to ? to - from + 1 : 0;
        }
        return widths;
    }

    private static int step(int size, int x, int y) {
        return x + size - 1 - y;
    }

    private static int middleWidthBefore(int[] widths, int end) {
        int[] ofHandle = Arrays.stream(widths, 0, end).filter(width -> width > 0).sorted().toArray();
        return ofHandle.length == 0 ? 0 : ofHandle[ofHandle.length / 2];
    }

    /** Halfway across the picture at a step: the sum of both places of a texel there. */
    private static int middleAt(TexelMask picture, int step) {
        int size = picture.width();
        int least = Integer.MAX_VALUE;
        int most = Integer.MIN_VALUE;
        for (int x = Math.max(0, step - size + 1); x <= Math.min(size - 1, step); x++) {
            int y = x + size - 1 - step;
            if (picture.isDrawn(x, y)) {
                least = Math.min(least, x + y);
                most = Math.max(most, x + y);
            }
        }
        return (least + most) / 2;
    }
}
