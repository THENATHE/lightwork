package com.thenathe.litelights.api;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.List;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

class ArrivalBudgetTest {
    private static final long MILLI = 1_000_000L;

    private long now = 1_000_000_000L;
    private final ArrivalBudget budget = new ArrivalBudget(() -> now);

    /** Something that came in a frame, and how long it takes. */
    private record Thing(int name, int since, long nanos) {
    }

    /** One job that goes by what came first. Returns what it did in this frame. */
    private List<Thing> work(ArrayDeque<Thing> waiting) {
        List<Thing> done = new ArrayList<>();
        if (waiting.isEmpty()) {
            return done;
        }
        try (ArrivalBudget.Part part = budget.begin(waiting.size(), waiting.getFirst().since)) {
            while (!waiting.isEmpty() && part.hasRoom()) {
                Thing thing = waiting.removeFirst();
                now += thing.nanos;
                done.add(thing);
            }
        }
        return done;
    }

    private void nextFrame() {
        now += 16 * MILLI;
        budget.frameStarted();
    }

    private void add(ArrayDeque<Thing> waiting, int from, int count, long nanos) {
        for (int i = 0; i < count; i++) {
            waiting.add(new Thing(from + i, budget.frame(), nanos));
        }
    }

    @Test
    @DisplayName("what there is time for is done in the same frame")
    void littleIsDoneAtOnce() {
        nextFrame();
        ArrayDeque<Thing> waiting = new ArrayDeque<>();
        add(waiting, 0, 20, 10_000L);
        assertEquals(20, work(waiting).size());
    }

    @Test
    @DisplayName("the rest is carried over in the order it came, and is done in time")
    void restIsCarriedOver() {
        nextFrame();
        ArrayDeque<Thing> waiting = new ArrayDeque<>();
        add(waiting, 0, 400, 50_000L);
        int expected = 0;
        int frames = 0;
        long most = 0L;
        while (!waiting.isEmpty()) {
            long started = now;
            for (Thing thing : work(waiting)) {
                assertEquals(expected++, thing.name);
                assertTrue(budget.frame() - thing.since < ArrivalBudget.MOST_FRAMES_WAITING);
            }
            most = Math.max(most, now - started);
            nextFrame();
            frames++;
        }
        assertEquals(400, expected);
        assertTrue(frames > 1 && frames <= ArrivalBudget.MOST_FRAMES_WAITING, "took " + frames);
        // 20 ms of work, of which no frame gets much more than its share
        assertTrue(most <= 20 * MILLI / ArrivalBudget.MOST_FRAMES_WAITING + 100_000L, "one frame had " + most);
    }

    @Test
    @DisplayName("nothing waits for too long, however much comes in and however little time there is")
    void nothingStarves() {
        ArrayDeque<Thing> waiting = new ArrayDeque<>();
        int name = 0;
        for (int i = 0; i < 300; i++) {
            nextFrame();
            int count = i % 7 == 0 ? 90 : i % 3;
            add(waiting, name, count, 40_000L);
            name += count;
            budget.spend(100 * MILLI);
            for (Thing thing : work(waiting)) {
                assertTrue(budget.frame() - thing.since < ArrivalBudget.MOST_FRAMES_WAITING);
            }
        }
    }

    @Test
    @DisplayName("jobs share one time, and those that come later get some of it as well")
    void jobsShare() {
        nextFrame();
        long all = budget.left();
        try (ArrivalBudget.Part part = budget.begin(1000, budget.frame())) {
            long started = now;
            for (int i = 0; i < 125; i++) {
                assertTrue(part.hasRoom(), "an eighth is done whatever the time");
            }
            while (part.hasRoom()) {
                now += 1000L;
            }
            assertEquals(all / 2, now - started, 1000L);
        }
        assertEquals(all / 2, budget.left(), 1000L);
        budget.spend(all);
        assertEquals(0L, budget.left());
    }

    @Test
    @DisplayName("the time goes by how long frames take, within limits")
    void timeGoesByTheFrames() {
        for (int i = 0; i < 400; i++) {
            now += 2 * MILLI;
            budget.frameStarted();
        }
        assertEquals(ArrivalBudget.LEAST_NANOS, budget.left());
        for (int i = 0; i < 400; i++) {
            now += 12 * MILLI;
            budget.frameStarted();
        }
        long usual = budget.left();
        assertTrue(usual > ArrivalBudget.LEAST_NANOS && usual < ArrivalBudget.MOST_NANOS);
        // a pause says nothing about the frames
        now += 5_000 * MILLI;
        budget.frameStarted();
        assertEquals(usual, budget.left());
        for (int i = 0; i < 400; i++) {
            now += 90 * MILLI;
            budget.frameStarted();
        }
        assertEquals(ArrivalBudget.MOST_NANOS, budget.left());
    }

    @Test
    @DisplayName("something that isn't done by what came first is overdue after the same number of frames")
    void overdue() {
        nextFrame();
        int since = budget.frame();
        for (int i = 0; i < ArrivalBudget.MOST_FRAMES_WAITING; i++) {
            assertFalse(budget.isOverdue(since));
            nextFrame();
        }
        assertTrue(budget.isOverdue(since));
    }
}
