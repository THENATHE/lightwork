package com.thenathe.litelights.render.gridrays;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;
import org.junit.jupiter.api.Test;

class MoverShapesTest {
    private static final MoverBoxes.Box PLAYER = new MoverBoxes.Box(-0.3f, 64.0f, -0.3f, 0.3f, 65.8f, 0.3f);
    private static final MoverBoxes.Box COW = new MoverBoxes.Box(9.55f, 70.0f, 4.55f, 10.45f, 71.4f, 5.45f);

    private static float width(MoverBoxes.Box box) {
        return box.maxX() - box.minX();
    }

    private static float depth(MoverBoxes.Box box) {
        return box.maxZ() - box.minZ();
    }

    @Test
    void aPlayerFacingSouthIsWideAtTheShouldersAndThinFromTheSide() {
        List<MoverBoxes.Box> parts = MoverShapes.upright(PLAYER, 0.0f);
        MoverBoxes.Box around = new MoverBoxes.Body(PLAYER, parts).around();
        assertEquals(1.03f, width(around), 0.01f, "arms out to the sides");
        assertEquals(0.6f, depth(around), 0.001f, "no part reaches past the box from front to back");
        for (MoverBoxes.Box part : parts.subList(0, 4)) {
            assertTrue(depth(part) < 0.3f, "legs, body and arms are thin from the side");
            assertTrue(part.minY() >= 64.0f && part.maxY() <= 65.8f);
        }
        MoverBoxes.Box head = parts.get(4);
        assertEquals(65.8f, head.maxY(), 1.0e-4f);
        assertEquals(width(head), depth(head), 1.0e-4f);
    }

    @Test
    void turnedAQuarterTheShouldersGoTheOtherWay() {
        MoverBoxes.Box around = new MoverBoxes.Body(PLAYER, MoverShapes.upright(PLAYER, 90.0f)).around();
        assertEquals(0.6f, width(around), 0.001f);
        assertEquals(1.03f, depth(around), 0.01f);
    }

    @Test
    void turnedHalfAQuarterTheArmsStepAlongTheDiagonal() {
        List<MoverBoxes.Box> parts = MoverShapes.upright(PLAYER, 45.0f);
        MoverBoxes.Box left = parts.get(1);
        MoverBoxes.Box right = parts.get(3);
        // one arm is towards less x and more z of the other, or the other way around: never side by side along an axis
        float alongX = (left.minX() + left.maxX()) - (right.minX() + right.maxX());
        float alongZ = (left.minZ() + left.maxZ()) - (right.minZ() + right.maxZ());
        assertEquals(Math.abs(alongX), Math.abs(alongZ), 1.0e-3f);
        assertTrue(Math.abs(alongX) > 0.3f);
        for (MoverBoxes.Box part : parts.subList(1, 4)) {
            assertTrue(width(part) < 0.5f, "each third of the body is narrower than the whole would be at this angle");
        }
    }

    @Test
    void aCowIsLongerThanItsBoxWithLightUnderItsBelly() {
        List<MoverBoxes.Box> parts = MoverShapes.fourLegged(COW, 0.0f);
        MoverBoxes.Box around = new MoverBoxes.Body(COW, parts).around();
        assertTrue(depth(around) > 1.3f, "the body and the head reach past the box along the way it faces");
        assertEquals(0.9f, width(around), 0.001f);
        MoverBoxes.Box head = parts.get(2);
        assertTrue(head.maxZ() > COW.maxZ(), "the head is in front, which is south at a yaw of 0");
        for (MoverBoxes.Box body : parts.subList(0, 2)) {
            assertTrue(body.minY() > 70.5f, "the body is off the ground");
        }
        MoverBoxes.Box front = parts.get(3);
        MoverBoxes.Box back = parts.get(4);
        assertEquals(70.0f, front.minY(), 1.0e-4f);
        assertTrue(front.minZ() - back.maxZ() > 0.4f, "light passes between the two pairs of legs");
    }

    @Test
    void aMobInPartsIsAGroupOfItsOwnWithAMark() {
        List<MoverBoxes.Body> bodies = List.of(
            new MoverBoxes.Body(PLAYER, MoverShapes.upright(PLAYER, 30.0f)), MoverBoxes.Body.of(COW), MoverBoxes.Body.of(PLAYER));
        MoverBoxes.Packed packed = MoverBoxes.packBodies(bodies, 0.0f, 1.0f, 0.0f);
        assertEquals(2, packed.groups());
        int boxes = MoverBoxes.GROUPS_AT;
        int parts = MoverBoxes.GROUPS_AT + MoverBoxes.GROUP_WORDS;
        assertEquals(0, packed.words()[boxes + 6]);
        assertEquals(1, packed.words()[parts + 6]);
        int real = 0;
        for (int member = 0; member < MoverBoxes.GROUP_SIZE; member++) {
            int at = parts + 8 + member * 6;
            float minX = Float.intBitsToFloat(packed.words()[at]);
            if (minX > 1.0e20f) {
                continue;
            }
            real++;
            assertTrue(Float.intBitsToFloat(packed.words()[parts]) <= minX);
            assertTrue(Float.intBitsToFloat(packed.words()[at + 3]) <= Float.intBitsToFloat(packed.words()[parts + 3]));
        }
        assertEquals(5, real);
    }

    @Test
    void onlyTheNearestMobsAreInParts() {
        List<MoverBoxes.Body> bodies = new java.util.ArrayList<>();
        for (int i = 0; i < MoverBoxes.MOST_IN_PARTS + 3; i++) {
            MoverBoxes.Box box = new MoverBoxes.Box(i * 3.0f, 0.0f, 0.0f, i * 3.0f + 0.6f, 1.8f, 0.6f);
            bodies.add(new MoverBoxes.Body(box, MoverShapes.upright(box, 0.0f)));
        }
        assertEquals(MoverBoxes.MOST_IN_PARTS + 1, MoverBoxes.packBodies(bodies, 0.0f, 1.0f, 0.0f).groups());
    }
}
