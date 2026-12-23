package com.thenathe.vibrancyvulkanized.ambient;

/**
 * How the blocks of a section and {@link #MARGIN} more on every side are laid out in a flat texture: five layers to a row,
 * four bytes per block. One block around is what filtering needs, and the second one is for looking at how light changes in
 * front of a surface.
 */
final class AmbientTile {
    static final int MARGIN = 2;
    static final int SIZE = 16 + 2 * MARGIN;
    static final int LAYERS_PER_ROW = 5;
    static final int WIDTH = SIZE * LAYERS_PER_ROW;
    static final int HEIGHT = SIZE * (SIZE / LAYERS_PER_ROW);
    static final int BYTES = WIDTH * HEIGHT * 4;

    private AmbientTile() {
    }

    /** Of the first byte. Coordinates start at 0 where the margin does. Layers go along z. */
    static int index(int x, int y, int z) {
        return ((z / LAYERS_PER_ROW * SIZE + y) * WIDTH + z % LAYERS_PER_ROW * SIZE + x) * 4;
    }

    /**
     * Stores bounced light at the index of a block. A full byte stands for {@code brightest}. Light brighter than that gets
     * darker as a whole, as cutting off each colour for itself would turn it grey.
     */
    static void putBounce(byte[] tile, int index, float red, float green, float blue, float brightest) {
        float scale = 255 / Math.max(brightest, Math.max(red, Math.max(green, blue)));
        tile[index] = (byte) Math.round(red * scale);
        tile[index + 1] = (byte) Math.round(green * scale);
        tile[index + 2] = (byte) Math.round(blue * scale);
    }

    /** Returns the same bounced light for when a full byte stands for {@code to} instead of {@code from}. */
    static byte[] rescale(byte[] bounce, float from, float to) {
        var scaled = bounce.clone();

        // the last of each four says whether a block has light at all
        for (int i = 0; i < scaled.length; i += 4) {
            putBounce(scaled, i, (bounce[i] & 0xFF) * from, (bounce[i + 1] & 0xFF) * from, (bounce[i + 2] & 0xFF) * from, to * 255);
        }

        return scaled;
    }
}
