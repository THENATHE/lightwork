package com.thenathe.litelights.config;

import com.thenathe.litelights.config.LightOptions.MobShadowMethod;
import com.thenathe.litelights.config.LightOptions.TracedSun;
import com.thenathe.litelights.config.LiteLightsOptions.LightingMode;
import com.thenathe.litelights.config.LiteLightsOptions.SunbeamQuality;
import java.nio.file.Path;
import java.util.List;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** "Fully ray traced sun and moon": when it can be switched on, and which shadow maps and rows are left with it. */
class TracedEverywhereTest {
    @TempDir
    static Path folder;

    @BeforeEach
    void traceTheSun() {
        UnifiedConfig.loadOptions(folder);
        LiteLightsOptions.LIGHTING_MODE.set(LightingMode.RAY_TRACED);
        LightOptions.TRACED_SUN.set(TracedSun.RAY_TRACED);
    }

    @AfterEach
    void putBack() {
        ShadowReach.setRenderDistance(12);
        UnifiedConfig.putBack();
    }

    /** Rows that say something about a shadow map, and go with the last of them. */
    private static List<Option<?>> rowsOfMaps() {
        return List.of(LiteLightsOptions.SHADOW_DETAIL, LiteLightsOptions.SHADOWS_TO_LAND_EDGE, LiteLightsOptions.SHADOW_OFFSET, LiteLightsOptions.SHADOW_GLIDE,
                LightOptions.REDRAWS, LightOptions.MOVING_REDRAWS);
    }

    private static boolean isOn() {
        return LightingPlan.tracesEverything(OptionValues.LIVE);
    }

    @Test
    void isOffUntilItIsChosen() {
        assertFalse(LightOptions.SUN_TRACED_EVERYWHERE.get());
        assertFalse(isOn());
        assertTrue(LightingPlan.drawsSunMap(OptionValues.LIVE), "beside the usual rays there is a map");
    }

    @Test
    void onlyARayTracedSunCanHaveIt() {
        LightOptions.SUN_TRACED_EVERYWHERE.set(true);
        assertTrue(LightOptions.SUN_TRACED_EVERYWHERE.active());
        assertTrue(isOn());

        LightOptions.TRACED_SUN.set(TracedSun.REALTIME);
        assertFalse(LightOptions.SUN_TRACED_EVERYWHERE.active());
        assertFalse(isOn());

        LightOptions.TRACED_SUN.set(TracedSun.RAY_TRACED);
        for (LightingMode mode : LightingMode.values()) {
            LiteLightsOptions.LIGHTING_MODE.set(mode);
            assertEquals(mode == LightingMode.RAY_TRACED, LightOptions.SUN_TRACED_EVERYWHERE.active(), mode.name());
            assertEquals(mode == LightingMode.RAY_TRACED, isOn(), mode.name());
        }
    }

    @Test
    void leavesNoMapToSetUp() {
        for (Option<?> option : rowsOfMaps()) {
            assertTrue(option.active(), option.id());
        }
        LightOptions.SUN_TRACED_EVERYWHERE.set(true);
        assertFalse(LightingPlan.drawsSunMap(OptionValues.LIVE));
        for (Option<?> option : rowsOfMaps()) {
            assertFalse(option.active(), option.id());
        }
        assertTrue(LiteLightsOptions.SHADOW_REACH.active(), "it says how far rays go");
    }

    @Test
    void whatNeedsAMapHasRaysAndKeepsItsOwnChoice() {
        LightOptions.RAYS_AT_EDGES.set(true);
        LightOptions.SUN_RAYS_AT_EDGES.set(true);
        LightOptions.MOBS_TRACED.set(MobShadowMethod.SHADOW_MAPS);
        LiteLightsOptions.SUNBEAM_QUALITY.set(SunbeamQuality.HIGH);

        LightOptions.SUN_TRACED_EVERYWHERE.set(true);
        assertFalse(LightOptions.RAYS_AT_EDGES.effective());
        assertFalse(LightOptions.SUN_RAYS_AT_EDGES.effective());
        assertEquals(MobShadowMethod.RAY_TRACED, LightOptions.MOBS_TRACED.effective());
        assertEquals(SunbeamQuality.RAY_TRACED, LiteLightsOptions.SUNBEAM_QUALITY.effective());

        LightOptions.SUN_TRACED_EVERYWHERE.set(false);
        assertTrue(LightOptions.RAYS_AT_EDGES.effective());
        assertTrue(LightOptions.SUN_RAYS_AT_EDGES.effective());
        assertEquals(MobShadowMethod.SHADOW_MAPS, LightOptions.MOBS_TRACED.effective());
        assertEquals(SunbeamQuality.HIGH, LiteLightsOptions.SUNBEAM_QUALITY.effective());
    }

    @Test
    void shadowsEndWithTheLoadedWorldOnlyWhereThereIsNoMap() {
        LiteLightsOptions.SHADOW_REACH.set(320);
        ShadowReach.setRenderDistance(12);
        assertEquals(320, ShadowReach.fadedOut(OptionValues.LIVE));

        LightOptions.SUN_TRACED_EVERYWHERE.set(true);
        assertEquals(192, ShadowReach.fadedOut(OptionValues.LIVE));
        assertEquals(192, ShadowReach.ofMap(OptionValues.LIVE));
        ShadowReach.setRenderDistance(32);
        assertEquals(320, ShadowReach.fadedOut(OptionValues.LIVE));
    }

    @Test
    void goesAsFarAsTheLandWhereShadowsDid() {
        LiteLightsOptions.SHADOWS_TO_LAND_EDGE.set(true);
        ShadowReach.setRenderDistance(16);
        int withMap = ShadowReach.fadedOut(OptionValues.LIVE);

        LightOptions.SUN_TRACED_EVERYWHERE.set(true);
        assertFalse(LiteLightsOptions.SHADOWS_TO_LAND_EDGE.active(), "there is no map for it to stretch");
        assertEquals(withMap, ShadowReach.fadedOut(OptionValues.LIVE));
        assertTrue(ShadowReach.ofMap(OptionValues.LIVE) >= 16 * 16);
    }

    @Test
    void isMarkedAsTheMostExpensive() {
        assertEquals(Cost.HIGH, LightOptions.SUN_TRACED_EVERYWHERE.cost());
    }
}
