package com.thenathe.litelights.config;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.thenathe.litelights.config.LiteLightsOptions.LightingMode;
import com.thenathe.litelights.config.LiteLightsOptions.SunbeamQuality;
import java.nio.file.Path;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

/** When the frames the ray traced sunbeams are spread over can be set. */
class SunbeamFramesTest {
    @TempDir
    static Path folder;

    @BeforeAll
    static void loadOptions() {
        if (!LiteLightsConfig.loaded()) {
            LiteLightsConfig.useFile(folder.resolve(LiteLightsConfig.FILE_NAME));
        }
        LiteLightsConfig.init();
    }

    @AfterEach
    void putBack() {
        LiteLightsOptions.SUNBEAM_FRAMES.reset();
        LiteLightsOptions.SUNBEAM_QUALITY.reset();
        LiteLightsOptions.LIGHTING_MODE.reset();
        LiteLightsOptions.SUNBEAMS.reset();
        Feature.of(LightOptions.RAY_TRACING_FEATURE).stateFrom(null);
        RequiredMod.pretend(null);
    }

    @Test
    void goesFromEveryFrameToTenAndStartsAtTwo() {
        assertEquals(2, LiteLightsOptions.SUNBEAM_FRAMES.defaultValue());
        LiteLightsOptions.SUNBEAM_FRAMES.set(0);
        assertEquals(1, LiteLightsOptions.SUNBEAM_FRAMES.value());
        LiteLightsOptions.SUNBEAM_FRAMES.set(11);
        assertEquals(10, LiteLightsOptions.SUNBEAM_FRAMES.value());
    }

    @Test
    void onlyMattersForRayTracedSunbeams() {
        LiteLightsOptions.LIGHTING_MODE.set(LightingMode.RAY_TRACED);
        LiteLightsOptions.SUNBEAM_QUALITY.set(SunbeamQuality.ULTRA);
        assertFalse(LiteLightsOptions.SUNBEAM_FRAMES.active(), "Ultra has a switch of its own");
        LiteLightsOptions.SUNBEAM_QUALITY.set(SunbeamQuality.RAY_TRACED);
        assertTrue(LiteLightsOptions.SUNBEAM_FRAMES.active());
        LiteLightsOptions.SUNBEAMS.set(false);
        assertFalse(LiteLightsOptions.SUNBEAM_FRAMES.active(), "no sunbeams");
        LiteLightsOptions.SUNBEAMS.set(true);
        LiteLightsOptions.LIGHTING_MODE.set(LightingMode.REALTIME);
        assertFalse(LiteLightsOptions.SUNBEAM_FRAMES.active(), "drawn as Ultra");
    }

    @Test
    void saysWhyWhereRaysCannotBeSent() {
        LiteLightsOptions.LIGHTING_MODE.set(LightingMode.RAY_TRACED);
        LiteLightsOptions.SUNBEAM_QUALITY.set(SunbeamQuality.RAY_TRACED);
        RowState.Unavailable missing = new RowState.Unavailable("no ray tracing");
        RequiredMod.pretend(id -> true);
        assertTrue(LiteLightsOptions.SUNBEAM_FRAMES.editable());
        Feature.of(LightOptions.RAY_TRACING_FEATURE).stateFrom(() -> missing);
        assertEquals(missing, LiteLightsOptions.SUNBEAM_FRAMES.state());
        assertFalse(LiteLightsOptions.SUNBEAM_FRAMES.editable());
    }
}
