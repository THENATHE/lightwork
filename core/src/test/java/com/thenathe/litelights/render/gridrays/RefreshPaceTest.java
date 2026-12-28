package com.thenathe.litelights.render.gridrays;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.thenathe.litelights.config.LiteLightsOptions.ShadowRefresh;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

class RefreshPaceTest {
    @ParameterizedTest
    @CsvSource({
        "EVERY_FRAME, 5.0, 1", "HALF, 5.0, 2", "QUARTER, 5.0, 4",
        "QUARTER, 16.7, 4", "HALF, 16.7, 2",
        // too slow for four frames in time, so a half in each frame
        "QUARTER, 20.0, 2", "QUARTER, 33.3, 2", "HALF, 33.3, 2",
        // and below about 28 frames a second no answer waits at all
        "QUARTER, 40.0, 1", "HALF, 40.0, 1", "EVERY_FRAME, 40.0, 1"})
    void noAnswerIsOlderThanItMayBe(ShadowRefresh chosen, double frameMillis, int frames) {
        assertEquals(frames, RefreshPace.framesFor(chosen, frameMillis));
        assertTrue(frames == 1 || frames * frameMillis <= RefreshPace.OLDEST_MILLIS);
    }

    @Test
    void everySquareHasItsTurn() {
        RefreshPace pace = new RefreshPace();
        boolean[] sun = new boolean[4];
        boolean[] lamps = new boolean[4];
        for (int frame = 0; frame < 4; frame++) {
            pace.frame(ShadowRefresh.QUARTER, 10.0);
            assertEquals(4, pace.framesForAll());
            sun[pace.turn()] = true;
            lamps[pace.lampTurn()] = true;
            assertNotEquals(pace.turn(), pace.lampTurn(), "the sun's rays and the lamps' share no square in a frame");
        }
        for (int turn = 0; turn < 4; turn++) {
            assertTrue(sun[turn] && lamps[turn], "turn " + turn);
        }
    }

    @Test
    void aSlowGameGoesBackToEveryFrame() {
        RefreshPace pace = new RefreshPace();
        for (int frame = 0; frame < 200; frame++) {
            pace.frame(ShadowRefresh.QUARTER, 50.0);
        }
        assertEquals(1, pace.framesForAll());
        assertEquals(0, pace.turn());
        assertEquals(0, pace.lampTurn());
    }

    @Test
    void aPauseDoesNotCountAsASlowGame() {
        RefreshPace pace = new RefreshPace();
        pace.frame(ShadowRefresh.QUARTER, 10.0);
        pace.frame(ShadowRefresh.QUARTER, 60_000.0);
        pace.frame(ShadowRefresh.QUARTER, 10.0);
        assertEquals(4, pace.framesForAll());
    }

    @Test
    void slowFramesInARowDoNotGetMoreWork() {
        // about the owner's frames, near the limit of four in time, with a stretch of slow ones where land arrives
        RefreshPace pace = new RefreshPace();
        for (int frame = 0; frame < 300; frame++) {
            pace.frame(ShadowRefresh.QUARTER, 15.0);
        }
        for (int stretch = 0; stretch < 20; stretch++) {
            for (int frame = 0; frame < 12; frame++) {
                pace.frame(ShadowRefresh.QUARTER, 28.0);
                assertEquals(4, pace.framesForAll(), "a slow frame has no more of the screen to do");
            }
            for (int frame = 0; frame < 36; frame++) {
                pace.frame(ShadowRefresh.QUARTER, 15.0);
                assertEquals(4, pace.framesForAll());
            }
        }
    }

    @Test
    void aGameAtTheLimitKeepsItsPace() {
        RefreshPace pace = new RefreshPace();
        int changes = 0;
        int before = 0;
        for (int frame = 0; frame < 5000; frame++) {
            // twice the work makes a frame longer, which is what kept the two going back and forth
            pace.frame(ShadowRefresh.QUARTER, (pace.framesForAll() == 4 ? 17.0 : 19.0) + Math.sin(frame * 0.05));
            changes += pace.framesForAll() == before ? 0 : 1;
            before = pace.framesForAll();
        }
        assertEquals(1, changes, "only the first frame sets it");
    }

    @Test
    void anotherChoiceCountsAtOnce() {
        RefreshPace pace = new RefreshPace();
        pace.frame(ShadowRefresh.QUARTER, 10.0);
        pace.frame(ShadowRefresh.EVERY_FRAME, 10.0);
        assertEquals(1, pace.framesForAll());
        pace.frame(ShadowRefresh.HALF, 10.0);
        assertEquals(2, pace.framesForAll());
    }
}
