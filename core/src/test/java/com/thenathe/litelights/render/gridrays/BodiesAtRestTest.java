package com.thenathe.litelights.render.gridrays;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.ArrayList;
import java.util.List;
import org.junit.jupiter.api.Test;

class BodiesAtRestTest {
    private final BodiesAtRest bodies = new BodiesAtRest();

    private static MoverBoxes.Body wolfAt(float x, float z, float yaw) {
        MoverBoxes.Box whole = new MoverBoxes.Box(x - 0.3f, 64.0f, z - 0.3f, x + 0.3f, 64.85f, z + 0.3f);
        return new MoverBoxes.Body(whole, MoverShapes.fourLegged(whole, yaw));
    }

    @Test
    void aMobIsAtRestOnceEveryKeptAnswerIsNewerThanItsLastStep() {
        for (int frame = 1; frame <= MoversLately.FRAMES; frame++) {
            MoverBoxes.Body wolf = wolfAt(3.0f, 5.0f, 0.0f);
            bodies.add(List.of(wolf), 0, 0, 0);
            assertEquals(frame < MoversLately.FRAMES, bodies.hasMoved(wolf), "frame " + frame);
        }
        MoverBoxes.Body stepped = wolfAt(3.1f, 5.0f, 0.0f);
        bodies.add(List.of(stepped), 0, 0, 0);
        assertTrue(bodies.hasMoved(stepped));
    }

    @Test
    void turningOnTheSpotIsMovingToo() {
        for (int frame = 0; frame < 20; frame++) {
            bodies.add(List.of(wolfAt(3.0f, 5.0f, 0.0f)), 0, 0, 0);
        }
        MoverBoxes.Body turned = wolfAt(3.0f, 5.0f, 40.0f);
        bodies.add(List.of(turned), 0, 0, 0);
        assertTrue(bodies.hasMoved(turned));
    }

    @Test
    void theCameraWalkingOnMovesNoMob() {
        MoverBoxes.Body wolf = null;
        for (int frame = 0; frame < 20; frame++) {
            wolf = wolfAt(3.0f - frame, 5.0f, 0.0f);
            bodies.add(List.of(wolf), frame, 0, 0);
        }
        assertFalse(bodies.hasMoved(wolf));
    }

    @Test
    void theGroupsOfThoseThatMovedAreMarked() {
        List<MoverBoxes.Body> crowd = new ArrayList<>();
        for (int i = 0; i < 20; i++) {
            float x = i * 6.0f;
            MoverBoxes.Box box = new MoverBoxes.Box(x, 0.0f, 0.0f, x + 0.6f, 1.0f, 0.6f);
            crowd.add(i < 2 ? new MoverBoxes.Body(box, MoverShapes.fourLegged(box, 0.0f)) : MoverBoxes.Body.of(box));
        }
        // 18 single boxes in three groups, then one for each of the two in parts
        assertEquals(0L, pack(crowd, List.of()).moved());
        assertEquals(0b11111L, pack(crowd, crowd).moved());
        assertEquals(0b10000L, pack(crowd, List.of(crowd.get(1))).moved());
        assertEquals(1, Long.bitCount(pack(crowd, List.of(crowd.get(7))).moved()));
    }

    private static MoverBoxes.Packed pack(List<MoverBoxes.Body> crowd, List<MoverBoxes.Body> moved) {
        return MoverBoxes.packBodies(crowd, moved::contains, true, true, 0.0f, 1.0f, 0.0f);
    }
}
