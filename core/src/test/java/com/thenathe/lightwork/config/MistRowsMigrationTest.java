package com.thenathe.lightwork.config;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.thenathe.lightwork.config.LightworkOptions.StormClouds;
import com.thenathe.lightwork.config.LightworkOptions.StormType;
import com.thenathe.lightwork.render.RenderSettings;
import com.thenathe.lightwork.render.RenderSettingsAccess;
import com.thenathe.lightwork.render.RenderSettingsFeed;
import com.thenathe.lightwork.render.feature.particles.HazeField;
import com.thenathe.lightwork.render.modules.ModuleRows;
import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

/**
 * 1.3.7's mist step: the 3D puffs, the Classic billboards and Mist style went, and Sand drifts, End
 * mist and Nether ash haze were split from the rows they were part of. Each new row starts from
 * that row's saved value, and a file whose Mist style was 3D puffs or Classic loads into the Mist
 * field with every other value kept.
 */
class MistRowsMigrationTest {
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
        ModuleRows.declareFarTerrain();
    }

    private static JsonObject migrated(String options) {
        JsonObject root = JsonParser.parseString("{\"schema\": 6, \"options\": {" + options + "}}").getAsJsonObject();
        assertEquals(ConfigMigrations.CURRENT_SCHEMA, ConfigMigrations.standard().migrate(root, 6));
        return root.getAsJsonObject("options");
    }

    private static RenderSettings liveSettings() {
        RenderSettingsFeed.refresh();
        return RenderSettingsAccess.current();
    }

    /** The file 1.3.6 saves with every row at its default, with the given changes. */
    private static String file136(String... changes) throws IOException {
        String written;
        try (InputStream stream = MistRowsMigrationTest.class.getResourceAsStream("/config/litelights-1.3.6.json")) {
            written = new String(stream.readAllBytes(), StandardCharsets.UTF_8);
        }
        for (int i = 0; i < changes.length; i += 2) {
            assertTrue(written.contains(changes[i]), changes[i] + " is in the 1.3.6 file");
            written = written.replace(changes[i], changes[i + 1]);
        }
        return written;
    }

    @Test
    void eachNewRowStartsFromTheRowItWasSplitFrom() {
        JsonObject off = migrated("\"weather.drifting_sand\": false, \"dimensions.end.motes\": false, "
            + "\"particles.dust_below_ground\": \"off\"");
        assertFalse(off.get("weather.sand_drifts").getAsBoolean());
        assertFalse(off.get("dimensions.end.mist").getAsBoolean());
        assertFalse(off.get("dimensions.nether.ash_haze").getAsBoolean());
        assertFalse(off.get("weather.drifting_sand").getAsBoolean(), "the old rows keep their values");
        assertFalse(off.get("dimensions.end.motes").getAsBoolean());

        JsonObject on = migrated("\"weather.drifting_sand\": true, \"dimensions.end.motes\": true, "
            + "\"particles.dust_below_ground\": \"spotless\"");
        assertTrue(on.get("weather.sand_drifts").getAsBoolean());
        assertTrue(on.get("dimensions.end.mist").getAsBoolean());
        assertTrue(on.get("dimensions.nether.ash_haze").getAsBoolean(), "any amount of dust below ground kept some ash haze");
    }

    @Test
    void aRowAlreadyThereOrAnUnreadableValueIsLeftAlone() {
        JsonObject kept = migrated("\"weather.drifting_sand\": false, \"weather.sand_drifts\": true, "
            + "\"particles.dust_below_ground\": \"off\", \"dimensions.nether.ash_haze\": true");
        assertTrue(kept.get("weather.sand_drifts").getAsBoolean());
        assertTrue(kept.get("dimensions.nether.ash_haze").getAsBoolean());

        JsonObject unreadable = migrated("\"weather.drifting_sand\": \"maybe\", \"dimensions.end.motes\": 3, "
            + "\"particles.dust_below_ground\": false");
        assertFalse(unreadable.has("weather.sand_drifts"));
        assertFalse(unreadable.has("dimensions.end.mist"));
        assertFalse(unreadable.has("dimensions.nether.ash_haze"));
        assertFalse(migrated("\"particles.pollen\": true").has("weather.sand_drifts"), "nothing saved, nothing to do");
    }

    @Test
    void anOlderFileRunsEveryStepUpToTheMist() {
        // 1.2.3's Dust specks Off becomes Below ground Off, and that the ash haze.
        JsonObject root = JsonParser.parseString("{\"schema\": 4, \"options\": {\"particles.dust\": false}}").getAsJsonObject();
        assertEquals(ConfigMigrations.CURRENT_SCHEMA, ConfigMigrations.standard().migrate(root, 4));
        assertFalse(root.getAsJsonObject("options").get("dimensions.nether.ash_haze").getAsBoolean());
    }

    @Test
    void everyOldMistStyleLoadsIntoTheMistFieldWithItsSettings() throws IOException {
        Path path = folder.resolve("lightwork.json");
        OptionRegistry registry = LightworkConfig.registry();
        try {
            for (String style : new String[] {"puffs", "billboards", "field"}) {
                Files.deleteIfExists(folder.resolve("lightwork.json.schema6.bak"));
                String written = file136("\"weather.mist_style\": \"field\"", "\"weather.mist_style\": \"" + style + "\"",
                    "\"weather.mist_distance\": 112", "\"weather.mist_distance\": 64",
                    "\"weather.mist_layers\": 1", "\"weather.mist_layers\": 3",
                    "\"weather.storms.blizzard.clouds\": \"follow_density\"", "\"weather.storms.blizzard.clouds\": \"off\"");
                Files.writeString(path, written);
                JsonObject before = JsonParser.parseString(written).getAsJsonObject().getAsJsonObject("options");

                ConfigFile file = new ConfigFile(path, registry, ConfigMigrations.standard());
                file.load();
                assertNull(file.notSavingReason(), style + " loads without an error");
                assertTrue(LightworkOptions.RAIN_MIST.on());
                assertEquals(64, LightworkOptions.MIST_DISTANCE.value(), style);
                assertEquals(3, LightworkOptions.MIST_LAYERS.value(), style);
                assertEquals(StormClouds.OFF, LightworkOptions.storm(StormType.BLIZZARD).clouds().get());
                assertEquals(StormClouds.FOLLOW_DENSITY, LightworkOptions.storm(StormType.HABOOB).clouds().get());
                assertTrue(HazeField.anySource(liveSettings()), style + " gets the Mist field");
                assertTrue(LightworkOptions.MIST_DISTANCE.active(), "Mist distance stays usable");
                assertTrue(Files.exists(folder.resolve("lightwork.json.schema6.bak")), "the 1.3.6 file is backed up first");

                file.save();
                JsonObject saved = JsonParser.parseString(Files.readString(path)).getAsJsonObject();
                assertEquals(ConfigMigrations.CURRENT_SCHEMA, saved.get("schema").getAsInt());
                JsonObject after = saved.getAsJsonObject("options");
                TestConfigFile.assertKept(before, after, "1.3.6");
                assertEquals(style, after.get("weather.mist_style").getAsString(), "the old style stays in the file, unread");
                assertFalse(saved.has("unreadable") && saved.getAsJsonObject("unreadable").size() > 0, "nothing was unreadable");
                registry.resetAll();
            }
        } finally {
            registry.resetAll();
        }
    }

    @Test
    void aFileWithTheOldRowsOffKeepsTheNewOnesOff() throws IOException {
        Path path = folder.resolve("lightwork.json");
        Files.writeString(path, file136("\"weather.drifting_sand\": true", "\"weather.drifting_sand\": false",
            "\"dimensions.end.motes\": true", "\"dimensions.end.motes\": false",
            "\"particles.dust_below_ground\": \"dusty\"", "\"particles.dust_below_ground\": \"off\"",
            "\"weather.mist_style\": \"field\"", "\"weather.mist_style\": \"puffs\""));
        OptionRegistry registry = LightworkConfig.registry();
        try {
            ConfigFile file = new ConfigFile(path, registry, ConfigMigrations.standard());
            file.load();
            assertFalse(LightworkOptions.DRIFTING_SAND.on());
            assertFalse(LightworkOptions.SAND_DRIFTS.on());
            assertFalse(LightworkOptions.END_MOTES.on());
            assertFalse(LightworkOptions.END_MIST.on());
            assertEquals(LightworkOptions.DustAmount.OFF, LightworkOptions.DUST_BELOW_GROUND.get());
            assertFalse(LightworkOptions.NETHER_ASH_HAZE.on());
            assertTrue(LightworkOptions.RAIN_MIST.on(), "the rain's mist is still there");
            assertTrue(LightworkOptions.SANDSTORMS.on());

            // Loading the upgraded file again changes nothing.
            file.save();
            registry.resetAll();
            file.load();
            assertFalse(LightworkOptions.SAND_DRIFTS.on());
            assertFalse(LightworkOptions.END_MIST.on());
            assertFalse(LightworkOptions.NETHER_ASH_HAZE.on());
        } finally {
            registry.resetAll();
        }
    }

    @Test
    void aDefaultFileHasEveryNewRowOn() throws IOException {
        Path path = folder.resolve("lightwork.json");
        Files.writeString(path, file136());
        OptionRegistry registry = LightworkConfig.registry();
        try {
            new ConfigFile(path, registry, ConfigMigrations.standard()).load();
            assertTrue(LightworkOptions.SAND_DRIFTS.on());
            assertTrue(LightworkOptions.END_MIST.on());
            assertTrue(LightworkOptions.NETHER_ASH_HAZE.on());
            assertFalse(LightworkOptions.SAND_DRIFTS.isChanged(), "at the default, as a new install has it");
        } finally {
            registry.resetAll();
        }
    }

    @Test
    void theMistFieldTurnsOffOnlyWithEveryRowThatDrawsIt() {
        OptionRegistry registry = LightworkConfig.registry();
        try {
            registry.resetAll();
            LightworkOptions.PARTICLE_DENSITY.set(LightworkOptions.ParticleDensity.OFF);
            assertTrue(HazeField.anySource(liveSettings()), "the field draws no particles");
            assertTrue(LightworkOptions.MIST_DISTANCE.active());
            for (BoolOption row : new BoolOption[] {LightworkOptions.RAIN_MIST, LightworkOptions.SAND_DRIFTS,
                    LightworkOptions.SANDSTORMS, LightworkOptions.NETHER_ASH_HAZE, LightworkOptions.END_MIST}) {
                assertTrue(HazeField.anySource(liveSettings()), row.id() + " still on");
                row.set(false);
            }
            assertFalse(HazeField.anySource(liveSettings()));
            assertFalse(LightworkOptions.MIST_DISTANCE.active());
            assertFalse(LightworkOptions.MIST_LAYERS.active());
        } finally {
            registry.resetAll();
        }
    }
}
