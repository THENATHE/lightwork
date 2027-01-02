package com.thenathe.lightwork.config;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.thenathe.lightwork.config.LightworkOptions.SunbeamQuality;
import com.thenathe.lightwork.config.LightworkOptions.SunbeamRate;
import java.nio.file.Path;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

/** The row Sunbeam updates. */
class SunbeamRateTest {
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
        LightworkOptions.SUNBEAMS.reset();
        LightworkOptions.UNDERWATER_SUNBEAMS.reset();
        LightworkOptions.SUNBEAM_QUALITY.reset();
    }

    @Test
    void startsAtSixtyASecond() {
        assertEquals(SunbeamRate.RATE_60, LightworkOptions.SUNBEAM_RATE.defaultValue());
        assertEquals(60, SunbeamRate.RATE_60.perSecond());
    }

    @Test
    void holdsForEveryQualityWhileThereAreSunbeams() {
        for (SunbeamQuality quality : SunbeamQuality.values()) {
            LightworkOptions.SUNBEAM_QUALITY.set(quality);
            assertTrue(LightworkOptions.SUNBEAM_RATE.active(), quality::toString);
        }
        LightworkOptions.SUNBEAMS.set(false);
        assertTrue(LightworkOptions.SUNBEAM_RATE.active(), "those under water are left");
        LightworkOptions.UNDERWATER_SUNBEAMS.set(false);
        assertFalse(LightworkOptions.SUNBEAM_RATE.active());
    }
}
