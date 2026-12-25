package com.thenathe.headroom.client;

import com.mojang.blaze3d.font.GlyphBitmap;
import com.mojang.blaze3d.font.GlyphInfo;
import com.mojang.blaze3d.font.GlyphProvider;
import com.mojang.blaze3d.font.UnbakedGlyph;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.renderpearl.api.textures.GpuTexture;
import com.thenathe.headroom.core.Counter;
import it.unimi.dsi.fastutil.ints.IntArrays;
import it.unimi.dsi.fastutil.ints.IntOpenHashSet;
import it.unimi.dsi.fastutil.ints.IntSet;
import java.nio.IntBuffer;
import java.util.Arrays;
import java.util.function.IntFunction;
import net.minecraft.client.gui.font.glyphs.BakedGlyph;
import org.jspecify.annotations.Nullable;
import org.lwjgl.system.MemoryUtil;

/**
 * The letters of the fallback font, over 100,000 of them, in a few arrays instead of three objects each. Every letter is 16 rows
 * of up to 32 pixels, one bit each.
 */
public final class PackedGlyphs implements GlyphProvider {
    /** One letter as the game loaded it, with rows that start at the highest bit. */
    public interface Source {
        int headroom$row(int index);

        int headroom$left();

        int headroom$right();
    }

    private static final Counter PACKED = Counter.of("client.packed_unifont.glyphs");
    private static final int HEIGHT = 16;

    /** What the font in use was loaded with, null before it was. */
    private static volatile @Nullable Boolean isLoadedPacked;

    /** Sorted, with the other arrays in the same order. */
    private final int[] codepoints;
    /** Two for each row, the left half first. The right one is left out for letters that have nothing there. */
    private final short[] rows;
    private final int[] starts;
    private final byte[] lefts;
    private final byte[] rights;

    /** Whether to pack the font that is being loaded. */
    public static boolean isWanted() {
        boolean isWanted = StartupRows.PACKED_UNIFONT.isActive();
        isLoadedPacked = isWanted;
        return isWanted;
    }

    /** Whether the setting changed since the font was loaded, so that it has to be loaded again. */
    public static boolean isOutdated() {
        Boolean isPacked = isLoadedPacked;
        return isPacked != null && isPacked != StartupRows.PACKED_UNIFONT.isActive();
    }

    /** {@code glyphOf} has a letter for each of the codepoints. */
    public PackedGlyphs(int[] codepoints, IntFunction<Source> glyphOf) {
        this.codepoints = codepoints.clone();
        IntArrays.quickSort(this.codepoints);
        starts = new int[codepoints.length + 1];
        lefts = new byte[codepoints.length];
        rights = new byte[codepoints.length];
        short[] all = new short[codepoints.length * HEIGHT];
        int end = 0;
        for (int i = 0; i < this.codepoints.length; i++) {
            Source glyph = glyphOf.apply(this.codepoints[i]);
            lefts[i] = (byte) glyph.headroom$left();
            rights[i] = (byte) glyph.headroom$right();
            starts[i] = end;
            if (all.length < end + HEIGHT * 2) {
                all = Arrays.copyOf(all, all.length + all.length / 4 + HEIGHT * 2);
            }
            int rightHalf = 0;
            for (int row = 0; row < HEIGHT; row++) {
                int bits = glyph.headroom$row(row);
                all[end + row] = (short) (bits >>> 16);
                all[end + HEIGHT + row] = (short) bits;
                rightHalf |= bits & 0xffff;
            }
            end += rightHalf == 0 ? HEIGHT : HEIGHT * 2;
        }
        starts[codepoints.length] = end;
        rows = Arrays.copyOf(all, end);
        PACKED.add(codepoints.length);
    }

    @Override
    public @Nullable UnbakedGlyph getGlyph(int codepoint) {
        int index = Arrays.binarySearch(codepoints, codepoint);
        return index < 0 ? null : new Glyph(index);
    }

    @Override
    public IntSet getSupportedGlyphs() {
        return new IntOpenHashSet(codepoints);
    }

    int row(int index, int row) {
        int start = starts[index];
        int left = rows[start + row] << 16;
        return starts[index + 1] - start == HEIGHT ? left : left | rows[start + HEIGHT + row] & 0xffff;
    }

    /** Whether a letter came through as it was. */
    public boolean isSame(int codepoint, Source glyph) {
        int index = Arrays.binarySearch(codepoints, codepoint);
        if (index < 0 || lefts[index] != glyph.headroom$left() || rights[index] != glyph.headroom$right()) {
            return false;
        }
        for (int row = 0; row < HEIGHT; row++) {
            if (row(index, row) != glyph.headroom$row(row)) {
                return false;
            }
        }
        return true;
    }

    /** Pixels from {@code left} to {@code right}, both included and counted from the highest bit. A letter's edges may be past its bits. */
    static void unpack(int bits, int left, int right, IntBuffer pixels) {
        for (int column = left; column <= right; column++) {
            boolean isSet = column >= 0 && column < Integer.SIZE && (bits >>> Integer.SIZE - 1 - column & 1) != 0;
            pixels.put(isSet ? -1 : 0);
        }
    }

    private final class Glyph implements UnbakedGlyph, GlyphInfo, GlyphBitmap {
        private final int index;

        private Glyph(int index) {
            this.index = index;
        }

        @Override
        public GlyphInfo info() {
            return this;
        }

        @Override
        public BakedGlyph bake(Stitcher stitcher) {
            return stitcher.stitch(this, this);
        }

        @Override
        public float getAdvance() {
            return getPixelWidth() / 2 + 1;
        }

        @Override
        public float getShadowOffset() {
            return 0.5f;
        }

        @Override
        public float getBoldOffset() {
            return 0.5f;
        }

        @Override
        public float getOversample() {
            return 2;
        }

        @Override
        public int getPixelWidth() {
            return rights[index] - lefts[index] + 1;
        }

        @Override
        public int getPixelHeight() {
            return HEIGHT;
        }

        @Override
        public boolean isColored() {
            return true;
        }

        @Override
        public void upload(int x, int y, GpuTexture texture) {
            IntBuffer pixels = MemoryUtil.memAllocInt(getPixelWidth() * HEIGHT);
            for (int row = 0; row < HEIGHT; row++) {
                unpack(row(index, row), lefts[index], rights[index], pixels);
            }
            pixels.rewind();
            RenderSystem.getDevice().createCommandEncoder().writeToTexture(texture, MemoryUtil.memByteBuffer(pixels), 0, 0, x, y, getPixelWidth(), HEIGHT);
            MemoryUtil.memFree(pixels);
        }
    }
}
