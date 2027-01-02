package com.thenathe.lightwork.engine.network.client;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

class EarlyClicksTest {
    private final EarlyClicks clicks = new EarlyClicks();

    @Test
    @DisplayName("holding the button repeats a use in the same tick as without the early click")
    void keepsTheDelay() {
        clicks.start();
        assertTrue(clicks.isEarly());
        int delay = clicks.finish(2, EarlyClicks.DELAY_AFTER_USE);
        assertFalse(clicks.isEarly());
        // the game takes one off at the start of the tick that would have handled the click and set the delay
        assertEquals(EarlyClicks.DELAY_AFTER_USE, delay - 1);
    }

    @Test
    @DisplayName("a click that used nothing leaves the delay alone")
    void leavesTheDelay() {
        clicks.start();
        assertEquals(2, clicks.finish(2, 0));
    }

    @Test
    @DisplayName("an attack that was done at once takes the place of going on in one tick")
    void skipsOneTick() {
        clicks.noteAttack(false);
        assertTrue(clicks.goesOn(true));
        clicks.noteAttack(true);
        clicks.noteAttack(false);
        assertFalse(clicks.goesOn(true));
        assertTrue(clicks.goesOn(true));
        assertFalse(clicks.goesOn(false));
    }
}
