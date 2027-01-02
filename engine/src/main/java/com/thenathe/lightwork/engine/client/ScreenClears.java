package com.thenathe.lightwork.engine.client;

import com.thenathe.lightwork.engine.core.Counter;

/** Clears of the picture's depth that find it cleared already. */
public final class ScreenClears {
    private static final Counter SKIPPED = Counter.of("client.single_clear.skipped");

    private ScreenClears() {
    }

    public static boolean isNeeded() {
        if (!ClientRows.SINGLE_CLEAR.isActive()) {
            return true;
        }
        SKIPPED.add();
        return false;
    }
}
