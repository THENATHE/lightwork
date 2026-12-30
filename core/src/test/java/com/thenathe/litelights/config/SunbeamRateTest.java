package com.thenathe.litelights.config;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.thenathe.litelights.config.LiteLightsOptions.SunbeamQuality;
import com.thenathe.litelights.config.LiteLightsOptions.SunbeamRate;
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
        if (!LiteLightsConfig.loaded()) {
            LiteLightsConfig.useFile(folder.resolve(LiteLightsConfig.FILE_NAME));
        }
        LiteLightsConfig.init();
    }

    @AfterEach
    void putBack() {
        LiteLightsOptions.SUNBEAMS.reset();
        LiteLightsOptions.UNDERWATER_SUNBEAMS.reset();
        LiteLightsOptions.SUNBEAM_QUALITY.reset();
    }

    @Test
    void startsAtSixtyASecond() {
        assertEquals(SunbeamRate.RATE_60, LiteLightsOptions.SUNBEAM_RATE.defaultValue());
        assertEquals(60, SunbeamRate.RATE_60.perSecond());
    }

    @Test
    void holdsForEveryQualityWhileThereAreSunbeams() {
        for (SunbeamQuality quality : SunbeamQuality.values()) {
            LiteLightsOptions.SUNBEAM_QUALITY.set(quality);
            assertTrue(LiteLightsOptions.SUNBEAM_RATE.active(), quality::toString);
        }
        LiteLightsOptions.SUNBEAMS.set(false);
        assertTrue(LiteLightsOptions.SUNBEAM_RATE.active(), "those under water are left");
        LiteLightsOptions.UNDERWATER_SUNBEAMS.set(false);
        assertFalse(LiteLightsOptions.SUNBEAM_RATE.active());
    }
}
