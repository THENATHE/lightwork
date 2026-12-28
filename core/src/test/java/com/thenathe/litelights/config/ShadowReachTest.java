package com.thenathe.litelights.config;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.nio.file.Path;
import java.util.concurrent.atomic.AtomicInteger;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

/** Shadows as far as the land, and what it makes of Shadow distance. */
class ShadowReachTest {
    @TempDir
    static Path folder;

    @BeforeAll
    static void loadOptions() {
        UnifiedConfig.loadOptions(folder);
    }

    @AfterEach
    void putBack() {
        ShadowReach.setRenderDistance(12);
        UnifiedConfig.putBack();
        RequiredMod.pretend(id -> true);
    }

    @Test
    void withoutItShadowDistanceIsAllThatCounts() {
        assertTrue(LiteLightsOptions.SHADOWS_TO_LAND_EDGE.get(), "on for everyone who doesn't switch it off");
        LiteLightsOptions.SHADOWS_TO_LAND_EDGE.set(false);
        for (int chunks : new int[] {2, 12, 32}) {
            ShadowReach.setRenderDistance(chunks);
            assertEquals(Math.min(192, chunks * 16 + 16), ShadowReach.ofLand(OptionValues.LIVE), "no further than there is land to cast them");
            assertEquals(192, ShadowReach.fadedOut(OptionValues.LIVE));
        }
        assertInstanceOf(RowState.Ready.class, LiteLightsOptions.SHADOW_REACH.state());
    }

    @ParameterizedTest
    @ValueSource(ints = {2, 5, 8, 12, 16, 24, 32})
    void allLandCastsShadowsAndNoneOfItIsWhereTheyFade(int chunks) {
        LiteLightsOptions.SHADOWS_TO_LAND_EDGE.set(true);
        ShadowReach.setRenderDistance(chunks);
        // the camera can be anywhere in its chunk
        int landEnds = chunks * 16 + 16;
        assertTrue(ShadowReach.ofLand(OptionValues.LIVE) >= landEnds);
        assertTrue(ShadowReach.fadedOut(OptionValues.LIVE) * 0.9 >= landEnds, "far shadows start where the land ends");
    }

    @Test
    void shadowDistanceShowsWhatItFollowsAndKeepsItsOwnValue() {
        LiteLightsOptions.SHADOW_REACH.set(128);
        LiteLightsOptions.SHADOWS_TO_LAND_EDGE.set(true);
        ShadowReach.setRenderDistance(16);
        assertInstanceOf(RowState.Forced.class, LiteLightsOptions.SHADOW_REACH.state());
        assertFalse(LiteLightsOptions.SHADOW_REACH.editable());
        assertEquals(256, LiteLightsOptions.SHADOW_REACH.effective());
        assertEquals(128, LiteLightsOptions.SHADOW_REACH.value());
        LiteLightsOptions.SHADOWS_TO_LAND_EDGE.set(false);
        assertEquals(128, LiteLightsOptions.SHADOW_REACH.effective());
        assertTrue(LiteLightsOptions.SHADOW_REACH.editable());
    }

    @Test
    void aServersShorterViewIsFollowedAndEveryoneIsTold() {
        AtomicInteger told = new AtomicInteger();
        VibrancySwitches switches = new VibrancySwitches();
        switches.onChange(told::incrementAndGet);
        LiteLightsOptions.SHADOWS_TO_LAND_EDGE.set(true);
        int before = told.get();
        assertTrue(ShadowReach.setRenderDistance(6));
        assertFalse(ShadowReach.setRenderDistance(6));
        LiteLightsConfig.registry().followedChanged(LiteLightsOptions.SHADOW_REACH);
        assertEquals(before + 1, told.get());
        assertEquals(6 * 16 + 16, switches.sharedShadows().sunReach());
    }

    /** An update leaves the distance as it was, and what the file says about the map that is gone. */
    @Test
    void anUpdateKeepsTheDistance() {
        UnifiedConfig player = new UnifiedConfig(folder).write(LiteLightsConfig.FILE_NAME,
            "{\"schema\": 11, \"options\": {\"shadows.reach\": 256, \"shadows.detail\": \"sharpest\"}}").start();
        assertEquals(256, LiteLightsOptions.SHADOW_REACH.value());
        assertFalse(LiteLightsOptions.SHADOWS_TO_LAND_EDGE.get());
        ShadowReach.setRenderDistance(32);
        assertEquals(256, ShadowReach.ofLand(OptionValues.LIVE));
        assertEquals(256, ShadowReach.fadedOut(OptionValues.LIVE));
        player.file.save();
        assertEquals("sharpest", player.options().get("shadows.detail").getAsString());
    }
}
