package com.thenathe.litelights.config;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.google.gson.JsonElement;
import com.google.gson.JsonPrimitive;
import com.thenathe.litelights.api.ShadowMethod;
import com.thenathe.litelights.api.LightSettings;
import com.thenathe.litelights.api.LightSettings.Part;
import com.thenathe.litelights.api.LightSettings.PartState;
import com.thenathe.litelights.config.LightOptions.RoundShadows;
import com.thenathe.litelights.config.LightOptions.Shine;
import com.thenathe.litelights.config.LightOptions.TracedSun;
import com.thenathe.litelights.config.LiteLightsOptions.LightingMode;
import com.thenathe.litelights.config.LiteLightsOptions.MobShadows;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

/** The combined choices as Vibrancy's old switches, both ways, and the sliders both renderers share. */
class VibrancySwitchesTest {
    /** Both read "Grid rays first", which no file of Vibrancy has a say in. */
    private static final Set<String> FOLLOW_GRID_RAYS_FIRST = Set.of("rayTracing.onlyShadowEdges", "shadows.sun_rays_at_edges");
    /** What Vibrancy had a setting for that grid rays leave nothing to choose about: its value is fixed, or Vibrancy's own default. */
    private static final Set<String> WITHOUT_A_ROW = Set.of("blockLights.raytraced.updatesPerFrame", "blockLights.raytraced.animatedUpdatesPerFrame",
        "shadows.smooth_rays", "shadows.rays", "shadows.light_size", "skyLights.resolution", "entityShadows.blockEntityShadows",
        "entityShadows.distance", "entityShadows.maxLights", "rayTracing.entityShadowMethod",
        // always on since the torch shadow rows became settings
        "lights.skip_hidden", "lights.together");

    @TempDir
    static Path configFolder;

    private static VibrancySwitches switches;

    @BeforeAll
    static void connect() {
        UnifiedConfig.loadOptions(configFolder);
        switches = new VibrancySwitches();
    }

    @BeforeEach
    void loadOptions() {
        UnifiedConfig.loadOptions(configFolder);
    }

    @AfterEach
    void putBack() {
        UnifiedConfig.putBack();
        LiteLightsConfig.file().removeModule(VibrancySwitches.MODULE);
    }

    private static void change(String id, Object value) {
        Map<String, JsonElement> changes = new HashMap<>();
        changes.put(id, switch (value) {
            case null -> null;
            case Boolean isOn -> new JsonPrimitive(isOn);
            case Number number -> new JsonPrimitive(number);
            default -> new JsonPrimitive(value.toString());
        });
        switches.change(changes);
    }

    private static boolean on(String id) {
        return switches.value(id).getAsBoolean();
    }

    private static int number(String id) {
        return switches.value(id).getAsInt();
    }

    private static float factor(String id) {
        return switches.value(id).getAsFloat();
    }

    private static LightingPlan.Switches drawn() {
        return LightingPlan.switches(OptionValues.LIVE);
    }

    @Test
    void theModesDriveTheOldSwitches() {
        LightOptions.TORCH_SHADOWS.set(false);
        LiteLightsOptions.LIGHTING_MODE.set(LightingMode.VANILLA);
        assertEquals(new LightingPlan.Switches(false, false, false, false), drawn());
        LiteLightsOptions.LIGHTING_MODE.set(LightingMode.LITE);
        assertEquals(new LightingPlan.Switches(true, false, false, false), drawn());
        LiteLightsOptions.LIGHTING_MODE.set(LightingMode.REALTIME);
        assertEquals(new LightingPlan.Switches(false, true, false, false), drawn());
        LiteLightsOptions.LIGHTING_MODE.set(LightingMode.RAY_TRACED);
        assertEquals(new LightingPlan.Switches(false, true, true, true), drawn());
        LightOptions.TRACED_SUN.set(TracedSun.LITE);
        assertEquals(new LightingPlan.Switches(true, false, true, true), drawn());
        LightOptions.TRACED_SUN.set(TracedSun.OFF);
        assertEquals(new LightingPlan.Switches(false, false, true, true), drawn());
        assertFalse(on("skyLights.enabled"));
        assertTrue(on("rayTracing.enabled"));
    }

    @Test
    void theModeNamesTheShadowsOfTheSun() {
        LiteLightsOptions.LIGHTING_MODE.set(LightingMode.LITE);
        assertEquals(ShadowMethod.CACHED_MAP, LightingPlan.sunMethod(OptionValues.LIVE));
        LiteLightsOptions.LIGHTING_MODE.set(LightingMode.REALTIME);
        assertEquals(ShadowMethod.REALTIME_MAP, LightingPlan.sunMethod(OptionValues.LIVE));
        LiteLightsOptions.LIGHTING_MODE.set(LightingMode.RAY_TRACED);
        assertEquals(ShadowMethod.REALTIME_MAP, LightingPlan.sunMethod(OptionValues.LIVE));
        LightOptions.TRACED_SUN.set(TracedSun.RAY_TRACED);
        assertEquals(ShadowMethod.RAYS, LightingPlan.sunMethod(OptionValues.LIVE));
        LightOptions.GRID_ONLY.set(true);
        assertEquals(ShadowMethod.REALTIME_MAP, LightingPlan.sunMethod(OptionValues.LIVE), "grid rays for all shadows leaves none to hardware rays");
        LightOptions.GRID_ONLY.set(false);
        LiteLightsOptions.LIGHTING_MODE.set(LightingMode.REALTIME);
        assertEquals(ShadowMethod.REALTIME_MAP, LightingPlan.sunMethod(OptionValues.LIVE), "there are no rays in this mode");
        LiteLightsOptions.LIGHTING_MODE.set(LightingMode.RAY_TRACED);
        LightOptions.TRACED_SUN.set(TracedSun.LITE);
        assertEquals(ShadowMethod.CACHED_MAP, LightingPlan.sunMethod(OptionValues.LIVE));
        assertTrue(LightingPlan.anySun(OptionValues.LIVE));
        LightOptions.TRACED_SUN.set(TracedSun.OFF);
        assertFalse(LightingPlan.anySun(OptionValues.LIVE));
    }

    @Test
    void hardwareRaysHaveTheSayTheGridRowsLeaveThem() {
        LiteLightsOptions.LIGHTING_MODE.set(LightingMode.RAY_TRACED);
        LightOptions.TRACED_SUN.set(TracedSun.RAY_TRACED);
        assertTrue(LightingPlan.gridFirst(OptionValues.LIVE), "as it comes: a grid ray first");
        assertFalse(LightingPlan.tracesEverything(OptionValues.LIVE));
        assertTrue(on("rayTracing.onlyShadowEdges"));
        assertTrue(on("shadows.sun_rays_at_edges"));
        assertFalse(on("shadows.sun_traced_everywhere"));
        assertEquals("ray_traced", switches.value("rayTracing.entityShadowMethod").getAsString());
        assertFalse(LightOptions.GRID_BEYOND_RAYS.active(), "it only matters where every shadow has a hardware ray");

        LightOptions.GRID_FIRST.set(false);
        assertFalse(on("rayTracing.onlyShadowEdges"));
        assertFalse(on("shadows.sun_traced_everywhere"), "grid rays still go on where hardware rays end");
        assertTrue(LightOptions.GRID_BEYOND_RAYS.active());
        LightOptions.GRID_BEYOND_RAYS.set(false);
        assertTrue(LightingPlan.tracesEverything(OptionValues.LIVE));
        assertTrue(on("shadows.sun_traced_everywhere"));
        assertFalse(LightOptions.TRACED_MOST.active(), "every lamp sends hardware rays then");

        LightOptions.GRID_ONLY.set(true);
        assertTrue(on("shadows.grid_only"));
        assertFalse(LightingPlan.tracesEverything(OptionValues.LIVE));
        assertFalse(on("shadows.sun_traced_everywhere"));
        assertEquals("shadow_maps", switches.value("rayTracing.entityShadowMethod").getAsString());
        for (Option<?> row : List.of(LightOptions.GRID_FIRST, LightOptions.GRID_BEYOND_RAYS, LightOptions.TRACED_MOST, LightOptions.TRACED_DISTANCE)) {
            assertFalse(row.active(), row.id());
        }
        assertFalse(LightOptions.GRID_FIRST.get() || LightOptions.GRID_BEYOND_RAYS.get(), "what the player chose is kept");
    }

    @Test
    void everyShadowHasOneHardRay() {
        assertEquals(1, number("shadows.rays"));
        assertFalse(switches.value("shadows.smooth_rays").getAsBoolean());
    }

    @Test
    void theOldSwitchesFindRealtime() {
        LiteLightsOptions.LIGHTING_MODE.set(LightingMode.REALTIME);
        assertTrue(on("skyLights.enabled"));
        change("rayTracing.enabled", false);
        assertEquals(LightingMode.REALTIME, LightingPlan.chosenMode(OptionValues.LIVE), "it was off before");
        change("rayTracing.enabled", true);
        assertEquals(LightingMode.RAY_TRACED, LiteLightsOptions.LIGHTING_MODE.get());
        assertEquals(TracedSun.REALTIME, LightOptions.TRACED_SUN.get());
    }

    @Test
    void withoutSodiumRealtimeIsLite() {
        LiteLightsOptions.LIGHTING_MODE.set(LightingMode.REALTIME);
        RequiredMod.pretend(id -> false);
        assertEquals(LightingMode.LITE, LightingPlan.mode(OptionValues.LIVE));
        assertFalse(LiteLightsOptions.LIGHTING_MODE.choiceState(LightingMode.REALTIME).editable());
    }

    @Test
    void mobShadowsReachTheSameInEveryMode() {
        for (LightingMode mode : List.of(LightingMode.LITE, LightingMode.REALTIME, LightingMode.RAY_TRACED)) {
            LiteLightsOptions.LIGHTING_MODE.set(mode);
            for (int distance : new int[] {8, 24, 64, 192}) {
                LightOptions.MOB_DISTANCE.set(distance);
                assertEquals(distance, LightingPlan.mobDistance(OptionValues.LIVE));
                assertEquals(Math.max(8, distance / 2), LightingPlan.torchMobDistance(OptionValues.LIVE));
            }
        }
    }

    @Test
    void theOldSwitchesFindTheModeThatDrawsTheSame() {
        change("skyLights.enabled", true);
        assertEquals(LightingMode.LITE, LiteLightsOptions.LIGHTING_MODE.get());
        assertTrue(LiteLightsOptions.GRID_SUNLIGHT.get(), "the sun's own light is a row of Grid");
        assertEquals(LightingMode.REALTIME, LightingPlan.chosenMode(OptionValues.LIVE));
        change("rayTracing.enabled", true);
        assertEquals(LightingMode.RAY_TRACED, LiteLightsOptions.LIGHTING_MODE.get());
        assertEquals(new LightingPlan.Switches(false, true, true, true), drawn());
        change("skyLights.enabled", false);
        assertEquals(TracedSun.LITE, LightOptions.TRACED_SUN.get());
        change("rayTracing.enabled", false);
        assertEquals(LightingMode.LITE, LiteLightsOptions.LIGHTING_MODE.get());
        change("skyLights.enabled", null);
        assertEquals(LightingMode.LITE, LiteLightsOptions.LIGHTING_MODE.get());
    }

    @Test
    void torchShadowsAreForcedOnWithRayTracingAndKeepTheirValue() {
        LightOptions.TORCH_SHADOWS.set(false);
        LiteLightsOptions.LIGHTING_MODE.set(LightingMode.RAY_TRACED);
        assertTrue(LightOptions.TORCH_SHADOWS.effective());
        assertFalse(LightOptions.TORCH_SHADOWS.get());
        RowState state = LightOptions.TORCH_SHADOWS.state();
        assertEquals(new RowState.Forced("litelights.tag.always_with_ray_traced"), state);
        assertFalse(state.editable());
        assertTrue(on("blockLights.raytraced.enabled"));
        assertFalse(LiteLightsConfig.registry().storedOptions().get("lights.torch_shadows").getAsBoolean(), "the player's own value is what's saved");
        LiteLightsOptions.LIGHTING_MODE.set(LightingMode.LITE);
        assertFalse(LightOptions.TORCH_SHADOWS.effective());
        assertTrue(LightOptions.TORCH_SHADOWS.state().editable());
    }

    @Test
    void withoutSodiumEverythingDrawsAsLite() {
        LiteLightsOptions.LIGHTING_MODE.set(LightingMode.RAY_TRACED);
        RequiredMod.pretend(id -> false);
        assertEquals(new LightingPlan.Switches(true, false, false, false), drawn());
        assertEquals(LightingMode.RAY_TRACED, LiteLightsOptions.LIGHTING_MODE.get(), "the choice is kept");
        assertEquals(new RowState.Unavailable("litelights.unavailable.needs_sodium"), LightOptions.SHINE.state());
        assertFalse(LiteLightsOptions.LIGHTING_MODE.choiceState(LightingMode.REALTIME).editable());
        assertTrue(LiteLightsOptions.LIGHTING_MODE.choiceState(LightingMode.LITE).editable());
        assertTrue(LightOptions.DYNAMIC_SHADOWS.hiddenWithoutItsMod());
        assertFalse(LightOptions.SHINE.hiddenWithoutItsMod(), "listed with the reason");
    }

    @Test
    void heldLightsCastShadowsAsTorchesDo() {
        switches.reads(List.of("lights.dynamic_shadows", "lights.hide_own_shadow"));
        assertTrue(on("lights.dynamic_shadows"));
        assertTrue(on("lights.hide_own_shadow"));
        assertTrue(LightOptions.DYNAMIC_SHADOWS.active());
        assertTrue(LightOptions.HIDE_OWN_SHADOW.active());

        LightOptions.TORCH_SHADOWS.set(false);
        assertFalse(LightOptions.DYNAMIC_SHADOWS.active());
        assertFalse(LightOptions.HIDE_OWN_SHADOW.active());
        LiteLightsOptions.LIGHTING_MODE.set(LightingMode.RAY_TRACED);
        assertTrue(LightOptions.DYNAMIC_SHADOWS.active(), "torches always cast shadows there");

        change("lights.dynamic_shadows", false);
        assertFalse(LightOptions.DYNAMIC_SHADOWS.get());
        assertFalse(LightOptions.HIDE_OWN_SHADOW.active());
        change("lights.dynamic_shadows", null);
        LiteLightsOptions.MOB_SHADOWS.set(MobShadows.SUN_AND_MOON);
        assertFalse(LightOptions.HIDE_OWN_SHADOW.active(), "nobody casts any");

        RequiredMod.pretend(id -> !id.equals(RequiredMod.LAMB_DYNAMIC_LIGHTS.modId()));
        assertTrue(LightOptions.DYNAMIC_SHADOWS.hiddenWithoutItsMod());
        assertTrue(LightOptions.HIDE_OWN_SHADOW.hiddenWithoutItsMod());
    }

    @Test
    void heldLightsCanBeDrawnHere() {
        switches.reads(List.of("lights.dynamic_shadows", "lights.draw_held", "lights.hide_own_shadow"));
        assertFalse(on("lights.draw_held"), "only when asked for");
        assertTrue(LightOptions.DRAW_HELD_LIGHTS.active());

        change("lights.draw_held", true);
        change("lights.dynamic_shadows", false);
        assertTrue(LightOptions.DRAW_HELD_LIGHTS.get());
        assertTrue(LightOptions.HIDE_OWN_SHADOW.active(), "they always have shadows");
        LightOptions.TORCH_SHADOWS.set(false);
        assertFalse(LightOptions.DRAW_HELD_LIGHTS.active());

        PartState[] state = {new PartState.NotWorking("waiting")};
        switches.report(LightSettings.Part.HELD_LIGHTS, () -> state[0]);
        assertEquals(new RowState.NotWorking("waiting"), LightOptions.DRAW_HELD_LIGHTS.state());
        assertTrue(LightOptions.DRAW_HELD_LIGHTS.state().editable());
        state[0] = PartState.READY;
        assertEquals(RowState.READY, LightOptions.DRAW_HELD_LIGHTS.state());

        RequiredMod.pretend(id -> !id.equals(RequiredMod.LAMB_DYNAMIC_LIGHTS.modId()));
        assertTrue(LightOptions.DRAW_HELD_LIGHTS.hiddenWithoutItsMod());
    }

    @Test
    void aSodiumThatCantBeUsedCountsAsNone() {
        LiteLightsOptions.LIGHTING_MODE.set(LightingMode.REALTIME);
        switches.cannotRun("other sodium");
        try {
            assertFalse(on("skyLights.enabled"));
            assertEquals(new RowState.Unavailable("other sodium"), LightOptions.SHINE.state());
        } finally {
            RequiredMod.SODIUM.markUnusable(null);
        }
    }

    @Test
    void mobShadowsHaveTwoHalves() {
        for (MobShadows mobs : MobShadows.values()) {
            assertEquals(mobs, LightingPlan.mobShadows(mobs == MobShadows.ALL || mobs == MobShadows.SUN_AND_MOON,
                    mobs == MobShadows.ALL || mobs == MobShadows.TORCHES));
            LiteLightsOptions.MOB_SHADOWS.set(mobs);
            assertEquals(mobs == MobShadows.ALL || mobs == MobShadows.TORCHES, on("entityShadows.enabled"), mobs + " beside Lite");
            assertEquals(LightingPlan.mobsInSun(OptionValues.LIVE), switches.sharedShadows().mobsInSun());
        }
        LiteLightsOptions.MOB_SHADOWS.set(MobShadows.SUN_AND_MOON);
        LiteLightsOptions.LIGHTING_MODE.set(LightingMode.REALTIME);
        assertTrue(on("entityShadows.enabled"));
        change("entityShadows.enabled", false);
        assertEquals(MobShadows.OFF, LiteLightsOptions.MOB_SHADOWS.get());
        LiteLightsOptions.LIGHTING_MODE.set(LightingMode.LITE);
        change("entityShadows.enabled", true);
        assertEquals(MobShadows.TORCHES, LiteLightsOptions.MOB_SHADOWS.get(), "Lite's half was off and stays off");
    }

    @Test
    void shineHoldsBothOldSwitches() {
        change("fauxPbr.enabled", true);
        assertEquals(Shine.FULL, LightOptions.SHINE.get());
        change("specularReflections.enabled", false);
        assertEquals(List.of(true, false), List.of(on("fauxPbr.enabled"), on("specularReflections.enabled")));
        assertEquals(0.0F, LightOptions.METAL_STRENGTH.get());
        change("specularReflections.enabled", true);
        assertEquals(1.0F, factor("specularReflections.strength"), "follows Shine strength again");
        change("specularReflections.enabled", false);
        change("fauxPbr.enabled", false);
        assertEquals(Shine.OFF, LightOptions.SHINE.get());
        change("specularReflections.enabled", null);
        assertEquals(Shine.SIMPLE, LightOptions.SHINE.get());
        assertTrue(on("specularReflections.enabled"));
    }

    @Test
    void everySharedSliderReachesBothRenderers() {
        LiteLightsOptions.SHADOW_DARKNESS.set(0.6F);
        LiteLightsOptions.SUN_BRIGHTNESS.set(0.2F);
        LiteLightsOptions.SHADOWS_TO_LAND_EDGE.set(false);
        ShadowReach.setRenderDistance(32);
        LiteLightsOptions.SHADOW_REACH.set(320);
        LiteLightsOptions.SUNLIGHT_COLOUR.set(0.4F);
        var shared = switches.sharedShadows();
        assertEquals(List.of(0.6F, 0.2F, 0.4F), List.of(shared.shadowDarkness(), shared.extraDarkness(), shared.sunlightColour()));
        assertEquals(320, shared.sunReach());

        LightOptions.BRIGHTNESS.set(0.5F);
        assertEquals(List.of(0.5F, 0.5F), List.of(factor("blockLights.raytraced.brightness"), factor("blockLights.subtle.brightness")));
        LightOptions.SMALL_BRIGHTNESS.set(1.5F);
        assertEquals(1.5F, factor("blockLights.subtle.brightness"));
        LightOptions.FLICKER.set(0.3F);
        assertEquals(0.3F, factor("general.flickerStrength"));

        LightOptions.MOB_DISTANCE.set(192);
        assertEquals(List.of(192, 96), List.of(number("skyLights.entityShadowDistance"), number("entityShadows.distance")));

        LightOptions.MOB_DISTANCE.set(8);

        assertEquals(8, number("entityShadows.distance"));

        LightOptions.BOUNCE_STRENGTH.set(1.5F);
        assertEquals(1.5F, factor("globalIllumination.strength"));
        LightOptions.BOUNCE_RAYS.set(4.0F);
        assertEquals(4.0F, factor("lighting.bounce_rays"));
        assertEquals(0, number("lighting.bounces"), "automatic");
        LightOptions.BOUNCES.set(6);
        assertEquals(6, number("lighting.bounces"));
        change("lighting.bounces", 0);
        assertFalse(LightOptions.BOUNCES.isChanged());

        LightOptions.SHINE_STRENGTH.set(1.7F);
        assertEquals(List.of(1.7F, 1.7F), List.of(factor("fauxPbr.strength"), factor("specularReflections.strength")));
        LightOptions.SIDE_LIGHT_INTENSITY.set(0.5F);
        LightOptions.DEPTH_INTENSITY.set(1.5F);
        assertEquals(0.5F, factor("rakingLight.strength"));
        assertEquals(1.5F, factor("surfaceDepth.strength"));
    }

    @Test
    void everyOldSettingCanBeSetReadAndReset() {
        for (OldVibrancySetting setting : OldVibrancySetting.ALL.values()) {
            if (WITHOUT_A_ROW.contains(setting.id())) {
                continue;
            }
            JsonPrimitive before = (JsonPrimitive) switches.value(setting.id());
            assertEquals(before, switches.defaultValue(setting.id()), setting.id());
            List<JsonPrimitive> values = new ArrayList<>();
            if (setting.usualDefault().isBoolean()) {
                values.addAll(List.of(new JsonPrimitive(true), new JsonPrimitive(false), new JsonPrimitive(true)));
            } else if (setting.usualDefault().isString()) {
                setting.choices().forEach(choice -> values.add(new JsonPrimitive(choice)));
            } else {
                values.add(setting.read(new JsonPrimitive(setting.max())));
                values.add(setting.usualDefault());
            }
            for (JsonPrimitive value : values) {
                switches.change(Map.of(setting.id(), value));
                assertEquals(value, switches.value(setting.id()), setting.id());
            }
            change(setting.id(), null);
            assertEquals(before, switches.value(setting.id()), setting.id() + " after a reset");
            LiteLightsConfig.registry().resetAll();
        }
    }

    @Test
    void resettingAllOfThemIsTheDefault() {
        Map<String, JsonElement> resets = new HashMap<>();
        OldVibrancySetting.ALL.keySet().forEach(id -> resets.put(id, null));
        for (LightingMode mode : LightingMode.values()) {
            for (TracedSun sun : TracedSun.values()) {
                LiteLightsOptions.LIGHTING_MODE.set(mode);
                LightOptions.TRACED_SUN.set(sun);
                LightOptions.SHINE.set(Shine.FULL);
                switches.change(resets);
                assertEquals(LightingMode.LITE, LiteLightsOptions.LIGHTING_MODE.get(), mode + " with " + sun);
                assertEquals(0, LiteLightsConfig.registry().changedCount(), mode + " with " + sun);
            }
        }
    }

    /** What the renderer is told matches what Vibrancy drew with its own file, for everything it had a setting for. */
    @Test
    void aFileOfVibrancyComesToTheValuesItHad() {
        for (String file : List.of("vibrancy-0.3.1.json", "vibrancy-0.2.0.json", "vibrancy-every-setting-changed.json")) {
            var content = UnifiedConfig.json(UnifiedConfig.resource(file));
            LiteLightsConfig.registry().resetAll();
            LiteLightsConfig.registry().acceptStored(SettingsMerge.merge(null, content, false).options(), null, null);
            for (OldVibrancySetting setting : OldVibrancySetting.ALL.values()) {
                if (WITHOUT_A_ROW.contains(setting.id()) || FOLLOW_GRID_RAYS_FIRST.contains(setting.id())) {
                    continue;
                }
                // one strength was that of depth as well
                String id = setting.id().equals("surfaceDepth.strength") ? "rakingLight.strength" : setting.id();
                JsonPrimitive written = setting.read(content.get(id));
                JsonPrimitive expected = written == null ? setting.usualDefault() : written;
                if (written == null && setting.id().equals("skyLights.entityShadowDistance")) {
                    // boxes in the grid cost next to nothing, so mobs cast shadows further than Vibrancy had them by default
                    expected = new JsonPrimitive(LightOptions.MOB_DISTANCE.defaultValue());
                }
                assertEquals(expected, switches.value(setting.id()), file + ": " + setting.id());
            }
        }
    }

    @Test
    void idsWithoutARowAreKept() {
        assertNull(switches.value("someday.enabled"));
        change("someday.enabled", true);
        assertTrue(on("someday.enabled"));
        assertNull(switches.defaultValue("someday.enabled"));
        change("someday.enabled", null);
        assertNull(switches.value("someday.enabled"));
    }

    @Test
    void theRendererIsToldOnceForEachChange() {
        int[] told = {0};
        switches.onChange(() -> told[0]++);
        switches.change(Map.of("skyLights.enabled", new JsonPrimitive(true), "fauxPbr.enabled", new JsonPrimitive(true)));
        assertEquals(1, told[0]);
        LightOptions.FLICKER.set(0.1F);
        assertEquals(2, told[0]);
    }

    @Test
    void statesOfTheRendererShowOnItsRows() {
        PartState[] state = {new PartState.Unavailable("no ray tracing here")};
        boolean[] retried = {false};
        switches.report(Part.RAY_TRACING, () -> state[0]);
        try {
            assertEquals(new RowState.Unavailable("no ray tracing here"), LiteLightsOptions.LIGHTING_MODE.choiceState(LightingMode.RAY_TRACED));
            assertTrue(LiteLightsOptions.LIGHTING_MODE.state().editable());
            state[0] = new PartState.RestartNeeded("restart");
            assertTrue(LiteLightsOptions.LIGHTING_MODE.choiceState(LightingMode.RAY_TRACED).editable());
            state[0] = new PartState.Failed("broke", () -> retried[0] = true);
            assertInstanceOf(RowState.Failed.class, LightOptions.TRACED_MOST.state());
            LightOptions.TRACED_MOST.feature().retry();
            assertTrue(retried[0]);
        } finally {
            LightOptions.TRACED_MOST.feature().stateFrom(null);
        }
    }

    @Test
    void mobsCanFailWhileTorchesKeepTheirRays() {
        switches.report(Part.RAY_TRACED_MOBS, () -> new PartState.Failed("broke", () -> { }));
        try {
            assertInstanceOf(RowState.Failed.class, Feature.of(LightOptions.TRACED_MOBS_FEATURE).state());
            assertEquals(RowState.READY, LightOptions.TRACED_MOST.feature().state());
        } finally {
            Feature.of(LightOptions.TRACED_MOBS_FEATURE).stateFrom(null);
        }
    }

    @Test
    void reliefAndShineSayWhatFailedOnTheirOwnRows() {
        switches.report(Part.RELIEF, () -> new PartState.Failed("rejected", () -> { }));
        switches.report(Part.RELIEF_EDGES, () -> PartState.READY);
        switches.report(Part.SHINE, () -> PartState.READY);
        try {
            assertInstanceOf(RowState.Failed.class, LightOptions.RELIEF.state());
            assertTrue(LightOptions.RELIEF.state().editable());
            assertEquals(RowState.READY, LightOptions.SHINE.feature().state());
            assertEquals(RowState.READY, LightOptions.RELIEF_EDGES.feature().state());
        } finally {
            LightOptions.RELIEF.feature().stateFrom(null);
            LightOptions.RELIEF_EDGES.feature().stateFrom(null);
            LightOptions.SHINE.feature().stateFrom(null);
        }
    }

    @Test
    void rowsBecomeUsableWithWhatTheRendererReads() {
        assertFalse(LightOptions.BOUNCES.built());
        assertEquals(RowState.NOT_BUILT, LightOptions.BOUNCES.state());
        switches.reads(List.of("globalIllumination.mode"));
        assertFalse(LightOptions.BOUNCES.built());
        switches.reads(List.of("lighting.bounces"));
        assertTrue(LightOptions.BOUNCES.built());
        assertFalse(LightOptions.BOUNCE_RAYS.built());
        assertEquals(RoundShadows.HIDE_WHERE_REAL, LightOptions.ROUND_SHADOWS.get());
    }

    @Test
    void theSunCanOnlyBeRayTracedWhereRaysWork() {
        assertFalse(LightOptions.TRACED_SUN.conditionHolds(), "Lite is chosen");
        LiteLightsOptions.LIGHTING_MODE.set(LightingMode.RAY_TRACED);
        assertTrue(LightOptions.TRACED_SUN.conditionHolds());

        PartState[] state = {new PartState.Unavailable("no such card")};
        switches.report(Part.RAY_TRACED_SUN, () -> state[0]);
        assertEquals(new RowState.Unavailable("no such card"), LightOptions.TRACED_SUN.choiceState(TracedSun.RAY_TRACED));
        assertEquals(RowState.READY, LightOptions.TRACED_SUN.choiceState(TracedSun.REALTIME));
        state[0] = PartState.READY;
        assertEquals(RowState.READY, LightOptions.TRACED_SUN.choiceState(TracedSun.RAY_TRACED));
        assertEquals(TracedSun.REALTIME, LightOptions.TRACED_SUN.get(), "nobody gets it without choosing it");
        LightOptions.TRACED_SUN.choiceFeature(TracedSun.RAY_TRACED).stateFrom(null);
    }

    @Test
    void theOldSwitchesLeaveARayTracedSunAlone() {
        LiteLightsOptions.LIGHTING_MODE.set(LightingMode.RAY_TRACED);
        LightOptions.TRACED_SUN.set(TracedSun.RAY_TRACED);
        assertTrue(on("skyLights.enabled"));
        change("skyLights.enabled", true);
        assertEquals(TracedSun.RAY_TRACED, LightOptions.TRACED_SUN.get());
        change("skyLights.enabled", false);
        assertEquals(TracedSun.LITE, LightOptions.TRACED_SUN.get(), "its shadows stay");
        change("skyLights.enabled", true);
        assertEquals(TracedSun.REALTIME, LightOptions.TRACED_SUN.get());
    }
}
