package com.thenathe.lightwork.lighting.rt;

import java.util.Arrays;

/**
 * How many rays fit into a frame. Graphics cards differ by a factor of twenty in how fast they trace, so this goes by the
 * time that the rays of earlier frames took and gives them a part of the frame.
 *
 * <p>Part of that time has nothing to do with the number of rays: starting the passes, and waking a card that had little to
 * do. Counted as if rays took it, a few rays look slow, so the next frame gets few again and light takes minutes to settle.
 * That's why a line is fitted through the last results, which tells {@code fixed + perRay * rays} apart.
 */
final class RayPace {
    static final int MIN_RAYS = 20_000;
    static final int MAX_RAYS = 2_000_000;

    /** Nanoseconds per ray, a guess for a slow card until there is a result. */
    private static final double FIRST_GUESS = 12;
    private static final double FASTEST = 0.01;
    /** Fewer rays than this are lost in the time of everything else. */
    private static final int WORTH_MEASURING = 15_000;

    private static final int SAMPLES = 64;
    /** What a result counts next to the one after it. */
    private static final double FADING = 0.95;
    /** How far the numbers of rays have to be spread, as a part of their average, for a line through them to mean something. */
    private static final double MIN_SPREAD = 0.1;

    /** A result that is off by more than this means that the card has got slower or faster, and older ones are worthless. */
    private static final double CHANGED = 1.5;

    /** How much further than the most rays of late the next frame can go. */
    private static final double GROWTH = 1.5;
    /**
     * What rays always get of their time, even if the fixed part has used it up. That part is paid in every frame until all
     * is done, so getting there sooner costs less than going on with next to nothing.
     */
    private static final double RAYS_SHARE = 0.5;
    /** The frames that tell how long a frame takes these days. */
    private static final int FRAMES = 9;

    enum Effort {
        /** For light that changes slowly by itself, which goes on for as long as the sun moves, and for land that comes into reach. */
        CALM(0.07F, 1.2F),
        NORMAL(0.12F, 2.0F),
        /** For what the player has just changed, which is soon done. */
        URGENT(0.25F, 4.0F);

        /** The part of the frame that rays can have. */
        private final float share;
        private final float maxMilliseconds;

        Effort(float share, float maxMilliseconds) {
            this.share = share;
            this.maxMilliseconds = maxMilliseconds;
        }

        double nanoseconds(float frameSeconds) {
            return Math.min(frameSeconds * 1000 * share, maxMilliseconds) * 1.0e6;
        }
    }

    private final double[] sampleTimes = new double[SAMPLES];
    private final int[] sampleRays = new int[SAMPLES];
    private int samples;

    private double fixedNanoseconds;
    private double nanosecondsPerRay = FIRST_GUESS;
    private boolean isProbing;

    private final float[] frameTimes = new float[FRAMES];
    private final float[] sortedFrameTimes = new float[FRAMES];
    private int frames;

    double nanosecondsPerRay() {
        return nanosecondsPerRay;
    }

    double fixedNanoseconds() {
        return fixedNanoseconds;
    }

    /** Takes the result of one frame, with the rays of that same frame. */
    void measured(double nanoseconds, int rays) {
        if (rays >= WORTH_MEASURING && nanoseconds > 0) {
            double change = samples == 0 ? 1 : nanoseconds / (fixedNanoseconds + nanosecondsPerRay * rays);
            if (change > CHANGED || change < 1 / CHANGED) {
                fixedNanoseconds *= change;
                nanosecondsPerRay *= change;
                samples = 0;
            }
            sampleTimes[samples % SAMPLES] = nanoseconds;
            sampleRays[samples % SAMPLES] = rays;
            samples++;
            fit();
        }
    }

    private void fit() {
        double weights = 0;
        double averageRays = 0;
        double averageTime = 0;
        double weight = 1;
        for (int age = 0; age < Math.min(samples, SAMPLES); age++, weight *= FADING) {
            int sample = (samples - 1 - age) % SAMPLES;
            weights += weight;
            averageRays += weight * sampleRays[sample];
            averageTime += weight * sampleTimes[sample];
        }
        averageRays /= weights;
        averageTime /= weights;

        double variance = 0;
        double covariance = 0;
        weight = 1;
        for (int age = 0; age < Math.min(samples, SAMPLES); age++, weight *= FADING) {
            int sample = (samples - 1 - age) % SAMPLES;
            double difference = sampleRays[sample] - averageRays;
            variance += weight * difference * difference;
            covariance += weight * difference * (sampleTimes[sample] - averageTime);
        }

        if (Math.sqrt(variance / weights) >= averageRays * MIN_SPREAD) {
            nanosecondsPerRay = Math.clamp(covariance / variance, FASTEST, Math.max(averageTime / averageRays, FASTEST));
            fixedNanoseconds = Math.max(averageTime - nanosecondsPerRay * averageRays, 0);
        } else {
            // about the same number every time, which says nothing about how the time is made up
            fixedNanoseconds = Math.min(fixedNanoseconds, averageTime);
            nanosecondsPerRay = Math.max((averageTime - fixedNanoseconds) / averageRays, FASTEST);
        }
    }

    int rays(float frameSeconds, Effort effort) {
        double allowance = effort.nanoseconds(usualFrame(frameSeconds));
        double slowdown = slowdown();
        double timeForRays = Math.max(allowance - fixedNanoseconds * slowdown, allowance * RAYS_SHARE);
        int rays = (int) Math.min(timeForRays / (nanosecondsPerRay * slowdown), mostRaysNext());
        if (rays <= MIN_RAYS) {
            // Where everything seems too slow, more rays in every other frame show whether it is them
            isProbing = !isProbing;
            return isProbing ? (int) (MIN_RAYS * GROWTH) : MIN_RAYS;
        }
        return rays;
    }

    /**
     * The time that most frames took lately, with this one. A single long frame among short ones, as when chunks arrive, isn't
     * how fast the game runs: its share in rays would make the frame after it a long one, too.
     */
    private float usualFrame(float frameSeconds) {
        frameTimes[frames++ % FRAMES] = frameSeconds;
        int known = Math.min(frames, FRAMES);
        System.arraycopy(frameTimes, 0, sortedFrameTimes, 0, known);
        Arrays.sort(sortedFrameTimes, 0, known);
        return sortedFrameTimes[known / 2];
    }

    /** How much longer the last result took than expected. Something else may be keeping the card busy from now on. */
    private double slowdown() {
        if (samples == 0) {
            return 1;
        }
        int last = (samples - 1) % SAMPLES;
        return Math.max(sampleTimes[last] / (fixedNanoseconds + nanosecondsPerRay * sampleRays[last]), 1);
    }

    private double mostRaysNext() {
        if (samples == 0) {
            return MAX_RAYS;
        }
        int most = 0;
        for (int sample = 0; sample < Math.min(samples, SAMPLES); sample++) {
            most = Math.max(most, sampleRays[sample]);
        }
        return Math.min(most * GROWTH, MAX_RAYS);
    }
}
