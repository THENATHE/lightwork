package com.thenathe.lightwork.config;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.thenathe.lightwork.config.LightworkOptions.LightingMode;
import com.thenathe.lightwork.config.LightworkOptions.SunbeamQuality;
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
        if (!LightworkConfig.loaded()) {
            LightworkConfig.useFile(folder.resolve(LightworkConfig.FILE_NAME));
        }
        LightworkConfig.init();
    }

    @AfterEach
    void putBack() {
        LightworkOptions.SUNBEAM_FRAMES.reset();
        LightworkOptions.SUNBEAM_QUALITY.reset();
        LightworkOptions.LIGHTING_MODE.reset();
        LightworkOptions.SUNBEAMS.reset();
        Feature.of(LightOptions.RAY_TRACING_FEATURE).stateFrom(null);
        RequiredMod.pretend(null);
    }

    @Test
    void goesFromEveryFrameToTenAndStartsAtTwo() {
        assertEquals(2, LightworkOptions.SUNBEAM_FRAMES.defaultValue());
        LightworkOptions.SUNBEAM_FRAMES.set(0);
        assertEquals(1, LightworkOptions.SUNBEAM_FRAMES.value());
        LightworkOptions.SUNBEAM_FRAMES.set(11);
        assertEquals(10, LightworkOptions.SUNBEAM_FRAMES.value());
    }

    @Test
    void onlyMattersForRayTracedSunbeams() {
        LightworkOptions.LIGHTING_MODE.set(LightingMode.RAY_TRACED);
        LightworkOptions.SUNBEAM_QUALITY.set(SunbeamQuality.ULTRA);
        assertFalse(LightworkOptions.SUNBEAM_FRAMES.active(), "Ultra has a switch of its own");
        LightworkOptions.SUNBEAM_QUALITY.set(SunbeamQuality.RAY_TRACED);
        assertTrue(LightworkOptions.SUNBEAM_FRAMES.active());
        LightworkOptions.SUNBEAMS.set(false);
        assertFalse(LightworkOptions.SUNBEAM_FRAMES.active(), "no sunbeams");
        LightworkOptions.SUNBEAMS.set(true);
        LightworkOptions.LIGHTING_MODE.set(LightingMode.REALTIME);
        assertFalse(LightworkOptions.SUNBEAM_FRAMES.active(), "drawn as Ultra");
    }

    @Test
    void saysWhyWhereRaysCannotBeSent() {
        LightworkOptions.LIGHTING_MODE.set(LightingMode.RAY_TRACED);
        LightworkOptions.SUNBEAM_QUALITY.set(SunbeamQuality.RAY_TRACED);
        RowState.Unavailable missing = new RowState.Unavailable("no ray tracing");
        RequiredMod.pretend(id -> true);
        assertTrue(LightworkOptions.SUNBEAM_FRAMES.editable());
        Feature.of(LightOptions.RAY_TRACING_FEATURE).stateFrom(() -> missing);
        assertEquals(missing, LightworkOptions.SUNBEAM_FRAMES.state());
        assertFalse(LightworkOptions.SUNBEAM_FRAMES.editable());
    }
}
