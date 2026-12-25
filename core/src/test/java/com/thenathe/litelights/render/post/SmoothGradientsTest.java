package com.thenathe.litelights.render.post;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

/** The grain of include/smooth_gradients.glsl, over a square of the screen, rounded to 8 bits as the picture is. */
class SmoothGradientsTest {
    private static final int SIDE = 64;

    @Test
    void coloursOnAStepStayWhereTheyAre() {
        for (int value = 0; value <= 255; value++) {
            for (int pixel = 0; pixel < SIDE * SIDE; pixel++) {
                assertEquals(value, rounded(value / 255.0f, pixel % SIDE, pixel / SIDE, pixel % 3, 0.0f));
            }
        }
    }

    @Test
    void coloursBetweenStepsAreRightOnAverage() {
        for (int channel = 0; channel < 3; channel++) {
            for (float value = 0.05f; value < 4.0f; value += 0.1f) {
                double sum = 0.0;
                for (int pixel = 0; pixel < SIDE * SIDE; pixel++) {
                    int shown = rounded(value / 255.0f, pixel % SIDE, pixel / SIDE, channel, 0.5f);
                    assertTrue(Math.abs(shown - value) < 1.0f, value + " came out as " + shown);
                    sum += shown;
                }
                assertEquals(value, sum / (SIDE * SIDE), 0.03);
            }
        }
    }

    private static int rounded(float color, int x, int y, int channel, float phase) {
        float grain = fract(52.9829189f * fract((x + 0.5f) * 0.06711056f + (y + 0.5f) * 0.00583715f) + channel / 3.0f + phase) - 0.5f;
        return Math.round(Math.clamp(color + grain * SmoothGradients.STEP, 0.0f, 1.0f) * 255.0f);
    }

    private static float fract(float value) {
        return value - (float) Math.floor(value);
    }
}
