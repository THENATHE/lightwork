package com.thenathe.litelights.render.gridrays;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

class RecentChangesTest {
    @Test
    void withoutAChangeNoRayPassesOne() {
        assertTrue(new RecentChanges().ball(0, 0, 0)[3] < 0.0f);
    }

    @Test
    void oneBlockIsABallAroundItsMiddle() {
        RecentChanges changes = new RecentChanges();
        changes.add(10, 64, -3);
        float[] ball = changes.ball(8, 60, 0);
        assertArrayEquals(new float[] {2.5f, 4.5f, -2.5f}, new float[] {ball[0], ball[1], ball[2]});
        assertEquals(0.5f * (float) Math.sqrt(3.0) + 1.75f, ball[3], 1.0e-4f);
    }

    @Test
    void aChangeCountsUntilEverySquareHadItsTurnAndAFewFramesMore() {
        RecentChanges changes = new RecentChanges();
        changes.add(1, 2, 3);
        for (int frame = 0; frame < 7; frame++) {
            assertTrue(changes.ball(0, 0, 0)[3] > 0.0f, "frame " + frame);
            changes.endFrame(4);
        }
        assertTrue(changes.ball(0, 0, 0)[3] < 0.0f);
    }

    @Test
    void changesFarApartSendEveryRayAgain() {
        RecentChanges changes = new RecentChanges();
        changes.add(0, 64, 0);
        changes.add(200, 64, 0);
        assertEquals(1.0e6f, changes.ball(0, 0, 0)[3]);
    }

    @Test
    void tooManyChangesSendEveryRayAgainUntilTheyAreOver() {
        RecentChanges changes = new RecentChanges();
        for (int i = 0; i < 300; i++) {
            changes.add(i % 4, 64, 0);
        }
        assertEquals(1.0e6f, changes.ball(0, 0, 0)[3]);
        for (int frame = 0; frame < 4; frame++) {
            changes.endFrame(1);
        }
        assertTrue(changes.ball(0, 0, 0)[3] < 0.0f);
        changes.add(1, 1, 1);
        assertTrue(changes.ball(0, 0, 0)[3] < 10.0f);
    }
}
