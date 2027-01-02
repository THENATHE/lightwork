package com.thenathe.lightwork.config;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.thenathe.lightwork.gui.PageModel;
import com.thenathe.lightwork.gui.RowValue;
import com.thenathe.lightwork.render.RenderSettings;
import com.thenathe.lightwork.render.RenderSettingsFeed;
import com.thenathe.lightwork.render.RenderSettingsAccess;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

/**
 * Mist wisp detail (mist-wisps-121): Per pixel by default and for every settings file saved before
 * it, on the Fog page beside Mist banks, off the page while the mist banks can't show, and saved by
 * its own id.
 */
class MistWispsOptionTest {
    @TempDir
    static Path configFolder;

    @TempDir
    Path folder;

    @BeforeAll
    static void loadOptions() {
        if (!LightworkConfig.loaded()) {
            LightworkConfig.useFile(configFolder.resolve(LightworkConfig.FILE_NAME));
        }
        LightworkConfig.init();
    }

    @AfterEach
    void putEverythingBack() {
        LightworkConfig.registry().resetAll();
    }

    @Test
    void perPixelIsTheDefaultBesideTheMistBanks() {
        assertEquals(LightworkOptions.MistWisps.PER_PIXEL, LightworkOptions.MIST_WISPS.defaultValue());
        assertEquals("fog.mist_wisps", LightworkOptions.MIST_WISPS.id());
        assertEquals(LightworkOptions.MIST_BANKS.page(), LightworkOptions.MIST_WISPS.page());
        assertEquals(LightworkOptions.MIST_BANKS.section(), LightworkOptions.MIST_WISPS.section());
        assertEquals(Cost.LOW, LightworkOptions.MIST_WISPS.costOf(LightworkOptions.MistWisps.PER_VERTEX));
    }

    @Test
    void theRowIsOnThePageOnlyWhileTheMistBanksCanShow() {
        assertTrue(onPage(), "Haze with mist banks shows it");
        LightworkOptions.MIST_BANKS.set(false);
        assertFalse(onPage(), "no mist banks, no wisps");
        LightworkOptions.MIST_BANKS.set(true);
        LightworkOptions.FOG_LOOK.set(LightworkOptions.FogLook.VANILLA);
        assertFalse(onPage(), "vanilla's fog has no mist banks");
        LightworkOptions.FOG_LOOK.set(LightworkOptions.FogLook.OFF);
        assertFalse(onPage(), "nor does no fog");
    }

    @Test
    void theChoiceReachesTheRenderSettings() {
        LightworkOptions.MIST_WISPS.set(LightworkOptions.MistWisps.PER_VERTEX);
        RenderSettingsFeed.refresh();
        assertEquals(RenderSettings.MistWisps.PER_VERTEX, RenderSettingsAccess.current().fog().mistWisps());
        LightworkOptions.MIST_WISPS.reset();
        RenderSettingsFeed.refresh();
        assertEquals(RenderSettings.MistWisps.PER_PIXEL, RenderSettingsAccess.current().fog().mistWisps());
    }

    @Test
    void aFileFromBeforeLoadsPerPixelAndAChoiceIsSavedByItsId() throws IOException {
        Path path = folder.resolve("lightwork.json");
        Files.writeString(path, """
                {
                  "schema": 3,
                  "options": {
                    "fog.look": "haze",
                    "fog.mist_banks": true,
                    "fog.density": 1.25
                  }
                }""");
        ConfigFile file = new ConfigFile(path, LightworkConfig.registry(), ConfigMigrations.standard());
        file.load();
        assertEquals(LightworkOptions.MistWisps.PER_PIXEL, LightworkOptions.MIST_WISPS.get());
        assertEquals(1.25f, LightworkOptions.FOG_DENSITY.value(), 1.0e-6f);
        assertTrue(LightworkOptions.MIST_BANKS.on());

        LightworkOptions.MIST_WISPS.set(LightworkOptions.MistWisps.PER_VERTEX);
        file.save();
        JsonObject options = JsonParser.parseString(Files.readString(path)).getAsJsonObject().getAsJsonObject("options");
        assertEquals("per_vertex", options.get("fog.mist_wisps").getAsString());
        LightworkConfig.registry().resetAll();
        file.load();
        assertEquals(LightworkOptions.MistWisps.PER_VERTEX, LightworkOptions.MIST_WISPS.get());
    }

    private static boolean onPage() {
        return PageModel.onPage(RowValue.of(LightworkOptions.MIST_WISPS));
    }
}
