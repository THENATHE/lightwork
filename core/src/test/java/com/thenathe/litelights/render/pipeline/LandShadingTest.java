package com.thenathe.litelights.render.pipeline;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.thenathe.litelights.config.LiteLightsOptions;
import com.thenathe.litelights.config.TestConfigFile;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

/** The row Coarser land in the dark. */
class LandShadingTest {
    private static final Path SHADERS = Path.of("src/main/resources/assets/litelights/shaders");

    @TempDir
    static Path configFolder;

    @BeforeAll
    static void useTemporaryConfig() {
        TestConfigFile.useFolder(configFolder);
    }

    @AfterEach
    void putBack() {
        LiteLightsOptions.COARSE_LAND.reset();
    }

    @Test
    void nothingIsCoarseWithTheRowOff() {
        assertTrue(LandShading.leastShown() > 0.0f, "on from the start");
        LiteLightsOptions.COARSE_LAND.set(false);
        assertEquals(0.0f, LandShading.leastShown());
    }

    /** A graphics card without the feature can't have any of it in its shaders. */
    @Test
    void theSwitchTakesAllOfItOut() throws IOException {
        String include = Files.readString(SHADERS.resolve("include/shading_rate.glsl"));
        assertTrue(include.lines().anyMatch(("#define " + LandShading.SWITCH)::equals));
        assertFalse(ReloadDefines.withDefine(include, LandShading.SWITCH, false).lines().anyMatch(("#define " + LandShading.SWITCH)::equals));

        for (String file : new String[] {"include/shading_rate_vertex.glsl", "include/shading_rate_place.glsl"}) {
            String source = Files.readString(SHADERS.resolve(file));
            assertTrue(source.indexOf("#ifdef LITE_COARSE_FACES") < source.indexOf("ShadingRateEXT"), file);
        }
    }
}
