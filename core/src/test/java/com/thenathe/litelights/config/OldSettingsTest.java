package com.thenathe.litelights.config;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.google.gson.JsonObject;
import com.thenathe.litelights.config.LightOptions.BouncedLight;
import com.thenathe.litelights.config.LightOptions.Relief;
import com.thenathe.litelights.config.LightOptions.RoundShadows;
import com.thenathe.litelights.config.LightOptions.Shine;
import com.thenathe.litelights.config.LiteLightsOptions.LightingMode;
import com.thenathe.litelights.config.LiteLightsOptions.MobShadows;
import com.thenathe.litelights.config.LiteLightsOptions.RealtimeUpdates;
import com.thenathe.litelights.config.LiteLightsOptions.ShadowDetail;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

/** Taking over the settings files of LiteLights and Vibrancy: which start gives which settings, and that nothing is lost. */
class OldSettingsTest {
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
    void aNewPlayerHasTheDefaultsAndNothingIsWritten() {
        game.start();
        assertFalse(game.saved());
        assertEquals(LightingMode.LITE, LiteLightsOptions.LIGHTING_MODE.get());
        assertTrue(LightOptions.TORCH_SHADOWS.get());
        assertFalse(LightOptions.EVEN_MOB_SHADING.get());
        assertEquals(BouncedLight.OFF, LightOptions.BOUNCE.get());
        assertEquals(Shine.SIMPLE, LightOptions.SHINE.get());
        assertEquals(400, LightOptions.MOST_LIGHTS.get());
        assertTrue(FirstSetup.due(game.file));
        assertFalse(game.file.onlyFromVibrancy());
    }

    @Test
    void aSlowCardHasDefaultsOfItsOwnUntilAValueIsChosen() {
        game.start(true);
        assertEquals(200, LightOptions.MOST_LIGHTS.get());
        assertEquals(32, LightOptions.MOB_DISTANCE.get());
        assertFalse(LightOptions.MOST_LIGHTS.isChanged());
        LiteLightsConfig.registry().choose(LightOptions.MOST_LIGHTS, 400);
        LiteLightsConfig.registry().choose(LightOptions.REDRAWS, 4);
        game.file.save();

        game.start(false);
        assertEquals(400, LightOptions.MOST_LIGHTS.get());
        assertEquals(4, LightOptions.REDRAWS.get(), "chosen, although it was the default then");
        assertEquals(64, LightOptions.MOB_DISTANCE.get(), "never chosen, so it follows the card");
    }

    @Test
    void aPlayerOfLiteLightsKeepsTheLook() {
        game.liteLightsOptions("""
                "shadows.world_shadows": true, "shadows.entities": true, "shadows.reach": 96, "shadows.detail": "fast",
                "general.speed_ups.renderer_lookup": false, "general.speed_ups.ambient_particle_cache": true, "some.other_id": [1, 2]""").start();
        assertTrue(game.saved());
        assertEquals(LightingMode.LITE, LiteLightsOptions.LIGHTING_MODE.get());
        assertEquals(MobShadows.ALL, LiteLightsOptions.MOB_SHADOWS.get());
        assertEquals(RoundShadows.ALWAYS_HIDE, LightOptions.ROUND_SHADOWS.get());
        assertEquals(96, LiteLightsOptions.SHADOW_REACH.get());
        assertEquals(ShadowDetail.FAST, LiteLightsOptions.SHADOW_DETAIL.get());
        assertEquals(LiteLightsOptions.Automatic.OFF, LiteLightsOptions.RENDERER_LOOKUP.get());
        assertEquals(LiteLightsOptions.Automatic.AUTOMATIC, LiteLightsOptions.AMBIENT_PARTICLE_CACHE.get());
        assertFalse(LightOptions.EVEN_MOB_SHADING.get());
        assertTrue(LightOptions.TORCH_SHADOWS.get(), "Vibrancy's block lights are on for them");
        assertEquals("[1,2]", game.options().get("some.other_id").toString());
        assertFalse(game.options().has("shadows.world_shadows"));
        assertFalse(FirstSetup.due(game.file), "never asked");
    }

    @Test
    void liteLightsWithoutShadowsIsVanilla() {
        game.liteLightsOptions("\"shadows.world_shadows\": false, \"shadows.entities\": false").start();
        assertEquals(LightingMode.VANILLA, LiteLightsOptions.LIGHTING_MODE.get());
        assertEquals(MobShadows.TORCHES, LiteLightsOptions.MOB_SHADOWS.get());
        assertEquals(RoundShadows.HIDE_WHERE_REAL, LightOptions.ROUND_SHADOWS.get());
    }

    @Test
    void pixelLockOffInLiteLightsMeansSmoothShadowsAndSunbeams() {
        game.liteLightsOptions("\"general.pixel_lock\": false, \"general.pixel_lock.shadows\": true, \"general.pixel_lock.sunbeams\": true").start();
        assertFalse(LiteLightsOptions.PIXEL_LOCK_SHADOWS.get());
        assertFalse(LiteLightsOptions.PIXEL_LOCK_SUNBEAMS.get());
        LiteLightsOptions.PIXEL_LOCK_SHADOWS.set(true);
        game.file.save();
        game.start();
        assertTrue(LiteLightsOptions.PIXEL_LOCK_SHADOWS.get(), "what was set here since stays");
        assertFalse(LiteLightsOptions.PIXEL_LOCK_SUNBEAMS.get());

        game.liteLightsOptions("\"general.pixel_lock\": true, \"general.pixel_lock.shadows\": false, \"general.pixel_lock.sunbeams\": true").start();
        assertTrue(LiteLightsOptions.PIXEL_LOCK_SUNBEAMS.get());
    }

    @Test
    void glidingShadowsOffInLiteLightsMeansEveryFrameInRealtime() {
        game.liteLightsOptions("\"shadows.glide\": false").start();
        assertEquals(RealtimeUpdates.EVERY_FRAME, LiteLightsOptions.REALTIME_UPDATES.get());
        assertFalse(LiteLightsOptions.SHADOW_GLIDE.get(), "it keeps its value for the other modes");

        // An install that took the file over before this was done has Gliding, and keeps it.
        LiteLightsOptions.REALTIME_UPDATES.set(RealtimeUpdates.GLIDING);
        game.file.save();
        game.start();
        assertEquals(RealtimeUpdates.GLIDING, LiteLightsOptions.REALTIME_UPDATES.get());
        assertFalse(LiteLightsOptions.SHADOW_GLIDE.get());
    }

    @Test
    void anOldLiteLightsFileGoesThroughItsOwnStepsFirst() {
        game.liteLights("{\"schema\": 1, \"options\": {\"water.jump_splash\": false, \"sky.clouds\": \"dynamic\"}}").start();
        assertEquals(LiteLightsOptions.JumpSplash.OFF, LiteLightsOptions.JUMP_SPLASH.get());
        assertEquals(LiteLightsOptions.Clouds.LAYERED, LiteLightsOptions.CLOUDS.get());
        assertEquals(ConfigMigrations.CURRENT_SCHEMA, game.root().get("schema").getAsInt());
        assertEquals("dynamic", game.root().getAsJsonObject("modules").getAsJsonObject("imported").getAsJsonObject("litelights")
                .getAsJsonObject("options").get("sky.clouds").getAsString(), "the copy is as the file was");
    }

    @Test
    void modulesNotesAndUnknownKeysOfLiteLightsComeAlong() {
        game.liteLights("""
                {"schema": 7, "options": {"far_terrain.grass_sides": false}, "installed_mod_defaults": {"far_terrain.grass_sides": false},
                 "unreadable": {"fog.density": "thick"}, "modules": {"overlays": {"edgeReach": 5}, "first_setup": {"done": true}}, "someday": {"a": 1}}""");
        game.start();
        JsonObject root = game.root();
        assertEquals(5, root.getAsJsonObject("modules").getAsJsonObject("overlays").get("edgeReach").getAsInt());
        assertTrue(FirstSetup.done(game.file));
        assertEquals("{\"a\":1}", root.get("someday").toString());
        assertEquals("thick", root.getAsJsonObject("unreadable").get("fog.density").getAsString());
        assertTrue(root.getAsJsonObject("installed_mod_defaults").has("far_terrain.grass_sides"), "still follows the installed mods");
    }

    @Test
    void aPlayerOfVibrancyGetsRealtimeAndHisDefaults() {
        game.vibrancy("{\"blockLights.raytraced.brightness\": 0.8, \"globalIllumination.mode\": \"on\"}").start();
        assertEquals(LightingMode.REALTIME, LiteLightsOptions.LIGHTING_MODE.get());
        assertEquals(0.8F, LightOptions.BRIGHTNESS.get());
        assertEquals(1.0F, LightingPlan.smallLightBrightness(OptionValues.LIVE), "small lights stay as bright as they were");
        assertEquals(BouncedLight.ON, LightOptions.BOUNCE.get());
        assertTrue(LightOptions.EVEN_MOB_SHADING.get());
        assertEquals(256, LiteLightsOptions.SHADOW_REACH.get());
        assertEquals(ShadowDetail.SHARPEST, LiteLightsOptions.SHADOW_DETAIL.get());
        assertTrue(game.file.onlyFromVibrancy());
        assertTrue(FirstSetup.due(game.file));

        game.start();
        assertTrue(FirstSetup.due(game.file), "asked again until there is an answer, although there is a file now");
    }

    @Test
    void aPlayerOfVibrancyWithASlowCardGetsItsSlowDefaults() {
        game.vibrancy("{\"skyLights.entityShadowDistance\": 48}").start(true);
        assertEquals(ShadowDetail.FAST, LiteLightsOptions.SHADOW_DETAIL.get());
        assertEquals(48, LightOptions.MOB_DISTANCE.get());
        assertEquals(24, LightingPlan.torchMobDistance(OptionValues.LIVE));
        assertEquals("follow", game.options().get("shadows.mob_distance_torches").getAsString());
        assertEquals(200, LightOptions.MOST_LIGHTS.get());
        game.start(true);
        assertEquals(ShadowDetail.FAST, LiteLightsOptions.SHADOW_DETAIL.get());
    }

    @Test
    void aPlayerOfBothGetsRealtimeAndTheLargerValues() {
        game.liteLightsOptions("\"shadows.world_shadows\": true, \"shadows.entities\": false, \"shadows.reach\": 192, \"shadows.detail\": \"ultra\"")
                .vibrancy("{\"blockLights.raytraced.enabled\": false}").start();
        assertEquals(LightingMode.REALTIME, LiteLightsOptions.LIGHTING_MODE.get());
        assertFalse(game.options().has("lighting.lite_shade"));
        assertEquals(new LightingPlan.Switches(false, true, false, false), LightingPlan.switches(OptionValues.LIVE));
        // the three combinations that can't be kept: larger, or on, wins
        assertEquals(256, LiteLightsOptions.SHADOW_REACH.get());
        assertEquals(ShadowDetail.ULTRA, LiteLightsOptions.SHADOW_DETAIL.get());
        assertEquals(MobShadows.ALL, LiteLightsOptions.MOB_SHADOWS.get());
        assertEquals(RoundShadows.HIDE_WHERE_REAL, LightOptions.ROUND_SHADOWS.get());
        JsonObject kept = game.root().getAsJsonObject("modules").getAsJsonObject("imported");
        assertEquals(192, kept.getAsJsonObject("litelights").getAsJsonObject("options").get("shadows.reach").getAsInt());
        assertFalse(kept.getAsJsonObject("litelights").getAsJsonObject("options").get("shadows.entities").getAsBoolean());
        assertFalse(FirstSetup.due(game.file));
        assertFalse(game.file.onlyFromVibrancy());
    }

    @Test
    void theLargerMapWinsWhicheverModHadIt() {
        game.liteLightsOptions("\"shadows.world_shadows\": true, \"shadows.detail\": \"custom\", \"shadows.custom_size\": 5120, \"shadows.reach\": 384")
                .vibrancy("{\"skyLights.resolution\": 8192}").start();
        assertEquals(ShadowDetail.ULTRA, LiteLightsOptions.SHADOW_DETAIL.get());
        assertEquals(384, LiteLightsOptions.SHADOW_REACH.get());

        Path other = folder.resolve("other");
        other.toFile().mkdir();
        new UnifiedConfig(other).liteLightsOptions("\"shadows.world_shadows\": true, \"shadows.detail\": \"custom\", \"shadows.custom_size\": 5120")
                .vibrancy("{\"skyLights.resolution\": 2048}").start();
        assertEquals(5120, LightingPlan.sunMapSize(OptionValues.LIVE));
    }

    @Test
    void theOldFilesAreNeverTouched() throws IOException {
        String liteLights = UnifiedConfig.resource("litelights-1.3.8.json");
        String vibrancy = UnifiedConfig.resource("vibrancy-0.3.1.json");
        game.liteLights(liteLights).vibrancy(vibrancy).start();
        LightOptions.BRIGHTNESS.set(0.5F);
        game.file.save();
        game.start(true);
        game.file.save();
        assertArrayEquals(liteLights.getBytes(), Files.readAllBytes(folder.resolve("litelights.json")));
        assertArrayEquals(vibrancy.getBytes(), Files.readAllBytes(folder.resolve("vibrancy_vulkanized.json")));
    }

    @Test
    void everyValueOfARealLiteLightsFileIsKept() {
        String written = UnifiedConfig.resource("litelights-1.3.8.json");
        game.liteLights(written).start();
        assertEquals(285, UnifiedConfig.json(written).getAsJsonObject("options").size());
        TestConfigFile.assertKept(UnifiedConfig.json(written).getAsJsonObject("options"), game.options(), "1.3.8");
        assertFalse(game.root().has("unreadable"));
    }

    @Test
    void aSecondStartTakesOverOnlyWhatChangedInAnOldFile() {
        game.liteLightsOptions("\"fog.density\": 1.5, \"shadows.reach\": 128")
                .vibrancy("{\"skyLights.brightness\": 0.5, \"blockLights.raytraced.brightness\": 0.7}").start();
        LiteLightsOptions.FOG_DENSITY.set(0.5F);
        LightOptions.BRIGHTNESS.set(1.2F);
        LightOptions.FLICKER.set(0.0F);
        game.file.save();

        game.start();
        assertEquals(0.5F, LiteLightsOptions.FOG_DENSITY.get(), "what was set here since stays");
        assertEquals(1.2F, LightOptions.BRIGHTNESS.get());

        game.vibrancy("{\"skyLights.brightness\": 0.6, \"blockLights.raytraced.brightness\": 0.7, \"rayTracing.enabled\": true}");
        game.liteLightsOptions("\"fog.density\": 1.5, \"shadows.reach\": 128, \"water.caustics\": false").start();
        assertEquals(0.6F, LightOptions.SUNLIGHT_BRIGHTNESS.get());
        assertEquals(LightingMode.RAY_TRACED, LiteLightsOptions.LIGHTING_MODE.get());
        assertFalse(LiteLightsOptions.CAUSTICS.get());
        assertEquals(0.5F, LiteLightsOptions.FOG_DENSITY.get());
        assertEquals(1.2F, LightOptions.BRIGHTNESS.get());
        assertEquals(0.0F, LightOptions.FLICKER.get());

        game.vibrancy("{\"blockLights.raytraced.brightness\": 0.7, \"rayTracing.enabled\": true}").start();
        assertEquals(1.0F, LightOptions.SUNLIGHT_BRIGHTNESS.get(), "taken out of the old file: back to the default");
    }

    @Test
    void anOldFileThatTurnsUpLaterIsTakenOver() {
        game.start();
        LiteLightsOptions.FOG_DENSITY.set(0.5F);
        game.file.save();
        game.vibrancy("{\"blockLights.raytraced.maxRendered\": 100}").start();
        assertEquals(100, LightOptions.MOST_LIGHTS.get());
        assertEquals(LightingMode.REALTIME, LiteLightsOptions.LIGHTING_MODE.get());
        assertEquals(0.5F, LiteLightsOptions.FOG_DENSITY.get());
    }

    @Test
    void anOldFileThatGoesAwayChangesNothing() throws IOException {
        game.vibrancy("{\"blockLights.raytraced.maxRendered\": 100}").start();
        Files.delete(folder.resolve("vibrancy_vulkanized.json"));
        game.start();
        assertEquals(100, LightOptions.MOST_LIGHTS.get());
        assertEquals(LightingMode.REALTIME, LiteLightsOptions.LIGHTING_MODE.get());
    }

    @Test
    void unknownAndUnusableEntriesOfVibrancyAreKept() {
        game.vibrancy("""
                {"later.version": [1, 2], "blockLights.raytraced.maxRendered": "many", "globalIllumination.mode": "ON",
                 "blockLights.raytraced.updatesPerFrame": 5000, "rayTracing.enabled": 1}""").start();
        assertEquals(400, LightOptions.MOST_LIGHTS.get());
        assertEquals(BouncedLight.OFF, LightOptions.BOUNCE.get());
        assertEquals(32, LightOptions.REDRAWS.get(), "numbers out of range are moved into it");
        assertEquals(LightingMode.REALTIME, LiteLightsOptions.LIGHTING_MODE.get());
        JsonObject kept = game.root().getAsJsonObject("modules").getAsJsonObject("imported");
        assertEquals("[1,2]", kept.getAsJsonObject("vibrancy").get("later.version").toString());
        assertEquals("many", kept.getAsJsonObject("vibrancy").get("blockLights.raytraced.maxRendered").getAsString());
        List<String> notUnderstood = kept.getAsJsonArray("not_understood").asList().stream().map(entry -> entry.getAsString()).sorted().toList();
        assertEquals(List.of("vibrancy:blockLights.raytraced.maxRendered", "vibrancy:globalIllumination.mode", "vibrancy:later.version",
                "vibrancy:rayTracing.enabled"), notUnderstood);
    }

    @Test
    void anEntryIsTakenOverOnceAVersionUnderstandsIt() {
        // as a version without Bounced light would have left it
        game.vibrancy("{\"globalIllumination.mode\": \"on\"}");
        game.write("lightwork.json", """
                {"schema": 8, "options": {"lights.brightness": 0.5}, "modules": {"imported": {
                  "vibrancy": {"globalIllumination.mode": "on"}, "not_understood": ["vibrancy:globalIllumination.mode"]}}}""");
        game.start();
        assertEquals(BouncedLight.ON, LightOptions.BOUNCE.get());
        assertEquals(0.5F, LightOptions.BRIGHTNESS.get());
    }

    @Test
    void anUnreadableValueOfLiteLightsStaysInTheFile() {
        game.liteLightsOptions("\"shadows.world_shadows\": \"yes\", \"fog.density\": \"thick\", \"shadows.entities\": false").start();
        assertEquals(LightingMode.LITE, LiteLightsOptions.LIGHTING_MODE.get());
        assertEquals("yes", game.options().get("shadows.world_shadows").getAsString());
        assertEquals("thick", game.root().getAsJsonObject("unreadable").get("fog.density").getAsString());
    }

    @Test
    void aBrokenFileIsLeftAloneAndTheOtherOneCounts() {
        game.liteLights("{\"schema\": 7, \"options\": {").vibrancy("{\"skyLights.brightness\": 0.5}").start();
        assertEquals(0.5F, LightOptions.SUNLIGHT_BRIGHTNESS.get());
        assertEquals("{\"schema\": 7, \"options\": {", game.read("litelights.json"));
        assertFalse(FirstSetup.due(game.file), "there is a LiteLights file, so it isn't someone new to it");

        game.liteLightsOptions("\"fog.density\": 1.5, \"shadows.world_shadows\": true").start();
        assertEquals(1.5F, LiteLightsOptions.FOG_DENSITY.get(), "tried again, and readable now");
        assertEquals(LightingMode.REALTIME, LiteLightsOptions.LIGHTING_MODE.get());

        game.vibrancy("not json").start();
        assertEquals(0.5F, LightOptions.SUNLIGHT_BRIGHTNESS.get(), "a file that breaks later changes nothing");
    }

    @Test
    void aBrokenSettingsFileIsSetAsideAndTheOldOnesCountAgain() throws IOException {
        game.vibrancy("{\"skyLights.brightness\": 0.5}").write("lightwork.json", "{").start();
        assertEquals(0.5F, LightOptions.SUNLIGHT_BRIGHTNESS.get());
        try (var files = Files.list(folder)) {
            assertTrue(files.anyMatch(path -> path.getFileName().toString().startsWith("lightwork.json.broken-")));
        }
    }

    @Test
    void aSwitchedOffVibrancyStaysOff() {
        game.vibrancy("{\"general.modEnabled\": false, \"fauxPbr.enabled\": true}").start();
        assertFalse(LightOptions.ADDED_LIGHTS.get());
        assertEquals(Shine.FULL, LightOptions.SHINE.get(), "and everything else is as it was");
    }

    @Test
    void besideLiteLightsASwitchedOffVibrancyCanBeHadBack() {
        game.liteLightsOptions("\"shadows.world_shadows\": true, \"shadows.entities\": true")
                .vibrancy("{\"general.modEnabled\": false, \"fauxPbr.enabled\": true, \"rakingLight.enabled\": true}").start();
        assertTrue(LightOptions.ADDED_LIGHTS.get());
        assertEquals(new LightingPlan.Switches(true, false, false, false), LightingPlan.switches(OptionValues.LIVE));
        assertEquals(Shine.OFF, LightOptions.SHINE.get());
        assertEquals(Relief.OFF, LightOptions.RELIEF.get());
        assertFalse(LightOptions.SMALL_GLOW.get());
        assertFalse(LightOptions.EVEN_MOB_SHADING.get());

        JsonObject former = game.root().getAsJsonObject("modules").getAsJsonObject("former_vibrancy");
        assertEquals("realtime", former.get("lighting.mode").getAsString());
        assertEquals("full", former.get("surfaces.shine").getAsString());
        assertEquals("side_light", former.get("surfaces.relief").getAsString());
        assertTrue(former.get("lights.small_glow").getAsBoolean());
        assertTrue(former.get("lights.even_mob_shading").getAsBoolean());

        game.start();
        assertTrue(game.file.hasModule("former_vibrancy"), "until it is used or dismissed");
        game.file.removeModule("former_vibrancy");
        game.file.save();
        game.start();
        assertFalse(game.file.hasModule("former_vibrancy"), "and not again");
    }

    @Test
    void theSettingsFileCanStillBeAnOldLiteLightsFile() {
        // someone who renamed it
        game.write("lightwork.json", UnifiedConfig.resource("litelights-1.3.6.json")).start();
        assertEquals(LightingMode.LITE, LiteLightsOptions.LIGHTING_MODE.get());
        game.file.save();
        assertEquals(ConfigMigrations.CURRENT_SCHEMA, game.root().get("schema").getAsInt());
        assertTrue(Files.exists(folder.resolve("lightwork.json.schema6.bak")));
    }
}
