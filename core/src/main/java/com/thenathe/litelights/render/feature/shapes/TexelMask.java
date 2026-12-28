package com.thenathe.litelights.render.feature.shapes;

import java.util.Arrays;
import java.util.BitSet;
import java.util.function.BiPredicate;

/**
 * Which texels of a texture are drawn, at the texture's own resolution. Shapes with thickness follow it: a wall stands
 * wherever a drawn texel has one beside it that isn't.
 */
public final class TexelMask {
    /** The alpha from which the game's cut-out shaders draw a texel. */
    private static final int DRAWN_FROM = 26;

    private final int width;
    private final int height;
    private final BitSet drawn;
    private final int hash;

    private TexelMask(int width, int height, BitSet drawn) {
        this.width = width;
        this.height = height;
        this.drawn = drawn;
        this.hash = (Integer.hashCode(width) * 31 + height) * 31 + drawn.hashCode();
    }

    /**
     * Reads the first frame of a texture. {@code pixels} have their alpha in the highest byte, {@code rowLength} of them
     * in a row.
     */
    public static TexelMask of(int[] pixels, int rowLength, int width, int height) {
        BitSet drawn = new BitSet(width * height);
        for (int y = 0; y < height; y++) {
            for (int x = 0; x < width; x++) {
                if (pixels[x + y * rowLength] >>> 24 >= DRAWN_FROM) {
                    drawn.set(x + y * width);
                }
            }
        }
        return new TexelMask(width, height, drawn);
    }

    public int width() {
        return width;
    }

    public int height() {
        return height;
    }

    public boolean isEmpty() {
        return drawn.isEmpty();
    }

    /** False outside of the texture. */
    public boolean isDrawn(int x, int y) {
        return x >= 0 && y >= 0 && x < width && y < height && drawn.get(x + y * width);
    }

    /**
     * What is drawn by either of two textures that are laid over each other, such as leather and its dyed part. They can
     * be of packs with different resolutions, and the finer one decides then.
     */
    public TexelMask with(TexelMask other) {
        if (other == this || other.equals(this)) {
            return this;
        }
        int commonWidth = Math.max(width, other.width);
        int commonHeight = Math.max(height, other.height);
        BitSet either = new BitSet(commonWidth * commonHeight);
        for (int y = 0; y < commonHeight; y++) {
            for (int x = 0; x < commonWidth; x++) {
                if (isDrawnAt(x, y, commonWidth, commonHeight) || other.isDrawnAt(x, y, commonWidth, commonHeight)) {
                    either.set(x + y * commonWidth);
                }
            }
        }
        return new TexelMask(commonWidth, commonHeight, either);
    }

    private boolean isDrawnAt(int x, int y, int commonWidth, int commonHeight) {
        return isDrawn(x * width / commonWidth, y * height / commonHeight);
    }

    /** Only the drawn texels that {@code filter} takes, by their places from the left and the top. */
    TexelMask where(BiPredicate<Integer, Integer> filter) {
        BitSet chosen = new BitSet(width * height);
        drawn.stream().filter(index -> filter.test(index % width, index / width)).forEach(chosen::set);
        return new TexelMask(width, height, chosen);
    }

    /** The same picture with half as many texels each way, drawn where at least half of the four were. This one if it has an odd size. */
    public TexelMask halved() {
        if (width < 2 || height < 2 || (width & 1) != 0 || (height & 1) != 0) {
            return this;
        }
        int halfWidth = width / 2;
        BitSet half = new BitSet(halfWidth * (height / 2));
        for (int y = 0; y < height / 2; y++) {
            for (int x = 0; x < halfWidth; x++) {
                int count = 0;
                for (int corner = 0; corner < 4; corner++) {
                    count += isDrawn(x * 2 + (corner & 1), y * 2 + (corner >> 1)) ? 1 : 0;
                }
                if (count >= 2) {
                    half.set(x + y * halfWidth);
                }
            }
        }
        return new TexelMask(halfWidth, height / 2, half);
    }

    @Override
    public boolean equals(Object other) {
        return other instanceof TexelMask mask && hash == mask.hash && width == mask.width && height == mask.height && drawn.equals(mask.drawn);
    }

    @Override
    public int hashCode() {
        return hash;
    }

    /** One line for each row of texels, for tests and logs. */
    @Override
    public String toString() {
        StringBuilder rows = new StringBuilder();
        char[] row = new char[width];
        for (int y = 0; y < height; y++) {
            Arrays.fill(row, '.');
            for (int x = 0; x < width; x++) {
                if (isDrawn(x, y)) {
                    row[x] = '#';
                }
            }
            rows.append(row).append('\n');
        }
        return rows.toString();
    }
}
