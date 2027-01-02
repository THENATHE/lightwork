package com.thenathe.lightwork.engine.network.client;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.List;
import java.util.Queue;
import java.util.stream.IntStream;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

class PacketBudgetTest {
    private static final long MILLISECOND = 1_000_000;
    private long now;

    /** Handles packets that take a millisecond each, the way the queue does. */
    private boolean handle(PacketBudget budget, Queue<Integer> waiting, List<Integer> handled) {
        budget.startFrame(now);
        boolean hasHandledOne = false;
        while (!waiting.isEmpty() && !(hasHandledOne && budget.isSpent(now))) {
            hasHandledOne = true;
            handled.add(waiting.poll());
            now += MILLISECOND;
        }
        return budget.finishFrame();
    }

    @Test
    @DisplayName("everything is handled in the order it arrived, with twice the time in every frame in a row")
    void keepsOrder() {
        List<Integer> packets = IntStream.range(0, 100).boxed().toList();
        Queue<Integer> waiting = new ArrayDeque<>(packets);
        List<Integer> handled = new ArrayList<>();
        List<Integer> perFrame = new ArrayList<>();
        PacketBudget budget = new PacketBudget();
        boolean isAnyLeft = true;
        while (isAnyLeft) {
            int before = handled.size();
            isAnyLeft = handle(budget, waiting, handled);
            perFrame.add(handled.size() - before);
        }
        assertEquals(packets, handled);
        assertEquals(List.of(4, 8, 16, 32, 40), perFrame);
    }

    @Test
    @DisplayName("a frame that got through everything puts the budget back")
    void startsOver() {
        PacketBudget budget = new PacketBudget();
        Queue<Integer> waiting = new ArrayDeque<>(IntStream.range(0, 6).boxed().toList());
        assertTrue(handle(budget, waiting, new ArrayList<>()));
        assertFalse(handle(budget, waiting, new ArrayList<>()));
        waiting.addAll(IntStream.range(0, 6).boxed().toList());
        assertTrue(handle(budget, waiting, new ArrayList<>()));
        assertEquals(2, waiting.size());
    }

    @Test
    @DisplayName("a server that never stops sending is caught up with in the end")
    void catchesUp() {
        PacketBudget budget = new PacketBudget();
        for (int frame = 0; frame < 7; frame++) {
            budget.startFrame(now);
            now += 1000 * MILLISECOND;
            assertTrue(budget.isSpent(now));
            assertTrue(budget.finishFrame());
        }
        budget.startFrame(now);
        assertFalse(budget.isSpent(now + 5000 * MILLISECOND));
    }
}
