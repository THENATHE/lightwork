package com.thenathe.litelights.config;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.thenathe.litelights.config.LiteLightsOptions.LightingMode;
import com.thenathe.litelights.config.LiteLightsOptions.ShadowEdges;
import java.nio.file.Path;
import java.util.List;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

/** The row Shadow blur reach. */
class ShadowBlurReachTest {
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

    /** What 2.2.1 wrote names both rows for soft edges and not this one: its shadows have to look as they did. */
    @Test
    void aFileOfThePublishedVersionKeepsItsPicture() {
        String written = """
                {"schema": 15, "options": {"lighting.mode": "lite", "shadows.edge_softening": "blur",
                 "shadows.torch_edge_softening": "blur", "shadows.refresh": "half"}}""";
        game.write(LiteLightsConfig.FILE_NAME, written).start();
        assertEquals(1.0F, LiteLightsOptions.SHADOW_BLUR_REACH.value());
        assertEquals(ShadowEdges.BLUR, LiteLightsOptions.SHADOW_EDGES.get());
        assertEquals(ShadowEdges.BLUR, LiteLightsOptions.TORCH_SHADOW_EDGES.get());

        LiteLightsOptions.SHADOW_BLUR_REACH.set(2.5F);
        game.file.save();
        TestConfigFile.assertKept(UnifiedConfig.json(written).getAsJsonObject("options"), game.options(), "2.2.1");
        game.start();
        assertEquals(2.5F, LiteLightsOptions.SHADOW_BLUR_REACH.value());
    }

    @Test
    void aValueInAFileStaysWithinTheSlider() {
        game.write(LiteLightsConfig.FILE_NAME, "{\"schema\": 15, \"options\": {\"shadows.blur_reach\": 0.0}}").start();
        assertEquals(0.25F, LiteLightsOptions.SHADOW_BLUR_REACH.value());
        game.write(LiteLightsConfig.FILE_NAME, "{\"schema\": 15, \"options\": {\"shadows.blur_reach\": 50}}").start();
        assertEquals(4.0F, LiteLightsOptions.SHADOW_BLUR_REACH.value());
    }

    @Test
    void isOnlyThereWhileSomethingIsBlurred() {
        game.start();
        LiteLightsOptions.LIGHTING_MODE.set(LightingMode.LITE);
        assertTrue(LiteLightsOptions.SHADOW_BLUR_REACH.active());
        LiteLightsOptions.SHADOW_EDGES.set(ShadowEdges.OFF);
        assertFalse(LiteLightsOptions.SHADOW_BLUR_REACH.active());
        LiteLightsOptions.TORCH_SHADOW_EDGES.set(ShadowEdges.BLUR);
        assertEquals(LightingPlan.torchShadows(OptionValues.LIVE), LiteLightsOptions.SHADOW_BLUR_REACH.active(), "it widens those of torches as well");
    }

    @Test
    void isRightUnderTheTwoRowsItBelongsTo() {
        game.start();
        List<String> rows = SettingsLayout.sections(Pages.SHADOWS, LiteLightsConfig.registry()).stream()
                .filter(section -> section.id().equals("shadows")).findFirst().orElseThrow()
                .rows().stream().map(row -> row.option().id()).toList();
        int softening = rows.indexOf("shadows.edge_softening");
        assertEquals(List.of("shadows.torch_edge_softening", "shadows.blur_reach"), rows.subList(softening + 1, softening + 3));
    }
}
