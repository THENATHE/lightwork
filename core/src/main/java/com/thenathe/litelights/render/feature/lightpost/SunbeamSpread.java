package com.thenathe.litelights.render.feature.lightpost;

/**
 * How the ray traced sunbeams spread the steps of their walk along the line of sight over frames
 * (post/light_shafts.fsh). A pixel sends rays from every {@code frames}th step only, beginning at its turn, and
 * after that many frames it has had each step once. The turns of the pixels next to each other differ, so any
 * few of them see the whole line between them in every frame.
 */
final class SunbeamSpread {
    /** The highest value of {@code lighting.sunbeam_frames}; the shader's cap on it is the same. */
    static final int MOST_FRAMES = 10;
    /** The frames that are joined without any spreading, enough to take out the grain of the points' places. */
    private static final float JOINED_FRAMES = 12.5f;

    private SunbeamSpread() {
    }

    /** How much further in the steps a pixel is than the one below it. Beside each other they are one apart. */
    static int rowStep(int frames) {
        if (frames <= 3) {
            return 1;
        }
        return frames <= 6 ? 2 : 3;
    }

    /**
     * How far all turns are moved on in this frame: each of 0 to {@code frames - 1} once in a round, in an order that
     * jumps about. One after another, the pattern would drift over the screen as a band.
     */
    static int turn(long frame, int frames) {
        int place = (int) Math.floorMod(frame, (long) frames);
        // Its bits read backwards put numbers that follow each other far apart.
        int key = Integer.reverse(place);
        int rank = 0;
        for (int other = 0; other < frames; other++) {
            if (Integer.compareUnsigned(Integer.reverse(other), key) < 0) {
                rank++;
            }
        }
        return rank;
    }

    /** The first step a pixel sends a ray from; the shader works out the same. */
    static int firstStep(int x, int y, long frame, int frames) {
        return (x + y * rowStep(frames) + turn(frame, frames)) % frames;
    }

    /**
     * How far the history may stray from what the new frame shows around a pixel, as a share of itself. The more
     * frames, the less of the line the pixels around it see in one, and the history would lose light to every frame
     * that misses a beam, or flicker where only some do.
     */
    static float strayStill(int frames) {
        return Math.min((frames - 1) / 2.0f, 1.0f);
    }

    /** The same where the picture moves, and a history that is held to nothing would smear. Two frames see enough. */
    static float strayMoving(int frames) {
        return frames <= 2 ? 0.0f : 1.0f - 1.0f / frames;
    }

    /** The most frames joined where the picture stands still: more when each has fewer rays, for the same grain. */
    static float joinedStill(int frames) {
        return JOINED_FRAMES * (frames + 1) / 2.0f;
    }

    /** The same where it moves. Two rounds are the least that holds together, and more would only trail behind. */
    static float joinedMoving(int frames) {
        return Math.max(JOINED_FRAMES, 2.0f * frames);
    }
}
