package com.thenathe.litelights.config;

import static org.junit.jupiter.api.Assertions.assertEquals;

import com.thenathe.litelights.config.LiteLightsOptions.ShadowDetail;
import java.nio.file.Path;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

/** Shadow detail starts at Automatic for new players only: everyone else keeps the map they had. */
class ShadowDetailMigrationTest {
    @TempDir
    static Path configFolder;

    @TempDir
    Path folder;

    private UnifiedConfig game;

    @BeforeEach
    void loadOptions() {
        UnifiedConfig.loadOptions(configFolder);
        game = new UnifiedConfig(folder);
    }

    @AfterEach
    void putBack() {
        UnifiedConfig.putBack();
    }

    @Test
    void aNewPlayerHasAutomatic() {
        game.start();
        assertEquals(ShadowDetail.PIXEL_ACCURATE, LiteLightsOptions.SHADOW_DETAIL.get());
    }

    @Test
    void anIntegratedGraphicsCardStaysAtSharpest() {
        game.start(true);
        assertEquals(ShadowDetail.SHARPEST, LiteLightsOptions.SHADOW_DETAIL.get());
    }

    @Test
    void aFileThatNeverSaidKeepsSharpest() {
        for (boolean slowDevice : new boolean[] {false, true}) {
            game.write(LiteLightsConfig.FILE_NAME, "{\"schema\": 11, \"options\": {\"fog.density\": 1.5}}").start(slowDevice);
            assertEquals(ShadowDetail.SHARPEST, LiteLightsOptions.SHADOW_DETAIL.get());
            assertEquals(1.5F, LiteLightsOptions.FOG_DENSITY.value());
        }
    }

    @Test
    void aChosenSizeStays() {
        for (ShadowDetail detail : ShadowDetail.values()) {
            game.write(LiteLightsConfig.FILE_NAME, "{\"schema\": 11, \"options\": {\"shadows.detail\": \"" + EnumOption.storedName(detail) + "\"}}")
                    .start();
            assertEquals(detail, LiteLightsOptions.SHADOW_DETAIL.get());
        }
    }

    @Test
    void aPlayerOfLiteLightsKeepsSharpest() {
        game.liteLightsOptions("\"fog.density\": 1.5").start();
        assertEquals(ShadowDetail.SHARPEST, LiteLightsOptions.SHADOW_DETAIL.get());
        game.start();
        assertEquals(ShadowDetail.SHARPEST, LiteLightsOptions.SHADOW_DETAIL.get());
    }
}
