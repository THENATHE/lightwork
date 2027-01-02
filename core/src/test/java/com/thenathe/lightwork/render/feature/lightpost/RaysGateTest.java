package com.thenathe.lightwork.render.feature.lightpost;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.thenathe.lightwork.render.BlendMath;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/** The sums of light_post/rays_gate.glsl, with the numbers from there. */
class RaysGateTest {
    private float[] land;
    private float[] sky;

    @BeforeEach
    void readShader() throws IOException {
        try (var file = RaysGateTest.class.getResourceAsStream("/assets/lightwork/shaders/include/light_post/rays_gate.glsl")) {
            assertNotNull(file);
            String shader = new String(file.readAllBytes(), StandardCharsets.UTF_8);
            land = gate(shader, "LIGHTWORK_RAYS_GATE");
            sky = gate(shader, "LIGHTWORK_RAYS_SKY_GATE");
            assertTrue(shader.contains("return LIGHTWORK_RAYS_GATE.x * looked + slope * (shaded - LIGHTWORK_RAYS_SKY_GATE.x * looked);"), "this test has to follow the shader");
        }
    }

    private static float[] gate(String shader, String name) {
        Matcher numbers = Pattern.compile("const vec2 " + name + " = vec2\\(([0-9.]+), ([0-9.]+)\\);").matcher(shader);
        assertTrue(numbers.find(), name);
        return new float[] {Float.parseFloat(numbers.group(1)), Float.parseFloat(numbers.group(2))};
    }

    private float keptBeforeSky(float shaded, float looked) {
        float slope = (land[1] - land[0]) / (sky[1] - sky[0]);
        return land[0] * looked + slope * (shaded - sky[0] * looked);
    }

    @Test
    @DisplayName("the gate for land opens for what is kept of a line into the sky as the sky's own gate does")
    void landsGateOpensAsTheSkys() {
        for (float looked : new float[] {3.0f, 120.0f}) {
            for (float share = 0.0f; share <= 1.0f; share += 0.02f) {
                float kept = keptBeforeSky(share * looked, looked) / looked;
                assertEquals(BlendMath.smoothstep(sky[0], sky[1], share), BlendMath.smoothstep(land[0], land[1], kept), 1.0e-4f, "shaded " + share);
            }
        }
    }

    @Test
    @DisplayName("averaged lines into the sky are as the line of their averages, so the dither can still be taken out")
    void linesCanBeAveraged() {
        float average = (keptBeforeSky(10.0f, 90.0f) + keptBeforeSky(70.0f, 130.0f)) / 2.0f;
        assertEquals(keptBeforeSky(40.0f, 110.0f), average, 1.0e-4f);
    }

    @Test
    @DisplayName("a sky that nothing shades has no beams, and no view line shows much more of them than in front of land")
    void openSkyStaysClear() {
        assertEquals(0.0f, BlendMath.smoothstep(land[0], land[1], keptBeforeSky(0.0f, 100.0f) / 100.0f));
        for (float share = 0.0f; share <= 1.0f; share += 0.02f) {
            float before = BlendMath.smoothstep(land[0], land[1], share);
            assertTrue(BlendMath.smoothstep(sky[0], sky[1], share) <= before + 0.1f, "shaded " + share);
        }
    }

    @Test
    @DisplayName("where most of a line into the sky is shaded its beams are well over half as strong as before land")
    void beamsStayVisible() {
        assertTrue(BlendMath.smoothstep(sky[0], sky[1], 0.55f) >= 0.6f);
    }

    @Test
    @DisplayName("the beams come in at most half as fast before the sky as before land")
    void beamsComeInSlowly() {
        assertTrue(sky[1] - sky[0] >= 2.0f * (land[1] - land[0]));
    }
}
