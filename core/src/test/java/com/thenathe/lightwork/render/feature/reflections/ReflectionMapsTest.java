package com.thenathe.lightwork.render.feature.reflections;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.Random;
import org.junit.jupiter.api.Test;

class ReflectionMapsTest {
    private static final int SKY_SIZE = 512;

    @Test
    void tilesAreAsSmallAsFitTheScreen() {
        assertEquals(8, ReflectionMaps.tileSize(854, 480));
        assertEquals(8, ReflectionMaps.tileSize(3840, 2160));
        assertEquals(8, ReflectionMaps.tileSize(4096, 3072));
        assertEquals(16, ReflectionMaps.tileSize(4097, 2160));
        assertEquals(16, ReflectionMaps.tileSize(7680, 4320));
        assertEquals(16, ReflectionMaps.tileSize(1440, 5120));
    }

    @Test
    void tilesCoverPixelsThatDoNotFillOne() {
        assertEquals(107, ReflectionMaps.tilesFor(854, 8));
        assertEquals(60, ReflectionMaps.tilesFor(480, 8));
        assertEquals(1, ReflectionMaps.tilesFor(1, 8));
    }

    @Test
    void theShadersHaveTheSameLayout() throws IOException {
        String layout = shader("layout.glsl");
        assertTrue(layout.contains("LIGHTWORK_SKY_MAP_SIZE = " + SKY_SIZE + ";"));
        assertTrue(layout.contains("LIGHTWORK_TILES_AT = ivec2(" + SKY_SIZE + ", 0);"));
        assertTrue(layout.contains("LIGHTWORK_TILES_SIZE = ivec2(" + ReflectionMaps.TILES_ACROSS + ", " + ReflectionMaps.TILES_DOWN + ");"));
        assertTrue(layout.contains("LIGHTWORK_BLOCKS_AT = ivec2(" + SKY_SIZE + ", " + ReflectionMaps.TILES_DOWN + ");"));
        assertEquals(ReflectionMaps.WIDTH, SKY_SIZE + ReflectionMaps.TILES_ACROSS);
        // the larger tiles fit under the small ones
        assertTrue(ReflectionMaps.TILES_DOWN + ReflectionMaps.tilesFor(ReflectionMaps.TILES_DOWN, 8) <= ReflectionMaps.HEIGHT);
    }

    /** lightwork_sky_map_place and lightwork_sky_map_direction of layout.glsl. */
    @Test
    void theSkyFoldsIntoItsHalfAndBack() {
        Random random = new Random(7);
        for (int i = 0; i < 2000; i++) {
            double x = random.nextGaussian();
            double y = Math.abs(random.nextGaussian());
            double z = random.nextGaussian();
            double length = Math.sqrt(x * x + y * y + z * z);
            double sum = Math.abs(x) + y + Math.abs(z);
            double placeX = 0.5 + ((x + z) / sum * 0.5 + 0.5) * (SKY_SIZE - 1);
            double placeY = 0.5 + ((x - z) / sum * 0.5 + 0.5) * (SKY_SIZE - 1);
            assertTrue(placeX >= 0.5 && placeX <= SKY_SIZE - 0.5 && placeY >= 0.5 && placeY <= SKY_SIZE - 0.5);

            double u = (placeX - 0.5) / (SKY_SIZE - 1) * 2 - 1;
            double v = (placeY - 0.5) / (SKY_SIZE - 1) * 2 - 1;
            double backX = (u + v) / 2;
            double backZ = (u - v) / 2;
            double backY = 1 - Math.abs(backX) - Math.abs(backZ);
            double backLength = Math.sqrt(backX * backX + backY * backY + backZ * backZ);
            assertEquals(x / length, backX / backLength, 1.0e-9);
            assertEquals(y / length, backY / backLength, 1.0e-9);
            assertEquals(z / length, backZ / backLength, 1.0e-9);
        }
    }

    private static String shader(String name) throws IOException {
        try (var in = ReflectionMapsTest.class.getResourceAsStream("/assets/lightwork/shaders/include/reflections/" + name)) {
            return new String(in.readAllBytes(), StandardCharsets.UTF_8);
        }
    }
}
