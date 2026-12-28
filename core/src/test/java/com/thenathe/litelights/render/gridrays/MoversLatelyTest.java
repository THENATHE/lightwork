package com.thenathe.litelights.render.gridrays;

import com.thenathe.litelights.api.FrameWork;
import java.util.List;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class MoversLatelyTest {
    private static final float EDGE = 0.1f;

    private static boolean faces(MoverDirections.Seen seen, float x, float y, float z) {
        return Math.sqrt(x * x + y * y + z * z) >= seen.nearest() && (seen.directions() >>> MoverDirections.placeOf(x, y, z) & 1L) != 0L;
    }

    private static MoverBoxes.Box cowAt(float x, float z) {
        return new MoverBoxes.Box(x, 64.0f, z, x + 0.9f, 65.4f, z + 0.9f);
    }

    @Test
    void aLampStillHearsOfWhereAMobWasAFewFramesAgo() {
        MoversLately lately = new MoversLately();
        // the cow runs from east of the lamp to north of it, and the camera's block changes on the way
        lately.add(List.of(cowAt(8.0f, 0.0f)), 100, 0, 100);
        lately.add(List.of(cowAt(7.0f, -9.0f)), 101, 0, 100);
        MoverDirections.Seen seen = lately.seenFrom(100.5, 64.5, 100.5, EDGE);
        assertTrue(faces(seen, 9.0f, 0.2f, 0.4f), "where the cow was");
        assertTrue(faces(seen, 8.4f, 0.2f, -9.5f), "where the cow is");
        assertTrue(!faces(seen, -9.0f, 0.2f, 0.4f));

        for (int frame = 0; frame < MoversLately.FRAMES; frame++) {
            lately.add(List.of(cowAt(7.0f, -9.0f)), 101, 0, 100);
        }
        seen = lately.seenFrom(100.5, 64.5, 100.5, EDGE);
        assertTrue(!faces(seen, 9.0f, 0.2f, 0.4f), "long after the cow has left");
        assertTrue(faces(seen, 8.4f, 0.2f, -9.5f));
    }

    /** Quarter with "Torches take turns half as often": an answer of a lamp's ray can be eight frames old. */
    @Test
    void whereAMobWasIsKeptForAWholeRoundOfEightFrames() {
        MoversLately lately = new MoversLately();
        lately.add(List.of(cowAt(8.0f, 0.0f)), 100, 0, 100);
        for (int frame = 0; frame < 8; frame++) {
            lately.add(List.of(cowAt(-1.0f, -9.0f)), 100, 0, 100);
        }
        assertTrue(faces(lately.seenFrom(100.5, 64.5, 100.5, EDGE), 9.0f, 0.2f, 0.4f), "where the cow was eight frames ago");
    }

    @Test
    void aLampFarFromEveryMobHearsOfNone() {
        MoversLately lately = new MoversLately();
        lately.add(List.of(cowAt(8.0f, 0.0f)), 100, 0, 100);
        assertEquals(MoverDirections.NOTHING, lately.seenFrom(160.5, 64.5, 100.5, EDGE));
        assertEquals(MoverDirections.NOTHING, lately.seenFrom(100.5, 120.5, 100.5, EDGE));
        assertTrue(lately.seenFrom(120.5, 64.5, 100.5, EDGE).directions() != 0L, "twelve blocks away");
        lately.clear();
        assertEquals(MoverDirections.NOTHING, lately.seenFrom(100.5, 64.5, 100.5, EDGE));
    }

    @Test
    void aMobThatStandsStillIsOneBoxHoweverTheCameraMoves() {
        MoversLately lately = new MoversLately();
        double cowX = 1003.7123;
        double cowZ = -2040.3391;
        for (int frame = 0; frame < MoversLately.FRAMES; frame++) {
            int cornerX = 990 + frame;
            long before = FrameWork.total(FrameWork.Kind.MOVER_BOXES_PLACED);
            lately.add(List.of(cowAt((float) (cowX - cornerX), (float) (cowZ + 2050))), cornerX, 0, -2050);
            assertEquals(1, FrameWork.total(FrameWork.Kind.MOVER_BOXES_PLACED) - before, "frame " + frame);
        }
    }
}
