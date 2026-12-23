package com.thenathe.vibrancyvulkanized.surface;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.thenathe.vibrancyvulkanized.surface.SurfaceHeights.Shape;
import java.util.Random;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

class SurfaceHeightsTest {
    private static final int[] GRAY = {128, 128, 128};
    private static final int[] BRICK = {150, 75, 60};
    private static final int[] SHADED_BRICK = {105, 52, 42};
    private static final int[] MORTAR = {150, 140, 130};

    private interface Painter {
        int[] at(int x, int y);
    }

    private static float[] paint(int size, Painter painter) {
        var colors = new float[size * size * 3];

        for (int i = 0; i < size * size; i++) {
            int[] color = painter.at(i % size, i / size);

            for (int channel = 0; channel < 3; channel++) {
                colors[i * 3 + channel] = color[channel] / 255.0F;
            }
        }

        return colors;
    }

    private static float[] heights(float[] colors, Shape shape) {
        return SurfaceHeights.of(16, 16, colors, shape, false);
    }

    private static int[] gray(int value) {
        return new int[] {value, value, value};
    }

    private static boolean isMortar(int x, int y) {
        return y % 4 == 3 || x == (y / 4 % 2 == 0 ? 3 : 11);
    }

    /** Four rows of bricks whose lower parts are shaded darker than the mortar between them. */
    private static int[] brick(int x, int y) {
        return isMortar(x, y) ? MORTAR : y % 4 == 2 ? SHADED_BRICK : BRICK;
    }

    private static void assertFlat(float[] heights) {
        for (float height : heights) {
            assertEquals(1.0F, height);
        }
    }

    @Test
    @DisplayName("an even texture is flat")
    void evenTextureIsFlat() {
        assertFlat(heights(paint(16, (x, y) -> GRAY), Shape.AUTO));
        assertFlat(heights(paint(16, (x, y) -> gray(0)), Shape.AUTO));
        assertFlat(heights(paint(16, SurfaceHeightsTest::brick), Shape.FLAT));
    }

    @Test
    @DisplayName("grain is flat, however strong it is")
    void grainIsFlat() {
        for (int seed = 0; seed < 20; seed++) {
            var random = new Random(seed);
            assertFlat(heights(paint(16, (x, y) -> gray(70 + random.nextInt(120))), Shape.AUTO));
        }
    }

    @Test
    @DisplayName("mortar is deep and the shaded side of bricks is not")
    void mortarIsDeep() {
        float[] heights = heights(paint(16, SurfaceHeightsTest::brick), Shape.AUTO);

        for (int i = 0; i < heights.length; i++) {
            assertEquals(isMortar(i % 16, i / 16) ? 0.0F : 1.0F, heights[i], i % 16 + ", " + i / 16);
        }
    }

    @Test
    @DisplayName("a joint with a few pale texels is still one straight joint")
    void jointsHaveNoGaps() {
        float[] heights = heights(paint(16, (x, y) -> y == 7 && x != 4 ? gray(80) : GRAY), Shape.AUTO);

        for (int i = 0; i < heights.length; i++) {
            assertEquals(i / 16 == 7 ? 0.0F : 1.0F, heights[i]);
        }
    }

    @Test
    @DisplayName("a short dark dash is no joint")
    void dashIsNoJoint() {
        var random = new Random(4);
        float[] heights = heights(paint(16, (x, y) -> y == 9 && x > 3 && x < 9 ? gray(70) : gray(180 + random.nextInt(12))), Shape.AUTO);

        for (float height : heights) {
            assertTrue(height >= 0.25F, "not as deep as a joint");
        }
    }

    @Test
    @DisplayName("only the darker of two rows side by side is a joint")
    void shadedEdgeIsNoJoint() {
        float[] heights = heights(paint(16, (x, y) -> y == 7 ? gray(70) : y == 6 ? gray(100) : GRAY), Shape.AUTO);
        assertEquals(1.0F, heights[6 * 16 + 3]);
        assertEquals(0.0F, heights[7 * 16 + 3]);
    }

    @Test
    @DisplayName("grass on the side of a block is no joint")
    void wideBandIsNoJoint() {
        float[] heights = heights(paint(16, (x, y) -> y < 5 ? new int[] {90, 150, 60} : new int[] {134, 96, 67}), Shape.AUTO);
        assertEquals(1.0F, heights[2 * 16 + 5]);
    }

    @Test
    @DisplayName("bright joints are found if asked for, and by turning a texture around")
    void brightJoints() {
        float[] colors = paint(16, (x, y) -> y == 7 ? gray(200) : GRAY);
        assertEquals(1.0F, heights(colors, Shape.AUTO)[7 * 16]);
        assertEquals(0.0F, heights(colors, Shape.LIGHT_JOINTS)[7 * 16]);
        assertEquals(0.0F, SurfaceHeights.of(16, 16, colors, Shape.AUTO, true)[7 * 16]);
    }

    @Test
    @DisplayName("spots of another colour stick out")
    void spotsStickOut() {
        float[] heights = heights(paint(16, (x, y) -> x / 3 == 2 && y / 3 == 2 ? new int[] {40, 220, 210} : GRAY), Shape.SPOTS);
        assertEquals(1.0F, heights[7 * 16 + 7]);
        assertTrue(heights[0] < 1.0F);
    }

    @Test
    @DisplayName("textures with holes are flat")
    void holesAreFlat() {
        float[] colors = paint(16, SurfaceHeightsTest::brick);
        colors[30] = Float.NaN;
        assertFlat(heights(colors, Shape.AUTO));
    }

    @Test
    @DisplayName("bricks are the same in a finer texture")
    void finerTexture() {
        float[] coarse = heights(paint(16, SurfaceHeightsTest::brick), Shape.AUTO);
        float[] fine = SurfaceHeights.of(64, 64, paint(64, (x, y) -> brick(x / 4, y / 4)), Shape.AUTO, false);

        for (int i = 0; i < fine.length; i++) {
            assertEquals(coarse[i / 64 / 4 * 16 + i % 64 / 4], fine[i]);
        }
    }

    @Test
    @DisplayName("heights are from 0 to 1 and the same every time, for any texture of any size")
    void heightsAreInRange() {
        for (int seed = 0; seed < 60; seed++) {
            var random = new Random(seed);
            int width = 1 + random.nextInt(40);
            int height = 1 + random.nextInt(40);
            var colors = new float[width * height * 3];
            float smooth = random.nextFloat();

            for (int i = 0; i < colors.length; i++) {
                colors[i] = i < 3 || random.nextFloat() > smooth ? random.nextFloat() : colors[i - 3];
            }

            for (Shape shape : Shape.values()) {
                float[] heights = SurfaceHeights.of(width, height, colors, shape, seed % 2 == 0);

                for (float value : heights) {
                    assertTrue(value >= 0.0F && value <= 1.0F, shape + " " + value);
                }

                assertArrayEquals(heights, SurfaceHeights.of(width, height, colors.clone(), shape, seed % 2 == 0));
            }
        }
    }
}
