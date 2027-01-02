package com.thenathe.lightwork.engine.network.client;

/**
 * How long a frame may spend on what has arrived from the server. When that wasn't enough, the next frame gets twice as much
 * and so on, so that even a server that never stops sending is caught up with after a few frames.
 */
public final class PacketBudget {
    static final long FIRST_NANOS = 4_000_000;
    /** From here on a frame handles everything, as without the budget. */
    static final long LAST_NANOS = 256_000_000;

    private long budget = FIRST_NANOS;
    private long end;
    private boolean ranOut;

    public void startFrame(long now) {
        end = now + budget;
        ranOut = false;
    }

    /** Asked before every packet that is still waiting, except for the first. */
    public boolean isSpent(long now) {
        if (budget > LAST_NANOS || now - end < 0) {
            return false;
        }
        ranOut = true;
        return true;
    }

    /** True when packets were left for the next frame. */
    public boolean finishFrame() {
        budget = ranOut ? budget * 2 : FIRST_NANOS;
        return ranOut;
    }
}
