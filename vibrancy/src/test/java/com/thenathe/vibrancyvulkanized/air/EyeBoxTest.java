package com.thenathe.vibrancyvulkanized.air;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.joml.Matrix4f;
import org.junit.jupiter.api.Test;

class EyeBoxTest {
    private static final float NEAR = 0.05F;

    /** As the game does it: near and far are swapped. */
    private static Matrix4f projection(float degrees, float aspect) {
        return new Matrix4f().setPerspective((float) Math.toRadians(degrees), aspect, 1024.0F, NEAR, true);
    }

    @Test
    void reachesFromTheEyeToTheCornersOfThePicture() {
        EyeBox box = EyeBox.of(projection(90.0F, 2.0F));

        assertEquals(-NEAR, box.minZ(), 1e-5);
        assertEquals(0.0, box.maxZ(), 1e-5);
        assertEquals(-2.0F * NEAR, box.minX(), 1e-5);
        assertEquals(2.0F * NEAR, box.maxX(), 1e-5);
        assertEquals(-NEAR, box.minY(), 1e-5);
        assertEquals(NEAR, box.maxY(), 1e-5);
    }

    @Test
    void turnsWithTheCamera() {
        EyeBox box = EyeBox.of(projection(90.0F, 2.0F).rotateY((float) Math.toRadians(90.0)));

        assertEquals(2.0F * NEAR, box.maxZ(), 1e-5);
        assertEquals(-2.0F * NEAR, box.minZ(), 1e-5);
        assertEquals(NEAR, box.maxX() - box.minX(), 1e-5);
    }

    @Test
    void movesWithTheBobbingView() {
        EyeBox box = EyeBox.of(projection(70.0F, 1.78F).translate(0.04F, -0.1F, 0.0F));

        assertEquals(-0.04, (box.minX() + box.maxX()) / 2.0, 1e-5);
        assertEquals(0.1, (box.minY() + box.maxY()) / 2.0, 1e-5);
    }

    /** The game keeps a camera behind the player 0.1 blocks from walls. If that counted as inside, every lamp would come and go. */
    @Test
    void staysOutOfTheWallBesideAUsualView() {
        for (int turn = 0; turn < 360; turn += 5) {
            for (int tilt = -90; tilt <= 90; tilt += 5) {
                EyeBox box = EyeBox.of(projection(70.0F, 1.78F).rotateX((float) Math.toRadians(tilt)).rotateY((float) Math.toRadians(turn)));
                double furthest = Math.max(Math.max(box.maxX(), Math.max(box.maxY(), box.maxZ())), -Math.min(box.minX(), Math.min(box.minY(), box.minZ())));
                assertTrue(furthest < 0.1, () -> "reaches " + furthest);
            }
        }
    }

    @Test
    void anythingElseIsWide() {
        assertEquals(0.2, EyeBox.of(new Matrix4f().zero()).maxX(), 1e-5);
    }
}
