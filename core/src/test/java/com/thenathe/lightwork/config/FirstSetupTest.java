package com.thenathe.lightwork.config;

import com.thenathe.lightwork.config.FirstSetup.Preset;
import com.thenathe.lightwork.config.FirstSetup.Tier;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** The first-time setup's presets, and when the question is asked. */
class FirstSetupTest {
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

    @Test
    void presetsSetRegisteredOptionsToValuesTheyTake() {
        Set<Option<?>> registered = new HashSet<>(LightworkConfig.registry().all());
        Set<Option<?>> seen = new HashSet<>();
        for (Preset<?> preset : FirstSetup.PRESETS) {
            assertTrue(registered.contains(preset.option()), preset.option().id() + " is a registered option");
            assertTrue(seen.add(preset.option()), preset.option().id() + " has one row");
            for (Tier tier : Tier.values()) {
                assertValid(preset, tier);
            }
        }
    }

    private static <T> void assertValid(Preset<T> preset, Tier tier) {
        Option<T> option = preset.option();
        T value = preset.value(tier);
        if (option instanceof EnumOption<?> choice) {
            assertTrue(choice.choices().contains(value), option.id() + " offers " + value);
        }
        try {
            option.set(value);
            assertEquals(value, option.get(), option.id() + " takes " + value + " for " + tier + " as it is");
        } finally {
            option.reset();
        }
    }

    @Test
    void everyAnswerChangesSomethingAndKeepsTheLooks() {
        OptionRegistry registry = LightworkConfig.registry();
        try {
            for (Tier tier : Tier.values()) {
                registry.resetAll();
                FirstSetup.choose(tier);
                assertTrue(registry.changedCount() > 0, tier + " changes some settings");
                assertEquals(LightworkOptions.SkyPalette.COMPUTED, LightworkOptions.SKY_PALETTE.get(), "looks stay at their defaults");
                assertEquals(LightworkOptions.WaterPalette.ENHANCED, LightworkOptions.WATER_PALETTE.get());
            }
            registry.resetAll();
            FirstSetup.choose(Tier.TOP);
            assertTrue(LightworkOptions.SHADOWS_TO_LAND_EDGE.get(), "as far as there is land");
            registry.resetAll();
            FirstSetup.choose(Tier.INTEGRATED);
            assertEquals(LightworkOptions.LightingMode.GRID, LightworkOptions.LIGHTING_MODE.get(), "the lowest answer keeps shadows");
            assertTrue(LightworkOptions.WATER_MIRRORS.on(), "and reflections");
            assertEquals(LightworkOptions.ParticleDensity.SPARSE, LightworkOptions.PARTICLE_DENSITY.get(), "particles thinned, not off");
        } finally {
            registry.resetAll();
        }
    }

    @Test
    void theCreatorsRecommendedChangesNothing() {
        OptionRegistry registry = LightworkConfig.registry();
        try {
            registry.resetAll();
            FirstSetup.useRecommended();
            assertEquals(0, registry.changedCount());
            // Run again after an answer, it puts the preset settings back.
            FirstSetup.choose(Tier.INTEGRATED);
            FirstSetup.useRecommended();
            assertEquals(0, registry.changedCount());
            FirstSetup.dismiss();
            assertEquals(0, registry.changedCount());
        } finally {
            registry.resetAll();
        }
    }

    @Test
    void askedOnlyOnAFreshConfigAndNotOnceAnswered() throws IOException {
        Path path = folder.resolve("lightwork.json");
        OptionRegistry registry = LightworkConfig.registry();
        try {
            ConfigFile fresh = new ConfigFile(path, registry, ConfigMigrations.standard());
            fresh.load();
            assertTrue(FirstSetup.due(fresh), "a fresh install is asked");
            FirstSetup.markDone(fresh);
            assertFalse(FirstSetup.due(fresh), "not again once answered");
            fresh.save();

            ConfigFile next = new ConfigFile(path, registry, ConfigMigrations.standard());
            next.load();
            assertFalse(FirstSetup.due(next), "not on the next start");
            assertTrue(FirstSetup.done(next), "the answer is remembered in the file");
            next.save();
            ConfigFile after = new ConfigFile(path, registry, ConfigMigrations.standard());
            after.load();
            assertTrue(FirstSetup.done(after), "and kept through another save");

            Path upgraded = folder.resolve("upgraded.json");
            Files.writeString(upgraded, """
                    { "schema": 3, "options": { "shadows.reach": 256 } }""");
            ConfigFile upgrade = new ConfigFile(upgraded, registry, ConfigMigrations.standard());
            upgrade.load();
            assertFalse(FirstSetup.due(upgrade), "a player upgrading from an earlier version isn't asked");

            Path broken = folder.resolve("broken.json");
            Files.writeString(broken, "{ not json");
            ConfigFile unreadable = new ConfigFile(broken, registry, ConfigMigrations.standard());
            unreadable.load();
            assertFalse(FirstSetup.due(unreadable), "nor one whose file couldn't be read");
        } finally {
            registry.resetAll();
        }
    }

    /** One start for a player with these files, with the settings the rest of the mod uses. */
    private static void startWith(String lightwork, String lighting) throws IOException {
        UnifiedConfig.loadOptions(configFolder);
        Path folder = LightworkConfig.path().getParent();
        Files.createDirectories(folder);
        Files.deleteIfExists(LightworkConfig.path());
        if (lightwork != null) {
            Files.writeString(folder.resolve(OldSettings.FORMER_LIGHTWORK_FILE), lightwork);
        }
        Files.writeString(folder.resolve(OldSettings.FORMER_LIGHTING_FILE), lighting);
        LightworkConfig.file().load();
        LightworkConfig.file().deviceKnown(false);
    }

    private static void startOver() throws IOException {
        for (String name : List.of(OldSettings.FORMER_LIGHTWORK_FILE, OldSettings.FORMER_LIGHTING_FILE, LightworkConfig.FILE_NAME)) {
            Files.deleteIfExists(LightworkConfig.path().resolveSibling(name));
        }
        LightworkConfig.file().load();
        UnifiedConfig.putBack();
    }

    @Test
    void aPlayerOfLightingIsAskedAndNoAnswerTouchesWhatTheyHad() throws IOException {
        try {
            startWith(null, "{\"skyLights.enabled\": true, \"skyLights.resolution\": 3072}");
            assertTrue(FirstSetup.due());
            assertTrue(FirstSetup.offersLightingOnly());
            LightworkConfig.file().load();
            assertTrue(FirstSetup.due(), "still at the next start, although there is a file by then");
            FirstSetup.choose(Tier.INTEGRATED);
            assertFalse(FirstSetup.due());
            assertEquals(LightworkOptions.LightingMode.REALTIME, LightingPlan.chosenMode(OptionValues.LIVE));
            assertEquals(LightworkOptions.MirrorDetail.COARSE, LightworkOptions.MIRROR_DETAIL.get(), "the answer does count for the rest");
        } finally {
            startOver();
        }
    }

    @Test
    void theGameAsLightingLeftItHasNothingOfLightwork() throws IOException {
        try {
            startWith(null, "{\"skyLights.enabled\": true, \"fauxPbr.enabled\": true}");
            FirstSetup.dismiss();
            assertFalse(FirstSetup.due());
            assertEquals(LightworkOptions.LightingMode.REALTIME, LightingPlan.chosenMode(OptionValues.LIVE));
            assertEquals(LightOptions.Shine.FULL, LightOptions.SHINE.get());
            assertTrue(LightOptions.TORCH_SHADOWS.get());
            assertFalse(LightworkOptions.WATER_MIRRORS.on());
            assertFalse(LightworkOptions.VISUAL_SNOW.on());
            assertEquals(LightworkOptions.SkyPalette.VANILLA_COLOURS, LightworkOptions.SKY_PALETTE.get());
            assertEquals(OptimizationOptions.LeafCulling.NONE, OptimizationOptions.LEAF_CULLING.get());
        } finally {
            startOver();
        }
    }

    @Test
    void effectsOfASwitchedOffLightingCanBeHadBack() throws IOException {
        try {
            startWith("{\"schema\": 7, \"options\": {}}", "{\"general.modEnabled\": false, \"skyLights.enabled\": true}");
            assertFalse(FirstSetup.due());
            assertTrue(FormerLighting.isWaiting());
            assertFalse(LightOptions.SMALL_GLOW.get());
            FormerLighting.turnOn();
            assertFalse(FormerLighting.isWaiting());
            assertTrue(LightOptions.SMALL_GLOW.get());
            assertTrue(LightOptions.TORCH_SHADOWS.get());
            assertEquals(LightOptions.Shine.SIMPLE, LightOptions.SHINE.get());
            assertEquals(LightworkOptions.LightingMode.REALTIME, LightingPlan.chosenMode(OptionValues.LIVE));
        } finally {
            startOver();
        }
    }
}
