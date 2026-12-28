package com.thenathe.litelights.gui.debug;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.google.gson.JsonObject;
import com.thenathe.litelights.api.LightReport;
import com.thenathe.litelights.api.LightReport.HeldLightSource;
import com.thenathe.litelights.api.LightReport.Scene;
import com.thenathe.litelights.api.LightReport.TerrainProblem;
import com.thenathe.litelights.config.LightOptions;
import com.thenathe.litelights.config.LiteLightsOptions;
import com.thenathe.litelights.config.LiteLightsOptions.LightingMode;
import com.thenathe.litelights.config.LiteLightsOptions.MobShadows;
import com.thenathe.litelights.config.LiteLightsOptions.ReflectionKind;
import com.thenathe.litelights.config.Option;
import com.thenathe.litelights.config.OptionValues;
import com.thenathe.litelights.config.TestOptions;
import com.thenathe.litelights.gui.debug.DrawnEffects.MirrorKind;
import com.thenathe.litelights.gui.debug.DrawnEffects.Mirrors;
import com.thenathe.litelights.gui.debug.DrawnEffects.Picture;
import com.thenathe.litelights.gui.debug.DrawnEffects.Sun;
import com.thenathe.litelights.gui.debug.DrawnEffects.SunObstacle;
import com.thenathe.litelights.gui.debug.DrawnEffects.Sunbeams;
import com.thenathe.litelights.render.RenderSettings;
import java.nio.file.Path;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.Map;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.contents.TranslatableContents;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class EffectLinesTest {
    private static final JsonObject ENGLISH = TestOptions.english();
    private static final Picture PICTURE = new Picture(1920, 1080, 1920, 1080, RenderSettings.AntiAliasing.OFF, false);
    private static final Sunbeams SUNBEAMS = new Sunbeams(true, true, false, false, false, false);
    private static final Mirrors CURRENT = new Mirrors(MirrorKind.CURRENT, false, false);
    private static final Sun GRID = new Sun(true, false, 192, 1016, false, SunObstacle.NONE);
    
    private static final Sun TRACED = new Sun(true, true, 192, 1016, false, SunObstacle.NONE);

    private final Map<Option<?>, Object> chosen = new HashMap<>();

    // what is drawn, as in Lite with a few lamps around
    private boolean hasSodium = true;
    private Sun sun = GRID;
    private boolean mobBoxes = true;
    private Mirrors mirrors = CURRENT;
    private Sunbeams sunbeams = SUNBEAMS;
    private float farDistance;
    private boolean cloudsDrawn = true;
    private Picture picture = PICTURE;
    private LightReport.Rays rays = new LightReport.Rays(Scene.NONE, false, 64, false, false);
    private LightReport.Lamps lamps = new LightReport.Lamps(true, false, 12, 0, 11, 1, true);
    private LightReport.MobsByLamps mobsByLamps = new LightReport.MobsByLamps(true, false, 2, 32);
    private boolean mobsInSunByRays;
    private LightReport.HeldLights heldLights = new LightReport.HeldLights(HeldLightSource.NOBODY, false, false, 0);
    private LightReport.Bounce bounce = new LightReport.Bounce(false, false, 96, 2, TerrainProblem.NONE);
    private LightReport.Surfaces surfaces = new LightReport.Surfaces(false, false, false, false, false);
    private boolean ownSkyLight;

    @BeforeAll
    static void loadOptions(@TempDir Path folder) {
        TestOptions.load(folder);
    }

    @BeforeEach
    void withSodium() {
        TestOptions.installMods("sodium");
    }

    @AfterEach
    void forgetMods() {
        TestOptions.forgetMods();
    }

    @Test
    void lite() {
        Map<String, String> lines = lines();
        assertEquals("Grid", lines.get("Lighting and shadows"));
        assertEquals("off, nothing uses it", lines.get("Ray tracing"));
        assertEquals("on, grid rays to 192 blocks, no shadow maps", lines.get("Sun and moon shadows"));
        assertEquals("on, grid rays, 12 lit", lines.get("Torch shadows"));
        assertEquals("on, sun: boxes in the grid, 64 blocks, torches: boxes in the grid, 32 blocks", lines.get("Mob shadows"));
        assertEquals("off, needs LambDynamicLights", lines.get("Shadows from held lights"));
        assertEquals("off", lines.get("Bounced light"));
        assertEquals("on, Simple", lines.get("Reflections"));
        assertEquals("on, Medium", lines.get("Sunbeams"));
        assertEquals("clouds Layered, shine Simple, relief Off", lines.get("Sky and surfaces"));
        assertEquals("upscaling Off, anti-aliasing Off, HDR off", lines.get("Picture"));
    }

    @Test
    void vanilla() {
        choose(LiteLightsOptions.LIGHTING_MODE, LightingMode.VANILLA);
        choose(LightOptions.TORCH_SHADOWS, false);
        sun = new Sun(false, false, 192, 1016, false, SunObstacle.NONE);
        mobBoxes = false;
        lamps = new LightReport.Lamps(false, false, 0, 0, 0, 1, true);
        mobsByLamps = new LightReport.MobsByLamps(false, false, 0, 32);
        sunbeams = new Sunbeams(true, false, false, false, false, false);
        Map<String, String> lines = lines();
        assertEquals("Vanilla", lines.get("Lighting and shadows"));
        assertEquals("off", lines.get("Sun and moon shadows"));
        assertEquals("off", lines.get("Torch shadows"));
        assertEquals("off (set: All; no torch shadows)", lines.get("Mob shadows"));
        assertEquals("off (set: on; no sun shadows)", lines.get("Sunbeams"));
    }

    @Test
    void realtimeHasTheSameGridRaysAsLite() {
        choose(LiteLightsOptions.LIGHTING_MODE, LightingMode.REALTIME);
        assertEquals("Grid with sunlight", lines().get("Lighting and shadows"));
        assertEquals("on, grid rays to 192 blocks, no shadow maps", lines().get("Sun and moon shadows"));
        sun = new Sun(true, false, 512, 264, true, SunObstacle.NONE);
        assertEquals("on, grid rays to 264 blocks, no shadow maps, blurred", lines().get("Sun and moon shadows"), "no further than the grid goes");
    }

    @Test
    void everythingRayTraced() {
        chooseRays();
        traceEverything();
        Map<String, String> lines = lines();
        assertEquals("Ray Traced", lines.get("Lighting and shadows"));
        assertEquals("on, for sun and moon, torches, mobs, bounced light, reflections, sunbeams", lines.get("Ray tracing"));
        assertEquals("on, hardware rays for mobs to 64 blocks + grid rays to 192 blocks, no shadow maps", lines.get("Sun and moon shadows"));
        assertEquals("on, hardware rays + grid rays, 12 lit, 8 by hardware rays", lines.get("Torch shadows"));
        assertEquals("on, sun: hardware rays, 64 blocks, torches: hardware rays, 32 blocks", lines.get("Mob shadows"));
        assertEquals("on, ray traced, 192 rays, 3 bounces", lines.get("Bounced light"));
        assertEquals("on, Ray Traced, smooth blocks too", lines.get("Reflections"));
        assertEquals("on, Ray traced, lamps too", lines.get("Sunbeams"));
        assertFalse(lines.toString().contains("set:"), lines.toString());
    }

    @Test
    void aSunWithoutAnyShadowMap() {
        chooseRays();
        choose(LightOptions.GRID_FIRST, false);
        choose(LightOptions.GRID_BEYOND_RAYS, false);
        traceEverything();
        sun = new Sun(false, true, 192, 1016, false, SunObstacle.NONE);
        mobBoxes = false;
        rays = new LightReport.Rays(Scene.COMPLETE, true, 192, false, false);
        lamps = new LightReport.Lamps(true, true, 12, 12, 0, 1, true);
        assertEquals("on, hardware rays to 192 blocks", lines().get("Sun and moon shadows"));
        assertEquals("on, hardware rays, 12 lit, 12 by hardware rays", lines().get("Torch shadows"));
        assertEquals("on, sun: hardware rays, 64 blocks, torches: hardware rays, 32 blocks", lines().get("Mob shadows"));
    }

    @Test
    void whileTheSceneIsBuilt() {
        chooseRays();
        traceEverything();
        rays = new LightReport.Rays(Scene.BUILDING, false, 64, false, false);
        mobsInSunByRays = false;
        bounce = new LightReport.Bounce(true, false, 96, 2, TerrainProblem.NONE);
        Map<String, String> lines = lines();
        assertEquals("Ray Traced", lines.get("Lighting and shadows"));
        assertTrue(lines.get("Ray tracing").endsWith("building the land around you"), lines.get("Ray tracing"));
        assertEquals("on, grid rays to 192 blocks, no shadow maps (set: Ray Traced; starting)", lines.get("Sun and moon shadows"));
        assertEquals("on, light per block, 96 rays, 2 bounces (set: Ray Traced; starting)", lines.get("Bounced light"));
    }

    @Test
    void whereTheSceneHoldsMobsOnly() {
        chooseRays();
        rays = new LightReport.Rays(Scene.MOBS_ONLY, true, 64, false, false);
        Map<String, String> lines = lines();
        assertEquals("Ray Traced", lines.get("Lighting and shadows"));
        assertTrue(lines.get("Ray tracing").endsWith("no land in its scene, grid rays know the blocks"), lines.get("Ray tracing"));
    }

    @Test
    void whereRaysAreNotAvailable() {
        chooseRays();
        withoutRays(Scene.UNAVAILABLE);
        Map<String, String> lines = lines();
        assertEquals("Grid with sunlight (set: Ray Traced; not available)", lines.get("Lighting and shadows"));
        assertEquals("off, not available", lines.get("Ray tracing"));
        assertEquals("on, grid rays to 192 blocks, no shadow maps (set: Ray Traced; not available)", lines.get("Sun and moon shadows"));
        assertEquals("on, grid rays, 12 lit (set: Ray Traced; not available)", lines.get("Torch shadows"));
        assertEquals("on, sun: boxes in the grid, 64 blocks, torches: boxes in the grid, 32 blocks (set: Ray Traced; not available)", lines.get("Mob shadows"));
        assertEquals("on, light per block, 96 rays, 2 bounces (set: Ray Traced; not available)", lines.get("Bounced light"));
        assertEquals("on, Screen-space, smooth blocks too (set: Ray Traced; not available)", lines.get("Reflections"));
        assertEquals("on, Ultra (set: Ray traced; not available)", lines.get("Sunbeams"));
    }

    @Test
    void afterRaysFailed() {
        chooseRays();
        withoutRays(Scene.FAILED);
        assertEquals("off, ray tracing failed", lines().get("Ray tracing"));
        assertEquals("Grid with sunlight (set: Ray Traced; ray tracing failed)", lines().get("Lighting and shadows"));

        choose(LightOptions.TRACED_SUN, LightOptions.TracedSun.LITE);
        assertEquals("Grid (set: Ray Traced; ray tracing failed)", lines().get("Lighting and shadows"));
        choose(LightOptions.TRACED_SUN, LightOptions.TracedSun.OFF);
        assertEquals("Vanilla (set: Ray Traced; ray tracing failed)", lines().get("Lighting and shadows"));
        assertEquals("off", lines().get("Sun and moon shadows"));
    }

    @Test
    void whereOnlyTheSunOrMobsFailed() {
        chooseRays();
        traceEverything();
        rays = new LightReport.Rays(Scene.COMPLETE, false, 64, true, true);
        sun = GRID;
        mobsInSunByRays = false;
        mobsByLamps = new LightReport.MobsByLamps(true, false, 2, 32);
        Map<String, String> lines = lines();
        assertEquals("Ray Traced", lines.get("Lighting and shadows"));
        assertTrue(lines.get("Sun and moon shadows").endsWith("(set: Ray Traced; ray tracing failed)"), lines.get("Sun and moon shadows"));
        assertTrue(lines.get("Mob shadows").endsWith("(set: Ray Traced; ray tracing failed)"), lines.get("Mob shadows"));
    }

    @Test
    void withoutSodium() {
        TestOptions.installMods();
        hasSodium = false;
        chooseRays();
        withoutRays(Scene.NONE);
        sun = GRID;
        Map<String, String> lines = linesWith(null);
        assertEquals("Grid (set: Ray Traced; needs Sodium)", lines.get("Lighting and shadows"));
        assertEquals("off, needs Sodium", lines.get("Ray tracing"));
        assertEquals("on, grid rays to 192 blocks, no shadow maps (set: Ray Traced; needs Sodium)", lines.get("Sun and moon shadows"));
        assertEquals("off (set: on; needs Sodium)", lines.get("Torch shadows"));
        assertEquals("on, sun: boxes in the grid, 64 blocks, torches: off (set: All; needs Sodium)", lines.get("Mob shadows"));
        assertEquals("off, needs Sodium", lines.get("Shadows from held lights"));
        assertEquals("off (set: Ray Traced; needs Sodium)", lines.get("Bounced light"));
        assertEquals("on, Screen-space, smooth blocks too (set: Ray Traced; needs Sodium)", lines.get("Reflections"));
        assertEquals("on, Ultra (set: Ray traced; needs Sodium)", lines.get("Sunbeams"));
        assertEquals("clouds Layered, shine off (set: Simple; needs Sodium), relief Off", lines.get("Sky and surfaces"));
    }

    @Test
    void withoutASunOrMoon() {
        choose(LiteLightsOptions.LIGHTING_MODE, LightingMode.REALTIME);
        sun = new Sun(false, false, 192, 1016, false, SunObstacle.NO_SUN);
        mobBoxes = false;
        mirrors = new Mirrors(MirrorKind.NONE, false, false);
        sunbeams = new Sunbeams(true, false, false, false, false, false);
        cloudsDrawn = false;
        Map<String, String> lines = lines();
        assertEquals("off (set: Grid; no sun or moon here)", lines.get("Sun and moon shadows"));
        assertEquals("on, sun: off, torches: boxes in the grid, 32 blocks (set: All; no sun or moon here)", lines.get("Mob shadows"));
        assertEquals("off (set: Simple; off in this dimension)", lines.get("Reflections"));
        assertEquals("on, Medium, none in view", lines.get("Sunbeams"));
        assertTrue(lines.get("Sky and surfaces").startsWith("clouds off (set: Layered; none here),"), lines.get("Sky and surfaces"));

        ownSkyLight = true;
        assertEquals("on, End flash with a shadow map of its own", lines().get("Sun and moon shadows"));
    }

    @Test
    void theSunStopsForMoreReasons() {
        for (Map.Entry<SunObstacle, String> reason : Map.of(SunObstacle.DIMENSION, "off in this dimension", SunObstacle.UNDERWATER, "off under water",
            SunObstacle.FAILED, "failed").entrySet()) {
            sun = new Sun(false, false, 192, 1016, false, reason.getKey());
            assertEquals("off (set: Grid; " + reason.getValue() + ")", lines().get("Sun and moon shadows"));
        }
    }

    @Test
    void whereAnotherModDrawsTheTerrain() {
        choose(LiteLightsOptions.LIGHTING_MODE, LightingMode.REALTIME);
        choose(LightOptions.BOUNCE, LightOptions.BouncedLight.ON);
        choose(LightOptions.RELIEF, LightOptions.Relief.DEEP_SIDE_LIGHT);
        sun = GRID;
        ownSkyLight = true;
        bounce = new LightReport.Bounce(false, false, 96, 2, TerrainProblem.OTHER_SHADER);
        surfaces = new LightReport.Surfaces(false, true, false, false, false);
        Map<String, String> lines = lines();
        assertEquals("on, grid rays to 192 blocks, no shadow maps, sunlight drawn separately", lines.get("Sun and moon shadows"));
        assertEquals("off (set: On; another mod draws the terrain)", lines.get("Bounced light"));
        assertTrue(lines.get("Sky and surfaces").endsWith("relief Side light (set: Deep and side light; another mod draws the terrain)"),
            lines.get("Sky and surfaces"));
    }

    @Test
    void whatVibrancyGaveUpIsNotCalledOn() {
        choose(LightOptions.BOUNCE, LightOptions.BouncedLight.ON);
        choose(LightOptions.SHINE, LightOptions.Shine.FULL);
        choose(LightOptions.RELIEF, LightOptions.Relief.BUMPS);
        bounce = new LightReport.Bounce(false, false, 96, 2, TerrainProblem.FAILED);
        assertEquals("off (set: On; failed)", lines().get("Bounced light"));
        assertEquals("clouds Layered, shine Simple (set: Full; failed), relief Off (set: Bumps; failed)", lines().get("Sky and surfaces"));
        surfaces = new LightReport.Surfaces(true, false, true, false, false);
        assertEquals("clouds Layered, shine Full, relief Bumps", lines().get("Sky and surfaces"));
    }

    @Test
    void reliefAroundTheEdgesOfBlocks() {
        choose(LightOptions.RELIEF, LightOptions.Relief.DEEP);
        surfaces = new LightReport.Surfaces(false, false, false, true, false);
        assertTrue(lines().get("Sky and surfaces").endsWith("relief Deep"), lines().get("Sky and surfaces"));
        choose(LightOptions.RELIEF_EDGES, true);
        assertTrue(lines().get("Sky and surfaces").endsWith("relief Deep (set: Deep with block edges; failed)"), lines().get("Sky and surfaces"));
        surfaces = new LightReport.Surfaces(false, false, false, true, true);
        assertTrue(lines().get("Sky and surfaces").endsWith("relief Deep with block edges"), lines().get("Sky and surfaces"));
    }

    @Test
    void heldLights() {
        heldLights = new LightReport.HeldLights(HeldLightSource.LAMB_DYNAMIC_LIGHTS, false, true, 1);
        assertEquals("on, grid rays, 1 casting, light by LambDynamicLights", lines().get("Shadows from held lights"));
        heldLights = new LightReport.HeldLights(HeldLightSource.LIGHTWORK, false, true, 2);
        assertEquals("on, grid rays, 2 casting, light by Lightwork", lines().get("Shadows from held lights"));
        heldLights = new LightReport.HeldLights(HeldLightSource.LAMB_DYNAMIC_LIGHTS, true, true, 1);
        assertEquals("on, grid rays, 1 casting, light by LambDynamicLights (set: light by Lightwork; LambDynamicLights still draws it)",
            lines().get("Shadows from held lights"));
        choose(LightOptions.DYNAMIC_SHADOWS, false);
        heldLights = new LightReport.HeldLights(HeldLightSource.LAMB_DYNAMIC_LIGHTS, false, false, 0);
        assertEquals("off, light by LambDynamicLights", lines().get("Shadows from held lights"));
    }

    @Test
    void mobsWithoutShadows() {
        choose(LiteLightsOptions.MOB_SHADOWS, MobShadows.OFF);
        assertEquals("off", lines().get("Mob shadows"));
        choose(LiteLightsOptions.MOB_SHADOWS, MobShadows.TORCHES);
        mobBoxes = false;
        assertEquals("on, sun: off, torches: boxes in the grid, 32 blocks", lines().get("Mob shadows"));
    }

    @Test
    void reflectionsThatFailed() {
        choose(LiteLightsOptions.REFLECTION_KIND, ReflectionKind.SCREEN_SPACE);
        mirrors = new Mirrors(MirrorKind.CURRENT, false, true);
        assertEquals("on, Simple (set: Screen-space; failed)", lines().get("Reflections"));
        choose(LiteLightsOptions.WATER_MIRRORS, false);
        choose(LiteLightsOptions.ICE_MIRRORS, false);
        assertEquals("off", lines().get("Reflections"));
    }

    @Test
    void sunbeams() {
        choose(LiteLightsOptions.SUNBEAM_QUALITY, LiteLightsOptions.SunbeamQuality.RAY_TRACED);
        assertEquals("on, Ultra (set: Ray traced; needs Ray Traced lighting)", lines().get("Sunbeams"));
        sunbeams = new Sunbeams(true, false, false, false, true, false);
        assertEquals("off (set: on; failed)", lines().get("Sunbeams"));
        sunbeams = new Sunbeams(false, false, false, false, false, false);
        assertEquals("off", lines().get("Sunbeams"));
    }

    @Test
    void farTerrain() {
        assertFalse(lines().containsKey("Far terrain"));
        assertEquals("off", linesWith(report(), false).get("Far terrain"));
        assertEquals("on, nothing drawn now", linesWith(report(), true).get("Far terrain"));
        farDistance = 2048;
        assertEquals("on, drawn to 2048 blocks", linesWith(report(), true).get("Far terrain"));
    }

    @Test
    void picture() {
        choose(LiteLightsOptions.UPSCALING, LiteLightsOptions.Upscaling.FSR3);
        choose(LiteLightsOptions.ANTI_ALIASING, LiteLightsOptions.AntiAliasing.TAA);
        choose(LiteLightsOptions.HDR, true);
        picture = new Picture(1280, 720, 1920, 1080, RenderSettings.AntiAliasing.OFF, false);
        assertEquals("upscaling FSR 3 at 67% (1280×720), anti-aliasing Off (set: TAA; FSR 3 does it), HDR off (set: on; see its setting)",
            lines().get("Picture"));
        choose(LiteLightsOptions.UPSCALING, LiteLightsOptions.Upscaling.OFF);
        picture = new Picture(1920, 1080, 1920, 1080, RenderSettings.AntiAliasing.FXAA, true);
        assertEquals("upscaling Off, anti-aliasing FXAA (set: TAA; failed), HDR on", lines().get("Picture"));
    }

    private void chooseRays() {
        choose(LiteLightsOptions.LIGHTING_MODE, LightingMode.RAY_TRACED);
        choose(LightOptions.TRACED_SUN, LightOptions.TracedSun.RAY_TRACED);
        choose(LightOptions.BOUNCE, LightOptions.BouncedLight.RAY_TRACED);
        choose(LiteLightsOptions.REFLECTION_KIND, ReflectionKind.RAY_TRACED);
        choose(LiteLightsOptions.SUNBEAM_QUALITY, LiteLightsOptions.SunbeamQuality.RAY_TRACED);
    }

    private void traceEverything() {
        rays = new LightReport.Rays(Scene.COMPLETE, true, 64, false, false);
        sun = TRACED;
        lamps = new LightReport.Lamps(true, true, 12, 8, 12, 1, true);
        mobsInSunByRays = true;
        mobsByLamps = new LightReport.MobsByLamps(true, true, 0, 32);
        bounce = new LightReport.Bounce(true, true, 192, 3, TerrainProblem.NONE);
        mirrors = new Mirrors(MirrorKind.RAY_TRACED, true, false);
        sunbeams = new Sunbeams(true, true, true, true, false, false);
    }

    /** What is drawn in place of all that. */
    private void withoutRays(Scene scene) {
        rays = new LightReport.Rays(scene, false, 64, false, false);
        sun = GRID;
        bounce = new LightReport.Bounce(true, false, 96, 2, TerrainProblem.NONE);
        mirrors = new Mirrors(MirrorKind.SCREEN_SPACE, true, false);
    }

    private <T> void choose(Option<T> option, T value) {
        chosen.put(option, value);
    }

    private LightReport report() {
        return new LightReport(rays, lamps, mobsByLamps, mobsInSunByRays, heldLights, bounce, surfaces, ownSkyLight);
    }

    private Map<String, String> lines() {
        return linesWith(report());
    }

    private Map<String, String> linesWith(LightReport report) {
        return linesWith(report, null);
    }

    private Map<String, String> linesWith(LightReport report, Boolean farTerrainChosen) {
        OptionValues values = new OptionValues() {
            @Override
            @SuppressWarnings("unchecked")
            public <T> T get(Option<T> option) {
                return chosen.containsKey(option) ? (T) chosen.get(option) : option.defaultValue();
            }
        };
        DrawnEffects drawn = new DrawnEffects(hasSodium, sun, mobBoxes, 64, mirrors, sunbeams, farDistance, cloudsDrawn, picture);
        Map<String, String> lines = new LinkedHashMap<>();
        EffectLines.of(values, drawn, report, farTerrainChosen).forEach(line -> lines.put(english(line.name()), english(line.value())));
        return lines;
    }

    /** The text without a loaded language. Fails for one that isn't in the language file. */
    private static String english(Component component) {
        StringBuilder text = new StringBuilder();
        if (component.getContents() instanceof TranslatableContents translated) {
            assertTrue(ENGLISH.has(translated.getKey()), translated.getKey());
            Object[] values = translated.getArgs().clone();
            for (int i = 0; i < values.length; i++) {
                values[i] = values[i] instanceof Component part ? english(part) : values[i];
            }
            text.append(String.format(ENGLISH.get(translated.getKey()).getAsString(), values));
        } else {
            text.append(component.plainCopy().getString());
        }
        component.getSiblings().forEach(part -> text.append(english(part)));
        return text.toString();
    }
}
