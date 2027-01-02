package com.thenathe.lightwork.lighting.rt;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.ArrayDeque;
import java.util.Random;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

class RayPaceTest {
    private static final float FRAME = 1 / 60.0F;
    private static final float SHORT_FRAME = 1 / 260.0F;

    /** A made-up graphics card. Its results arrive {@code delay} frames late and are off by up to {@code noise}. */
    private static final class Card {
        private double fixed;
        private double perRay;
        private final int delay;
        private final double noise;
        private final Random random = new Random(5);
        private final ArrayDeque<double[]> onTheirWay = new ArrayDeque<>();
        private final RayPace pace = new RayPace();
        /** The longest frame since {@link #run} was called, without the noise. */
        private double longest;
        private long total;

        Card(double fixedMilliseconds, double perRay, int delay, double noise) {
            this.fixed = fixedMilliseconds * 1e6;
            this.perRay = perRay;
            this.delay = delay;
            this.noise = noise;
        }

        void run(int frames, float frameSeconds, RayPace.Effort effort) {
            longest = 0;
            total = 0;
            for (int frame = 0; frame < frames; frame++) {
                if (onTheirWay.size() >= delay) {
                    double[] result = onTheirWay.remove();
                    pace.measured(result[0], (int) result[1]);
                }
                int rays = pace.rays(frameSeconds, effort);
                double time = fixed + perRay * rays;
                longest = Math.max(longest, time);
                total += rays;
                onTheirWay.add(new double[] {time * (1 + (random.nextDouble() * 2 - 1) * noise), rays});
            }
        }

        @Override
        public String toString() {
            return "fixed %.1f ms, %.0f ns per ray, %d frames late, noise %.2f: %.2f ns and %.2f ms".formatted(
                    fixed / 1e6, perRay, delay, noise, pace.nanosecondsPerRay(), pace.fixedNanoseconds() / 1e6);
        }
    }

    @Test
    @DisplayName("every card leaves the minimum and settles at its allowance")
    void everyCardSettlesAtItsAllowance() {
        for (double fixed : new double[] {0, 0.2, 0.5}) {
            for (double perRay : new double[] {1, 5, 12}) {
                for (int delay : new int[] {1, 3, 8}) {
                    for (double noise : new double[] {0, 0.05}) {
                        for (RayPace.Effort effort : RayPace.Effort.values()) {
                            checkSettles(new Card(fixed, perRay, delay, noise), effort);
                        }
                    }
                }
            }
        }
    }

    private static void checkSettles(Card card, RayPace.Effort effort) {
        double allowance = effort.nanoseconds(FRAME);
        double expected = Math.min((allowance - card.fixed) / card.perRay, RayPace.MAX_RAYS);

        card.run(150, FRAME, effort);
        assertTrue(card.longest <= allowance * 1.5, () -> effort + ", too long with " + card.longest + ": " + card);
        card.run(60, FRAME, effort);
        double average = card.total / 60.0;
        assertTrue(average > expected * 0.8 && average < expected * 1.1, () -> effort + ", " + average + " not " + expected + " rays: " + card);
    }

    @Test
    @DisplayName("a fixed cost of the whole allowance doesn't hold the rays back")
    void aFixedCostOfTheWholeAllowanceDoesNotHoldRaysBack() {
        // at a high frame rate the allowance is a fraction of a millisecond, which the passes can need for themselves
        double allowance = RayPace.Effort.NORMAL.nanoseconds(SHORT_FRAME);
        for (double noise : new double[] {0, 0.05}) {
            for (double part : new double[] {1, 1.5, 2}) {
                Card card = new Card(allowance * part / 1e6, 1, 3, noise);
                card.run(300, SHORT_FRAME, RayPace.Effort.NORMAL);
                card.run(100, SHORT_FRAME, RayPace.Effort.NORMAL);
                double average = card.total / 100.0;
                assertTrue(average > allowance * 0.5 * 0.6, () -> average + ": " + card);
                assertTrue(card.longest <= card.fixed + allowance, () -> card.longest + ": " + card);
            }
        }
    }

    @Test
    @DisplayName("a card that suddenly has something else to do gets less at once")
    void aBusyCardGetsLessAtOnce() {
        Card card = new Card(0.2, 2, 2, 0);
        card.run(100, FRAME, RayPace.Effort.NORMAL);
        card.fixed *= 3;
        card.perRay *= 3;
        card.run(3, FRAME, RayPace.Effort.NORMAL);
        card.run(1, FRAME, RayPace.Effort.NORMAL);
        assertTrue(card.longest <= RayPace.Effort.NORMAL.nanoseconds(FRAME) * 1.1, () -> card.longest + ": " + card);
        card.run(150, FRAME, RayPace.Effort.NORMAL);
        assertTrue(card.longest <= RayPace.Effort.NORMAL.nanoseconds(FRAME) * 1.5, () -> card.longest + ": " + card);
    }

    @Test
    @DisplayName("a change gets its share within a few frames")
    void aChangeGetsItsShareSoon() {
        Card card = new Card(0.3, 2, 3, 0.05);
        card.run(200, FRAME, RayPace.Effort.CALM);
        card.run(20, FRAME, RayPace.Effort.URGENT);
        card.run(20, FRAME, RayPace.Effort.URGENT);
        double average = card.total / 20.0;
        assertTrue(average * card.perRay + card.fixed > RayPace.Effort.URGENT.nanoseconds(FRAME) * 0.8, () -> average + ": " + card);
    }

    @Test
    @DisplayName("a card that can't keep up stays near the least rays")
    void aCardThatCannotKeepUpStaysNearTheLeast() {
        Card card = new Card(0, 200, 3, 0.05);
        card.run(200, FRAME, RayPace.Effort.NORMAL);
        card.run(100, FRAME, RayPace.Effort.NORMAL);
        assertTrue(card.total <= RayPace.MIN_RAYS * 1.5 * 100, () -> card.total + ": " + card);
    }

    @Test
    @DisplayName("a long frame doesn't lead to a longer one")
    void aLongFrameDoesNotLeadToALongerOne() {
        for (RayPace.Effort effort : RayPace.Effort.values()) {
            assertEquals(effort.nanoseconds(0.05F), effort.nanoseconds(0.5F));
        }
    }

    @Test
    @DisplayName("one long frame among short ones gets the rays of a short one")
    void oneLongFrameGetsTheRaysOfAShortOne() {
        Card card = new Card(0.05, 2, 2, 0);
        card.run(200, SHORT_FRAME, RayPace.Effort.NORMAL);
        int usual = card.pace.rays(SHORT_FRAME, RayPace.Effort.NORMAL);
        int afterAStall = card.pace.rays(0.1F, RayPace.Effort.NORMAL);
        assertTrue(afterAStall <= usual * 1.05, () -> afterAStall + " after a stall, " + usual + " before it: " + card);

        // a game that has become slow is followed within a few frames
        int slow = 0;
        for (int frame = 0; frame < 6; frame++) {
            slow = card.pace.rays(FRAME, RayPace.Effort.NORMAL);
        }
        int most = slow;
        assertTrue(most > usual * 1.3, () -> most + " in a slow game, " + usual + " in a fast one: " + card);
    }

    @Test
    @DisplayName("few rays say nothing about the speed")
    void fewRaysSayNothingAboutTheSpeed() {
        RayPace pace = new RayPace();
        double before = pace.nanosecondsPerRay();
        pace.measured(1e6, 500);
        assertEquals(before, pace.nanosecondsPerRay());
        assertEquals(0, pace.fixedNanoseconds());
    }
}
