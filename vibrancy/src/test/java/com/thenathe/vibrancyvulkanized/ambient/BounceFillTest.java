package com.thenathe.vibrancyvulkanized.ambient;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.regex.Pattern;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/** The same sum as bounceFill in bounce_fill.glsl, with the number from there. */
class BounceFillTest {
    private double mostFilled;
    private double shadeWarms;

    @BeforeEach
    void readShader() throws IOException {
        String shader = Files.readString(Path.of("src/main/resources/assets/vibrancy/shaders/include/bounce_fill.glsl"));
        mostFilled = number(shader, "MOST_FILLED");
        shadeWarms = number(shader, "SHADE_WARMS");
        assertTrue(shader.contains("mix(1.0, MOST_FILLED, shade)"), "this test has to follow the shader");
        assertTrue(shader.contains("most * (1.0 - exp(-brightest / most))"), "this test has to follow the shader");
        assertTrue(shader.contains("1.0 - exp(-SHADE_WARMS * max(bounced.r, max(bounced.g, bounced.b)))"), "this test has to follow the shader");
    }

    private static double number(String shader, String name) {
        var number = Pattern.compile("const float " + name + " = ([0-9.]+);").matcher(shader);
        assertTrue(number.find(), name);
        return Double.parseDouble(number.group(1));
    }

    @Test
    @DisplayName("shade keeps its cool tint where nothing bounces, and loses more of it the more does")
    void shadeWarmsWithTheLightInIt() {
        double before = -1;
        for (double bounced = 0; bounced <= 2; bounced += 0.05) {
            double neutral = 1 - Math.exp(-shadeWarms * bounced);
            assertTrue(neutral > before && neutral < 1, "at " + bounced);
            before = neutral;
        }
        assertEquals(0, 1 - Math.exp(-shadeWarms * 0), 0.0);
        assertTrue(1 - Math.exp(-shadeWarms * 0.02) < 0.1, "a little light from afar leaves the shade cool");
    }

    @Test
    @DisplayName("particles are filled as far as blocks are")
    void sameNumberForParticles() {
        assertEquals(mostFilled, AmbientSampler.MOST_FILLED, 1e-6);
    }

    private double withBounce(double light, double bounced) {
        return withBounce(light, bounced, 1);
    }

    private double withBounce(double light, double bounced, double shade) {
        double most = 1 + (mostFilled - 1) * shade;
        return light + most * (1 - Math.exp(-bounced / most)) * Math.max(1 - light * shade, 0);
    }

    @Test
    @DisplayName("a shadow stays darker than what is beside it, however much light bounces into it")
    void shadowsStayDarker() {
        for (double bounced = 0; bounced <= 20; bounced += 0.25) {
            for (double lit = 0.1; lit <= 1; lit += 0.05) {
                double inShadow = withBounce(lit * 0.54, bounced);
                assertTrue(inShadow < withBounce(lit, bounced), lit + " with " + bounced);
                assertTrue(inShadow < 1);
            }
        }
    }

    @Test
    @DisplayName("a wall that looks away from the sun gets some as well, and stays darker than one in the sun")
    void wallsInTheShadeAreFilled() {
        // what LiteLights leaves such a wall, and how much the game darkens sides to the east and west
        double light = 0.75;
        double shade = 0.6;
        double before = light * shade;
        double after = withBounce(light, 20, shade) * shade;
        assertTrue(after > before * 1.3, "from " + before + " to " + after);
        assertTrue(after < 1);
    }

    @Test
    @DisplayName("little light is added as it is")
    void littleLightIsKept() {
        assertEquals(0.05, withBounce(0, 0.05), 0.003);
    }
}
