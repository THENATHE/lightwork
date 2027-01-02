package com.thenathe.lightwork.engine.network;

import static org.junit.jupiter.api.Assertions.assertEquals;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

class PingTimesTest {
    /** The game's own line. */
    private static int average(int average, int time) {
        return (PingTimes.averageSoFar(average, time) * 3 + time) / 4;
    }

    @Test
    @DisplayName("the first answer is the ping, and later ones count for a quarter as always")
    void startsWithTheFirst() {
        assertEquals(80, average(0, 80));
        assertEquals(90, average(80, 120));
        assertEquals(0, average(0, 0));
    }

    @Test
    @DisplayName("time in the server's queue doesn't count")
    void countsFromTheQuestion() {
        assertEquals(1045, PingTimes.askedAt(1000, 1045));
        assertEquals(1000, PingTimes.askedAt(1000, 0));
    }
}
