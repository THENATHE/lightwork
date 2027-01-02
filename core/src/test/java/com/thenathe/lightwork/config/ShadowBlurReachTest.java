package com.thenathe.lightwork.config;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.thenathe.lightwork.config.LightworkOptions.LightingMode;
import com.thenathe.lightwork.config.LightworkOptions.ShadowEdges;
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
        game.write(LightworkConfig.FILE_NAME, written).start();
        assertEquals(1.0F, LightworkOptions.SHADOW_BLUR_REACH.value());
        assertEquals(ShadowEdges.BLUR, LightworkOptions.SHADOW_EDGES.get());
        assertEquals(ShadowEdges.BLUR, LightworkOptions.TORCH_SHADOW_EDGES.get());

        LightworkOptions.SHADOW_BLUR_REACH.set(2.5F);
        game.file.save();
        TestConfigFile.assertKept(UnifiedConfig.json(written).getAsJsonObject("options"), game.options(), "2.2.1");
        game.start();
        assertEquals(2.5F, LightworkOptions.SHADOW_BLUR_REACH.value());
    }

    @Test
    void aValueInAFileStaysWithinTheSlider() {
        game.write(LightworkConfig.FILE_NAME, "{\"schema\": 15, \"options\": {\"shadows.blur_reach\": 0.0}}").start();
        assertEquals(0.25F, LightworkOptions.SHADOW_BLUR_REACH.value());
        game.write(LightworkConfig.FILE_NAME, "{\"schema\": 15, \"options\": {\"shadows.blur_reach\": 50}}").start();
        assertEquals(4.0F, LightworkOptions.SHADOW_BLUR_REACH.value());
    }

    @Test
    void isOnlyThereWhileSomethingIsBlurred() {
        game.start();
        LightworkOptions.LIGHTING_MODE.set(LightingMode.GRID);
        assertTrue(LightworkOptions.SHADOW_BLUR_REACH.active());
        LightworkOptions.SHADOW_EDGES.set(ShadowEdges.OFF);
        assertFalse(LightworkOptions.SHADOW_BLUR_REACH.active());
        LightworkOptions.TORCH_SHADOW_EDGES.set(ShadowEdges.BLUR);
        assertEquals(LightingPlan.torchShadows(OptionValues.LIVE), LightworkOptions.SHADOW_BLUR_REACH.active(), "it widens those of torches as well");
    }

    @Test
    void isRightUnderTheTwoRowsItBelongsTo() {
        game.start();
        List<String> rows = SettingsLayout.sections(Pages.SHADOWS, LightworkConfig.registry()).stream()
                .filter(section -> section.id().equals("shadows")).findFirst().orElseThrow()
                .rows().stream().map(row -> row.option().id()).toList();
        int softening = rows.indexOf("shadows.edge_softening");
        assertEquals(List.of("shadows.torch_edge_softening", "shadows.blur_reach"), rows.subList(softening + 1, softening + 3));
    }
}
