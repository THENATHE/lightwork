package com.thenathe.lightwork.engine.client;

import com.mojang.blaze3d.platform.NativeImage;
import com.thenathe.lightwork.engine.core.Counter;
import net.minecraft.client.resources.metadata.animation.FrameSize;
import net.minecraft.resources.Identifier;
import org.jspecify.annotations.Nullable;

/** Makes the block and item textures of large resource packs smaller while they are loaded. */
public final class TextureCap {
    private static final int NO_LIMIT = 0;
    private static final Counter SHRUNK = Counter.of("client.texture_cap.shrunk");

    /** What the textures in use were loaded with, null before any were. */
    private static volatile @Nullable Integer loadedLimit;

    private TextureCap() {
    }

    private static int limit() {
        return StartupRows.TEXTURE_CAP.isActive() ? StartupRows.TEXTURE_SIZE.get().pixels() : NO_LIMIT;
    }

    /** Whether the settings changed since the textures were loaded, so that they have to be loaded again. */
    public static boolean isOutdated() {
        Integer loaded = loadedLimit;
        return loaded != null && loaded != limit();
    }

    /** By how much to divide the width and height of a texture, or 1. An animation's frames all shrink alike. */
    public static int divisor(Identifier name, FrameSize frame) {
        int limit = limit();
        loadedLimit = limit;
        boolean isCapped = limit != NO_LIMIT && (name.getPath().startsWith("block/") || name.getPath().startsWith("item/"));
        return isCapped ? divisor(frame.width(), frame.height(), limit) : 1;
    }

    static int divisor(int width, int height, int limit) {
        int divisor = 1;
        while (Math.min(width, height) / divisor > limit && width % (divisor * 2) == 0 && height % (divisor * 2) == 0) {
            divisor *= 2;
        }
        return divisor;
    }

    /** Closes the large one. */
    public static NativeImage shrink(NativeImage image, int divisor) {
        SHRUNK.add();
        int width = image.getWidth() / divisor;
        int height = image.getHeight() / divisor;
        int[] pixels = shrink(image.getPixels(), image.getWidth(), image.getHeight(), divisor);
        NativeImage small = new NativeImage(image.format(), width, height, false);
        for (int y = 0; y < height; y++) {
            for (int x = 0; x < width; x++) {
                small.setPixel(x, y, pixels[y * width + x]);
            }
        }
        image.close();
        return small;
    }

    /** Means of the squares that become one pixel. Colors count by how solid they are, so what is hidden in a hole doesn't show. */
    static int[] shrink(int[] pixels, int width, int height, int divisor) {
        int smallWidth = width / divisor;
        int[] small = new int[smallWidth * (height / divisor)];
        for (int i = 0; i < small.length; i++) {
            int left = i % smallWidth * divisor;
            int top = i / smallWidth * divisor;
            long alpha = 0;
            long red = 0;
            long green = 0;
            long blue = 0;
            for (int y = top; y < top + divisor; y++) {
                for (int x = left; x < left + divisor; x++) {
                    int pixel = pixels[y * width + x];
                    int weight = pixel >>> 24;
                    alpha += weight;
                    red += weight * (pixel >> 16 & 255);
                    green += weight * (pixel >> 8 & 255);
                    blue += weight * (pixel & 255);
                }
            }
            if (alpha > 0) {
                long half = alpha / 2;
                int count = divisor * divisor;
                small[i] = (int) ((alpha + count / 2) / count << 24 | (red + half) / alpha << 16 | (green + half) / alpha << 8 | (blue + half) / alpha);
            }
        }
        return small;
    }
}
