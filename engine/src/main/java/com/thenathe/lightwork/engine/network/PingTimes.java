package com.thenathe.lightwork.engine.network;

/** The server's average of how long a player's answers take, which counts a new answer for a quarter. */
public final class PingTimes {
    private PingTimes() {
    }

    /** {@code leftAt} is when the question left the server, or 0 if that isn't known. */
    public static long askedAt(long writtenAt, long leftAt) {
        return leftAt == 0 ? writtenAt : Math.max(writtenAt, leftAt);
    }

    /** Before the first answer there is no average. The game takes 0 for it, and shows a quarter of the real ping at first. */
    public static int averageSoFar(int average, int time) {
        return average == 0 ? time : average;
    }
}
