package com.thenathe.litelights.render.feature.farterrain.land;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

class FlightHoldTest {
    private final FlightHold hold = new FlightHold();

    /** Flies on for a while, a frame every 50 ms, and returns whether the fill was held at the end. */
    private boolean fly(double blocksPerSecond, long from, long millis) {
        boolean held = false;
        for (long at = 0; at <= millis; at += 50) {
            held = hold.step(x += blocksPerSecond * 0.05, 0.0, 0, from + at);
        }
        return held;
    }

    private double x;

    @Test
    void onlyFastFlightHoldsTheFill() {
        assertFalse(fly(5.6, 10_000, 3_000), "sprinting");
        assertFalse(fly(11.0, 20_000, 3_000), "flying in creative");
        assertTrue(fly(33.0, 30_000, 3_000), "gliding");
        assertTrue(fly(0.0, 33_050, 1_000), "a moment after");
        assertFalse(fly(0.0, 34_100, 3_000));
    }

    @Test
    void aTeleportIsNoFlight() {
        hold.step(0.0, 0.0, 0, 10_000);
        assertFalse(hold.step(5_000.0, 0.0, 0, 10_600));
    }

    @Test
    void manyChunksWaitingHoldIt() {
        assertFalse(hold.step(0.0, 0.0, FlightHold.MANY_WAITING - 1, 10_000));
        assertTrue(hold.step(0.0, 0.0, FlightHold.MANY_WAITING, 10_050));
        assertTrue(hold.step(0.0, 0.0, 0, 11_000));
        assertFalse(hold.step(0.0, 0.0, 0, 10_050 + FlightHold.LINGER_MILLIS));
    }
}
