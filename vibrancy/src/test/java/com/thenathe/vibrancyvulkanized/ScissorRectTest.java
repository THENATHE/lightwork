package com.thenathe.vibrancyvulkanized;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.thenathe.vibrancyvulkanized.render.ScissorRect;
import java.util.List;
import java.util.Random;
import org.joml.Matrix4f;
import org.joml.Vector4f;
import org.jspecify.annotations.Nullable;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

class ScissorRectTest {
    // looks along -Z
    private final Matrix4f viewProjection = new Matrix4f().perspective(1.2F, 16.0F / 9, 0.05F, 500.0F);

    private final Matrix4f turned = new Matrix4f(viewProjection).rotateX(0.5F).rotateY(0.7F);

    private record Pinned(Matrix4f viewProjection, float x, float y, float z, float size, ScissorRect rect) {
    }

    private @Nullable ScissorRect around(float x, float y, float z, float size) {
        return ScissorRect.aroundCube(viewProjection, x, y, z, size, 1600, 900);
    }

    @Test
    @DisplayName("covers every point of the cube on screen")
    void coversEveryPointOnScreen() {
        Random random = new Random(2);

        for (int cube = 0; cube < 2000; cube++) {
            float x = random.nextFloat() * 60 - 30;
            float y = random.nextFloat() * 60 - 30;
            float z = -random.nextFloat() * 60;
            float size = 1 + random.nextFloat() * 15;
            ScissorRect rect = around(x, y, z, size);

            for (int i = 0; i < 20; i++) {
                Vector4f point = new Vector4f(
                        x + (random.nextFloat() * 2 - 1) * size,
                        y + (random.nextFloat() * 2 - 1) * size,
                        z + (random.nextFloat() * 2 - 1) * size,
                        1.0F).mul(viewProjection);

                if (point.w > 0.05F) {
                    float pixelX = (point.x / point.w * 0.5F + 0.5F) * 1600;
                    float pixelY = (point.y / point.w * 0.5F + 0.5F) * 900;

                    if (pixelX > 0 && pixelX < 1600 && pixelY > 0 && pixelY < 900) {
                        assertNotNull(rect);
                        assertTrue(pixelX >= rect.x() - 0.01F && pixelX <= rect.x() + rect.width() + 0.01F);
                        assertTrue(pixelY >= rect.y() - 0.01F && pixelY <= rect.y() + rect.height() + 0.01F);
                    }
                }
            }
        }
    }

    /** The rectangles of 2.0.0-alpha.1, which went through the corners one by one. A pixel more on a side is fine, less isn't. */
    @Test
    @DisplayName("is never smaller than before, and at most a pixel larger")
    void isAsLargeAsBefore() {
        List<Pinned> cases = List.of(
                new Pinned(viewProjection, 0F, 0F, -20F, 4F, new ScissorRect(635, 285, 330, 330)),
                new Pinned(viewProjection, 0F, 0F, -20F, 15F, new ScissorRect(0, 0, 1600, 900)),
                new Pinned(viewProjection, 5F, 3F, -12F, 2F, new ScissorRect(940, 496, 321, 283)),
                new Pinned(viewProjection, -7F, 4F, -18F, 6F, new ScissorRect(87, 340, 686, 560)),
                new Pinned(viewProjection, 12F, -6F, -25F, 8F, new ScissorRect(879, 0, 695, 528)),
                new Pinned(viewProjection, -30F, 0F, -40F, 10F, new ScissorRect(0, 230, 537, 440)),
                new Pinned(viewProjection, -38F, 5F, -40F, 10F, new ScissorRect(0, 340, 432, 439)),
                new Pinned(viewProjection, 0F, 14F, -20F, 6F, new ScissorRect(518, 652, 564, 248)),
                new Pinned(viewProjection, 0F, -22F, -20F, 6F, new ScissorRect(518, 0, 564, 46)),
                new Pinned(viewProjection, 0F, 0F, -300F, 15F, new ScissorRect(765, 415, 70, 70)),
                new Pinned(viewProjection, 3F, -1F, -1.5F, 1F, new ScissorRect(1326, 0, 274, 450)),
                new Pinned(viewProjection, 6F, 2F, -6.5F, 6F, new ScissorRect(800, 0, 800, 900)),
                new Pinned(viewProjection, 0F, 0F, 30F, 5F, new ScissorRect(0, 0, 1600, 900)),
                new Pinned(turned, 0F, 0F, -20F, 4F, new ScissorRect(0, 520, 481, 380)),
                new Pinned(turned, 5F, 3F, -12F, 2F, new ScissorRect(291, 867, 439, 33)),
                new Pinned(turned, 12F, -6F, -25F, 8F, new ScissorRect(289, 294, 643, 606)),
                new Pinned(turned, 0F, -22F, -20F, 6F, new ScissorRect(145, 0, 544, 389)),
                new Pinned(turned, 200F, 0F, -50F, 5F, new ScissorRect(1300, 783, 85, 54)),
                new Pinned(turned, 0F, 0F, -300F, 15F, new ScissorRect(69, 750, 184, 124)),
                new Pinned(turned, 3F, -1F, -1.5F, 1F, new ScissorRect(781, 191, 713, 619)),
                new Pinned(turned, -7F, 4F, -18F, 6F, new ScissorRect(0, 0, 1600, 900)));

        for (Pinned pinned : cases) {
            ScissorRect rect = ScissorRect.aroundCube(pinned.viewProjection, pinned.x, pinned.y, pinned.z, pinned.size, 1600, 900);
            assertNotNull(rect, pinned.toString());
            assertPixelsAdded(pinned, pinned.rect.x() - rect.x());
            assertPixelsAdded(pinned, pinned.rect.y() - rect.y());
            assertPixelsAdded(pinned, rect.x() + rect.width() - pinned.rect.x() - pinned.rect.width());
            assertPixelsAdded(pinned, rect.y() + rect.height() - pinned.rect.y() - pinned.rect.height());
        }
    }

    private static void assertPixelsAdded(Pinned pinned, int pixels) {
        assertTrue(pixels == 0 || pixels == 1, pinned + ": " + pixels);
    }

    @Test
    @DisplayName("is the whole screen when the camera is inside")
    void isTheWholeScreenWhenTheCameraIsInside() {
        assertEquals(new ScissorRect(0, 0, 1600, 900), around(0, 0, -2, 16));
    }

    @Test
    @DisplayName("is nothing off to the side")
    void isNothingOffToTheSide() {
        assertNull(around(200, 0, -50, 5));
    }

    @Test
    @DisplayName("stays on screen")
    void staysOnScreen() {
        ScissorRect rect = around(20, 0, -30, 10);
        assertNotNull(rect);
        assertTrue(rect.x() >= 0 && rect.y() >= 0 && rect.x() + rect.width() <= 1600 && rect.y() + rect.height() <= 900);
    }
}
