package com.thenathe.lightwork.engine.client;

import com.thenathe.lightwork.engine.core.Counter;
import com.thenathe.lightwork.engine.mixin.client.SpriteImagesAccessor;
import java.nio.ByteBuffer;
import java.util.Arrays;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.stream.Stream;
import java.util.zip.DataFormatException;
import java.util.zip.Deflater;
import java.util.zip.Inflater;
import net.minecraft.client.renderer.texture.TextureAtlas;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import net.minecraft.util.Util;
import org.jspecify.annotations.Nullable;

/**
 * The game keeps every sprite and all of its smaller sizes in memory, though the graphics card has them, and hardly ever looks
 * at them again. This packs the ones nobody reads, and an image that is read after all is unpacked by the first read.
 */
public final class SpritePixels {
    /** A sprite's image in one size. */
    public interface Image {
        /** From now on it is packed when it wasn't read for a while. */
        void lightwork$packWhenUnused();

        /** Packs it if it wasn't read since the last call. Returns how much memory that saves. */
        long lightwork$packIfUnused(Deflater deflater);
    }

    private static final Counter PACKED = Counter.of("client.sprite_pixels_freed.packed");
    private static final Counter SAVED_BYTES = Counter.of("client.sprite_pixels_freed.saved_bytes");
    private static final Counter READ_AGAIN = Counter.of("client.sprite_pixels_freed.read_again");
    private static final int TICKS_BETWEEN = 300;
    /** Below this, what Java needs to keep an array eats up what packing saves. */
    private static final long SMALLEST = 512;

    private static final Map<TextureAtlas, List<Image>> IMAGES = new ConcurrentHashMap<>();
    private static final AtomicBoolean IS_PACKING = new AtomicBoolean();
    private static int ticks;

    private SpritePixels() {
    }

    /** Once the graphics card has the atlas. What it held before is closed. */
    public static void uploaded(TextureAtlas atlas, List<TextureAtlasSprite> sprites) {
        List<Image> images = sprites.stream().flatMap(sprite -> {
            SpriteImagesAccessor contents = (SpriteImagesAccessor) sprite.contents();
            return Stream.concat(Stream.of(contents.lightwork$sourceImage()), Stream.of(contents.lightwork$imagesBySize()));
        }).distinct().map(Image.class::cast).toList();
        images.forEach(Image::lightwork$packWhenUnused);
        IMAGES.put(atlas, images);
    }

    public static void tick() {
        if (++ticks % TICKS_BETWEEN == 0 && StartupRows.SPRITE_PIXELS_FREED.isActive() && IS_PACKING.compareAndSet(false, true)) {
            Util.backgroundExecutor().execute(SpritePixels::packUnused);
        }
    }

    private static void packUnused() {
        Deflater deflater = new Deflater(Deflater.BEST_SPEED);
        try {
            for (List<Image> images : IMAGES.values()) {
                for (Image image : images) {
                    long saved = image.lightwork$packIfUnused(deflater);
                    if (saved > 0) {
                        PACKED.add();
                        SAVED_BYTES.add(saved);
                    }
                }
            }
        } finally {
            deflater.end();
            IS_PACKING.set(false);
        }
    }

    public static void noteReadAgain() {
        READ_AGAIN.add();
    }

    /** Returns null if it isn't worth it: a quarter has to be saved at least. */
    public static byte @Nullable [] pack(ByteBuffer pixels, Deflater deflater) {
        int size = pixels.remaining();
        if (size < SMALLEST) {
            return null;
        }
        byte[] packed = new byte[size * 3 / 4];
        deflater.reset();
        deflater.setInput(pixels);
        deflater.finish();
        int length = deflater.deflate(packed);
        return deflater.finished() ? Arrays.copyOf(packed, length) : null;
    }

    /** Fills {@code pixels} with what {@link #pack} was given. */
    public static void unpack(byte[] packed, ByteBuffer pixels) {
        Inflater inflater = new Inflater();
        try {
            inflater.setInput(packed);
            while (pixels.hasRemaining()) {
                if (inflater.inflate(pixels) == 0) {
                    throw new IllegalStateException("an image was packed too short");
                }
            }
        } catch (DataFormatException problem) {
            throw new IllegalStateException("an image was packed wrong", problem);
        } finally {
            inflater.end();
        }
    }
}
