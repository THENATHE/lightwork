package com.thenathe.litelights.render.gridrays;

import com.thenathe.litelights.config.LiteLightsOptions.ShadowRefresh;
import org.jspecify.annotations.Nullable;

/**
 * Shadow refresh: how many frames it takes until every square of the screen has sent new shadow rays, and whose turn
 * it is. The squares of a frame are spread evenly over the screen, and the sun's rays and the lamps' take turns in
 * each square, so every frame has the same work to do.
 *
 * <p>An answer may wait for as many frames as it takes, which is longer the slower the game runs. So the number of
 * frames is kept low enough that no answer is older than {@link #OLDEST_MILLIS}: at 60 frames a second a quarter of
 * the screen in each frame, at 30 a half, and all of it below about 28.
 *
 * <p>Fewer frames for a round are more rays in each, which must never fall on a frame that is slow for another reason.
 * So this goes by how fast the game usually runs, which a few slow frames in a row, as when land arrives, hardly
 * change; and a round only gets shorter once the game has clearly been slow ({@link #CLEARLY_LATE}) for a while.
 */
public final class RefreshPace {
    /** No answer waits longer than this for its next ray, in milliseconds: four frames at 60 a second. */
    static final double OLDEST_MILLIS = 70.0;
    /** How far the usual time of a frame follows the last one: most of the way in about a second at 60 frames a second. */
    private static final double FOLLOW = 0.03;
    /** What one frame counts for at most, against the usual one: a hitch of any length is one frame that was a little longer. */
    private static final double MOST_AGAINST_USUAL = 1.5;
    /**
     * How far past {@link #OLDEST_MILLIS} an answer may get before a round takes fewer frames. Between the two the
     * number stays what it is, or a game that runs right at the limit would go back and forth between one amount of
     * work and twice as much.
     */
    static final double CLEARLY_LATE = 1.25;
    /** For how long the game has to have been too slow for the frames of a round before there are fewer of them. */
    static final double PATIENCE_MILLIS = 2000.0;
    private static final double LONGEST_FRAME_MILLIS = 250.0;
    /**
     * {@code -Dlitelights.gridrays.paceMillis=10} goes by that time for every frame. A test client on a few slow cores
     * would otherwise send several times the rays that the same scene costs a player.
     */
    private static final double HELD_MILLIS = Double.parseDouble(System.getProperty("litelights.gridrays.paceMillis", "0"));

    private long lastFrame;
    private double usualMillis = 1000.0 / 60.0;
    private double lateForMillis;
    private @Nullable ShadowRefresh chosenLast;
    private int framesForAll = 1;
    private int turn;

    /** Once in every frame. */
    public void frame(ShadowRefresh chosen) {
        long now = System.nanoTime();
        if (lastFrame != 0L) {
            frame(chosen, HELD_MILLIS > 0.0 ? HELD_MILLIS : (now - lastFrame) / 1.0e6);
        }
        lastFrame = now;
    }

    void frame(ShadowRefresh chosen, double millisSinceLast) {
        // a pause or a loading screen says nothing about how fast the game runs
        if (millisSinceLast <= LONGEST_FRAME_MILLIS) {
            usualMillis += (Math.min(millisSinceLast, usualMillis * MOST_AGAINST_USUAL) - usualMillis) * FOLLOW;
        }

        int inTime = framesFor(chosen, usualMillis);
        if (chosen != chosenLast || inTime >= framesForAll) {
            chosenLast = chosen;
            framesForAll = inTime;
            lateForMillis = 0.0;
        } else if (framesFor(chosen, usualMillis / CLEARLY_LATE) >= framesForAll) {
            lateForMillis = 0.0;
        } else {
            lateForMillis += Math.min(millisSinceLast, usualMillis * MOST_AGAINST_USUAL);
            if (lateForMillis >= PATIENCE_MILLIS) {
                framesForAll = inTime;
                lateForMillis = 0.0;
            }
        }
        turn = (turn + 1) % framesForAll;
    }

    static int framesFor(ShadowRefresh chosen, double frameMillis) {
        int wanted = switch (chosen) {
            case EVERY_FRAME -> 1;
            case HALF -> 2;
            case QUARTER -> 4;
        };
        int inTime = (int) (OLDEST_MILLIS / Math.max(frameMillis, 0.001));
        // a half or a quarter: the pattern of squares has no thirds
        return inTime >= 4 ? wanted : Math.min(wanted, inTime >= 2 ? 2 : 1);
    }

    public int framesForAll() {
        return framesForAll;
    }

    /** Which squares send the sun's and the moon's rays in this frame. */
    public int turn() {
        return turn;
    }

    /** Which squares send the lamps' rays in this frame: others than the sun's, where there are any others. */
    public int lampTurn() {
        return (turn + framesForAll / 2) % framesForAll;
    }
}
