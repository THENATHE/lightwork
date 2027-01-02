package com.thenathe.lightwork.engine.client;

import com.thenathe.lightwork.engine.core.Counter;

/**
 * Spreads the light of arriving chunks over more frames. The game takes a tenth of what is waiting each frame, but all of it
 * once 1,000 updates wait, which is when a frame can least afford it.
 */
public final class LightBudget {
    private static final Counter LIMITED = Counter.of("client.light_budget.frames_limited");
    /** Below this the game takes a tenth. */
    private static final int ALL_AT_ONCE = 1000;

    private LightBudget() {
    }

    /** The queue's length as the game should see it. Nothing is dropped, and a tenth each frame empties any queue in time. */
    public static int limit(int size) {
        if (size < ALL_AT_ONCE || !ClientRows.LIGHT_BUDGET.isActive()) {
            return size;
        }
        LIMITED.add();
        return ALL_AT_ONCE - 1;
    }
}
