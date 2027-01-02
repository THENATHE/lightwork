package com.thenathe.lightwork.engine.client;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;

import java.util.Random;
import java.util.function.IntUnaryOperator;
import net.minecraft.util.ARGB;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

class TexturesTest {
    /** Every point of every place between four pixels, as the game measures it. */
    private static float measureAll(int[] pixels, int width, int height, float limit, float scale) {
        float coverage = 0;
        for (int y = 0; y < height - 1; y++) {
            for (int x = 0; x < width - 1; x++) {
                float topLeft = Math.clamp(ARGB.alphaFloat(pixels[y * width + x]) * scale, 0.0f, 1.0f);
                float topRight = Math.clamp(ARGB.alphaFloat(pixels[y * width + x + 1]) * scale, 0.0f, 1.0f);
                float bottomLeft = Math.clamp(ARGB.alphaFloat(pixels[(y + 1) * width + x]) * scale, 0.0f, 1.0f);
                float bottomRight = Math.clamp(ARGB.alphaFloat(pixels[(y + 1) * width + x + 1]) * scale, 0.0f, 1.0f);
                float solid = 0;
                for (int row = 0; row < 4; row++) {
                    float down = (row + 0.5f) / 4;
                    for (int column = 0; column < 4; column++) {
                        float right = (column + 0.5f) / 4;
                        float alpha = topLeft * (1.0f - right) * (1.0f - down) + topRight * right * (1.0f - down) + bottomLeft * (1.0f - right) * down
                            + bottomRight * right * down;
                        if (alpha > limit) {
                            solid++;
                        }
                    }
                }
                coverage += solid / 16;
            }
        }
        return coverage / ((width - 1) * (height - 1));
    }

    private static int[] image(int size, IntUnaryOperator alpha) {
        int[] pixels = new int[size * size];
        for (int i = 0; i < pixels.length; i++) {
            pixels[i] = alpha.applyAsInt(i) << 24 | 0x336699;
        }
        return pixels;
    }

    @Test
    @DisplayName("how solid a texture is comes out the same to the last bit")
    void coverage() {
        Random random = new Random(6);
        int[][] images = {image(16, i -> 255), image(16, i -> 0), image(32, i -> random.nextInt(256)), image(32, i -> random.nextInt(3) == 0 ? 0 : 255),
            image(16, i -> 127), image(16, i -> 128), image(64, i -> i % 64 * 4), image(32, i -> i / 32 < 9 ? 0 : 255), image(2, i -> i * 80)};
        for (int[] image : images) {
            int size = (int) Math.sqrt(image.length);
            for (float limit : new float[] {0, 0.1f, 0.3f, 0.5f, 1}) {
                for (float scale : new float[] {0.25f, 1, 1.37f, 4}) {
                    assertEquals(measureAll(image, size, size, limit, scale), AlphaCoverage.measure(image, size, size, limit, scale), 0,
                            size + " pixels, limit " + limit + ", scale " + scale);
                }
            }
        }
    }

    @Test
    @DisplayName("textures are halved until they fit, and only while they can be")
    void divisor() {
        assertEquals(1, TextureCap.divisor(16, 16, 64));
        assertEquals(1, TextureCap.divisor(64, 64, 64));
        assertEquals(8, TextureCap.divisor(512, 512, 64));
        assertEquals(2, TextureCap.divisor(128, 256, 64));
        assertEquals(1, TextureCap.divisor(125, 125, 64));
        assertEquals(2, TextureCap.divisor(250, 250, 64));
    }

    @Test
    @DisplayName("what is hidden in a hole doesn't color the smaller texture")
    void shrink() {
        int red = 0xffff0000;
        int blue = 0xff0000ff;
        int hidden = 0x0000ff00;
        int[] pixels = {
            red, red, red, hidden,
            red, red, hidden, red,
            hidden, hidden, red, blue,
            hidden, hidden, blue, red};
        assertArrayEquals(new int[] {red, 0x80ff0000, 0, 0xff800080}, TextureCap.shrink(pixels, 4, 4, 2));
    }
}
