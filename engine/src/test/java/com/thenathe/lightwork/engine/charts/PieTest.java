package com.thenathe.lightwork.engine.charts;

import static org.junit.jupiter.api.Assertions.assertEquals;

import org.junit.jupiter.api.Test;

class PieTest {
    private static final double INSIDE = 0.999;

    /** A half to the right of the middle of the front, a quarter at the upper left and one at the lower left. */
    private final Pie pie = Pie.of(new double[] {4.0, 2.0, 2.0}, 8.0);

    @Test
    void findsEverySliceAllTheWayRound() {
        Pie uneven = Pie.of(new double[] {40.0, 25.0, 20.0, 9.0, 5.5, 0.5}, 100.0);
        for (int index = 0; index < uneven.slices().size(); index++) {
            Pie.Slice slice = uneven.slices().get(index);
            for (double part = 0.01; part < 1.0; part += 0.07) {
                double share = slice.begin() + (slice.end() - slice.begin()) * part;
                for (double outwards : new double[] {0.05, 0.5, INSIDE}) {
                    assertEquals(index, uneven.sliceAt(Pie.acrossAt(share) * outwards, Pie.downAt(share) * outwards), "share " + share);
                }
            }
        }
    }

    @Test
    void theBackIsFlattenedLikeTheFront() {
        assertEquals(0, pie.sliceAt(1.0, -52.0));
        assertEquals(-1, pie.sliceAt(1.0, -53.0));
        assertEquals(1, pie.sliceAt(-1.0, -52.0));
        // inside the round plate, but not once it is tilted
        assertEquals(-1, pie.sliceAt(80.0, 80.0));
    }

    @Test
    void theRimBelongsToTheSliceAboveIt() {
        for (double share : new double[] {0.02, 0.1, 0.2, 0.8, 0.9, 0.98}) {
            int slice = pie.sliceAt(Pie.acrossAt(share) * INSIDE, Pie.downAt(share) * INSIDE);
            assertEquals(slice, pie.sliceAt(Pie.acrossAt(share), Pie.downAt(share) + 1.0), "top of the rim at " + share);
            assertEquals(slice, pie.sliceAt(Pie.acrossAt(share), Pie.downAt(share) + Pie.THICKNESS - 0.5), "bottom of the rim at " + share);
            assertEquals(-1, pie.sliceAt(Pie.acrossAt(share), Pie.downAt(share) + Pie.THICKNESS + 0.5), "below the rim at " + share);
        }
    }

    @Test
    void thereIsNoRimBehind() {
        assertEquals(-1, pie.sliceAt(Pie.acrossAt(0.4), Pie.downAt(0.4) - 1.0));
    }

    @Test
    void besideThePieIsNothing() {
        assertEquals(-1, pie.sliceAt(Pie.RADIUS + 1.0, 0.0));
        assertEquals(-1, pie.sliceAt(-Pie.RADIUS - 1.0, 5.0));
        assertEquals(-1, Pie.NONE.sliceAt(0.0, 0.0));
        assertEquals(-1, Pie.of(new double[0], 0.0).sliceAt(0.0, 0.0));
    }

    @Test
    void whatIsMissingFromTheWholeStaysOpen() {
        Pie half = Pie.of(new double[] {50.0}, 100.0);
        assertEquals(0, half.sliceAt(50.0, 0.0));
        assertEquals(-1, half.sliceAt(-50.0, 0.0));
    }
}
