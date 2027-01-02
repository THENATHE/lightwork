package com.thenathe.lightwork.render.feature.lightpost;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.thenathe.lightwork.render.BlendMath;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.IntStream;
import org.joml.Vector4f;
import org.junit.jupiter.api.Test;

/** The sunbeam march's slice cap and the strength below which the beams aren't drawn (perf-sunbeams-120). */
class LightRaysLimitsTest {
    private static final Path MARCH = Path.of("src/main/resources/assets/lightwork/shaders/post/light_rays.fsh");

    @Test
    void marchCapSitsAboveTheMostSlicesAnyQualitySends() throws IOException {
        Matcher cap = Pattern.compile("const int LIGHTWORK_RAYS_MAX_SLICES = (\\d+);").matcher(Files.readString(MARCH));
        assertTrue(cap.find(), "LIGHTWORK_RAYS_MAX_SLICES not found");
        int most = IntStream.of(LightRaysPass.AIR_SLICES, LightRaysPass.WATER_SLICES, LightRaysPass.FINE_AIR_SLICES,
            LightRaysPass.FINE_WATER_SLICES).max().orElseThrow();
        assertTrue(Integer.parseInt(cap.group(1)) >= most * 3 / 2, "cap " + cap.group(1) + " too close to " + most);
    }

    @Test
    void ultraSlicesPairUpForTheInterleavedWalk() {
        // Under a temporal pass Ultra takes one of each pair of slices (sunbeams-ultra-121): an odd
        // count would leave the last slice in half the pixels only.
        assertTrue(LightRaysPass.FINE_AIR_SLICES % 2 == 0 && LightRaysPass.FINE_WATER_SLICES % 2 == 0);
    }

    @Test
    void clearDayBeamsAreFarAboveTheSkip() {
        // Noon, default strength, the default reach of 256 blocks: LightRaysPass.setUp's values.
        float brightest = LightRaysPass.brightestPossible(new Vector4f(13, 1.5f, 1.48f, 243.2f), new Vector4f(0.006f * 0.45f, 0, 0, 0.65f),
            new Vector4f(1, 0, 0, 0.05f), new Vector4f(1, 1, 1, 0), false, 1.0f);
        assertTrue(brightest > 100 * LightRaysPass.LEAST_VISIBLE, "brightest " + brightest);
    }

    @Test
    void beamsDeepIntoAStormAreSkipped() {
        // Two minutes into thunder: the beams' easing (8 s time constant) leaves e^-15 of them.
        float strength = (float) Math.exp(-15.0);
        float brightest = LightRaysPass.brightestPossible(new Vector4f(13, 1.5f, 1.48f, 243.2f), new Vector4f(0.006f * strength, 0, 0, 0.65f),
            new Vector4f(1, 0, 0, 0.05f), new Vector4f(1, 1, 1, 0), false, 1.0f);
        assertTrue(brightest < LightRaysPass.LEAST_VISIBLE, "brightest " + brightest);
    }

    @Test
    void theBoundCoversTheScatteringOfTheShader() {
        // The phase function of light_rays.fsh, for every view line up to the one nearest to the sun.
        float g = 0.65f;
        for (int nearest = 0; nearest <= 200; nearest++) {
            float bound = scatteringBound(g, -1.0f + nearest / 100.0f);
            for (int step = 0; step <= nearest; step++) {
                float cosine = -1.0f + step / 100.0f;
                float denominator = 1.0f + g * g - 2.0f * g * cosine;
                float phase = (1.0f - g * g) / (12.566f * denominator * (float) Math.sqrt(denominator));
                float scatter = phase + (0.08f - phase) * 0.05f;
                assertTrue(scatter <= bound * 1.0001f, "scatter " + scatter + " at " + cosine + " over " + bound);
            }
        }
    }

    private static float scatteringBound(float asymmetry, float nearest) {
        Vector4f one = new Vector4f(1, 1, 1, 0);
        float whole = LightRaysPass.brightestPossible(new Vector4f(1, 1, 1, 1), new Vector4f(1, 0, 0, 0), new Vector4f(1, 0, 0, 1), one, false, 1.0f);
        float bound = LightRaysPass.brightestPossible(new Vector4f(1, 1, 1, 1), new Vector4f(1, 0, 0, asymmetry), new Vector4f(1, 0, 0, 0.05f), one,
            false, nearest);
        // all else the same, the first with 0.08 whichever way the line goes
        return bound / whole * 0.08f;
    }

    @Test
    void theBoundCoversWhatAViewLineShowsOfItsBeams() {
        // The fade toward the slices' reach and the shade gate, for any share of the line that is lit.
        double reach = 0.0;
        for (int step = 0; step < 1000; step++) {
            reach += 1.0 - BlendMath.smoothstep(0.4f, 1.0f, (step + 0.5f) / 1000.0f);
        }
        double most = 0.0;
        for (int lit = 0; lit <= 100; lit++) {
            most = Math.max(most, lit / 100.0 * BlendMath.smoothstep(0.15f, 0.55f, 1.0f - lit / 100.0f));
        }
        double shown = reach / 1000.0 * most;
        assertTrue(shown <= LightRaysPass.AIR_SHOWN, "shown " + shown);
    }

    @Test
    void slicesGoWithTheWeather() {
        assertEquals(6.0f, LightRaysPass.slicesIn(1.0f, 6));
        assertEquals(3.0f, LightRaysPass.slicesIn(0.15f, 20), 1.0e-5f);
        assertEquals(1.0f, LightRaysPass.slicesIn(0.0f, 6));
    }

    @Test
    void aPartOfASliceEndsWhereTheWayDoes() {
        // light_rays.fsh: with 2.25 slices the third is the last quarter of one, and with 2 it is gone.
        Vector4f slices = new Vector4f();
        LightRaysPass.spreadSlices(slices, 2.25f, 240.0f);
        assertEquals(3.0f, slices.x);
        assertEquals(240.0f, slices.y * Math.pow(slices.z, 2.25), 0.1f);
    }
}
