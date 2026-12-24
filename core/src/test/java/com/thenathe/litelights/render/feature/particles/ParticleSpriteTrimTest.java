package com.thenathe.litelights.render.feature.particles;

import java.awt.image.BufferedImage;
import java.io.IOException;
import java.nio.file.Path;
import javax.imageio.ImageIO;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** Soft billboards are trimmed to their sprite's content, in whole texels, and never cut into it. */
class ParticleSpriteTrimTest {
    private static final Path FOLDER = Path.of("src/main/resources/assets/litelights/textures/particle");

    @Test
    void aSpriteThatFillsItsSquareStaysWhole() {
        int[] full = new int[16];
        java.util.Arrays.fill(full, 0xFF000000);
        assertArrayEquals(new float[] {1.0f, 1.0f, 0.0f, 0.0f}, ParticleSprites.trimToContent(full, 4, 4));
        assertArrayEquals(new float[] {1.0f, 1.0f, 0.0f, 0.0f}, ParticleSprites.trimToContent(new int[16], 4, 4), "a clear sprite isn't trimmed away");
    }

    @Test
    void theTrimHoldsJustTheContentWhereverItLies() {
        // 8 x 8, content from x 3 to 4 and y 1 to 5: two texels wide in the middle, five high and half a texel up.
        int[] argb = new int[64];
        for (int y = 1; y <= 5; y++) {
            for (int x = 3; x <= 4; x++) {
                argb[y * 8 + x] = 0x10FFFFFF;
            }
        }
        assertArrayEquals(new float[] {0.25f, 0.625f, 0.0f, 0.125f}, ParticleSprites.trimToContent(argb, 8, 8));
    }

    @Test
    void onlySoftBillboardsAreTrimmed() {
        assertTrue(ParticleSprites.trimmed(ParticleKind.SNOW));
        assertTrue(!ParticleSprites.trimmed(ParticleKind.SANDSTORM_GRAIN), "streaks keep their shape");
        assertTrue(!ParticleSprites.trimmed(ParticleKind.FIREFLY));
        assertTrue(!ParticleSprites.trimmed(ParticleKind.RAIN_RIPPLE));
    }

    @Test
    void theSnowflakesAreNeverCutInto() throws IOException {
        for (String name : new String[] {"snow_v_0", "snow_v_1", "snow_v_2", "snow_v_3", "snow_hd_0", "snow_hd_1", "snow_hd_2", "snow_hd_3"}) {
            BufferedImage image = ImageIO.read(FOLDER.resolve(name + ".png").toFile());
            int width = image.getWidth();
            int height = image.getHeight();
            int[] argb = image.getRGB(0, 0, width, height, null, 0, width);
            float[] trim = ParticleSprites.trimToContent(argb, width, height);
            // Nothing visible falls outside the trimmed rectangle.
            float left = width * (1.0f + trim[2] - trim[0]) / 2.0f;
            float right = width * (1.0f + trim[2] + trim[0]) / 2.0f;
            float top = height * (1.0f - trim[3] - trim[1]) / 2.0f;
            float bottom = height * (1.0f - trim[3] + trim[1]) / 2.0f;
            for (int y = 0; y < height; y++) {
                for (int x = 0; x < width; x++) {
                    boolean inside = x + 0.5f > left && x + 0.5f < right && y + 0.5f > top && y + 0.5f < bottom;
                    if (!inside) {
                        assertEquals(0, argb[y * width + x] >>> 24, name + " has a visible texel at " + x + "," + y + " outside the trim");
                    }
                }
            }
        }
    }
}
