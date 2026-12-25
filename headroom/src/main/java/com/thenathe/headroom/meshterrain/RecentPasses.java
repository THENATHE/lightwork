package com.thenathe.headroom.meshterrain;

import java.util.concurrent.TimeUnit;
import java.util.function.BooleanSupplier;

/** What became of the last passes over Sodium's terrain, for the debug screen. Sodium's classes are not named here, as it is loaded without Sodium too. */
final class RecentPasses {
    enum Outcome {
        DRAWN,
        /** The camera sees no solid or cutout terrain, such as when it looks at the sky. */
        NOTHING_TO_DRAW,
        /** All of it was left to Sodium, or no pass comes this way any more. */
        NOT_DRAWN
    }

    static final RecentPasses OF_THE_GAME = new RecentPasses();

    /** Long enough that one slow frame doesn't look like a failure. */
    private static final long RECENT = TimeUnit.SECONDS.toNanos(2);
    private static final long NEVER = Long.MIN_VALUE / 2;

    // of the pass that is being recorded
    private boolean isDrawing;
    private boolean isLeaving;

    private long lastPass = NEVER;
    private long lastDrawn = NEVER;
    private long lastLeft = NEVER;

    /** A mesh shader draw was recorded. */
    void drew() {
        isDrawing = true;
    }

    /** A region was left to Sodium. */
    void left() {
        isLeaving = true;
    }

    void finish(long now) {
        lastPass = now;
        if (isDrawing) {
            lastDrawn = now;
            isDrawing = false;
        }
        if (isLeaving) {
            lastLeft = now;
            isLeaving = false;
        }
    }

    /** Sodium skips its passes while there is no terrain in view, so that has to be asked as well. */
    Outcome outcome(long now, BooleanSupplier isTerrainInView) {
        if (now - lastDrawn < RECENT) {
            return Outcome.DRAWN;
        }
        boolean hasOnlyTranslucent = now - lastPass < RECENT && now - lastLeft >= RECENT;
        return hasOnlyTranslucent || !isTerrainInView.getAsBoolean() ? Outcome.NOTHING_TO_DRAW : Outcome.NOT_DRAWN;
    }
}
