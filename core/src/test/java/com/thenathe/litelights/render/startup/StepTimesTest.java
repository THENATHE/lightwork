package com.thenathe.litelights.render.startup;

import static org.junit.jupiter.api.Assertions.assertEquals;

import org.junit.jupiter.api.Test;

class StepTimesTest {
    private static final long MILLI = 1_000_000L;
    private long now;
    private final StepTimes steps = new StepTimes(() -> now);

    private void pass(long millis) {
        now += millis * MILLI;
    }

    @Test
    void namesTheLongestStepsByWhatIsTheirOwn() {
        steps.startTick();
        pass(2);
        steps.push("tick");
        pass(10);
        steps.push("level");
        pass(40);
        steps.pop();
        steps.popPush("render");
        pass(20);
        steps.pop();
        steps.endTick();
        assertEquals(72 * MILLI, steps.totalNanos());
        assertEquals("40 ms tick > level; 20 ms render; 12 ms in everything else", steps.longest(2, 0));
        assertEquals("40 ms tick > level; 32 ms in everything else", steps.longest(5, 30 * MILLI));
    }

    @Test
    void addsUpAStepThatComesBack() {
        steps.startTick();
        for (int i = 0; i < 3; i++) {
            steps.push(() -> "sections");
            pass(5);
            steps.pop();
        }
        steps.endTick();
        assertEquals("15 ms sections; 0 ms in everything else", steps.longest(5, 0));
    }

    @Test
    void takesNoHarmFromStepsThatAreNotClosed() {
        steps.startTick();
        steps.pop();
        steps.push("open");
        steps.push("still open");
        pass(7);
        steps.endTick();
        assertEquals("7 ms open > still open; 0 ms in everything else", steps.longest(5, 1));
        steps.startTick();
        pass(3);
        steps.endTick();
        assertEquals("3 ms in everything else", steps.longest(5, 0));
    }
}
