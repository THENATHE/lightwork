package com.thenathe.lightwork.render.gridrays;

import java.util.List;
import java.util.Random;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class MoverDirectionsTest {
    private static final float AROUND = 0.75f;
    private static final float REACH = 16.0f;

    /** As lightwork_grid_lamp_faces_movers decides for a place that lies that way from its lamp. */
    private static boolean faces(MoverDirections.Seen seen, float x, float y, float z) {
        return Math.sqrt(x * x + y * y + z * z) >= seen.nearest() && (seen.directions() >>> MoverDirections.placeOf(x, y, z) & 1L) != 0L;
    }

    /** Whether the way from the lamp to a place passes within {@code around} of the box. */
    private static boolean passes(MoverBoxes.Box box, float[] lamp, float[] place, float around) {
        for (int step = 0; step <= 200; step++) {
            float along = step / 200.0f;
            float x = lamp[0] + (place[0] - lamp[0]) * along;
            float y = lamp[1] + (place[1] - lamp[1]) * along;
            float z = lamp[2] + (place[2] - lamp[2]) * along;
            if (x >= box.minX() - around && x <= box.maxX() + around && y >= box.minY() - around && y <= box.maxY() + around
                    && z >= box.minZ() - around && z <= box.maxZ() + around) {
                return true;
            }
        }
        return false;
    }

    @Test
    void everyWayPastAMobHasItsBit() {
        Random random = new Random(11);
        // a cow, a ghast, and something long and flat
        List<MoverBoxes.Box> kinds = List.of(new MoverBoxes.Box(0.0f, 0.0f, 0.0f, 0.9f, 1.4f, 0.9f), new MoverBoxes.Box(0.0f, 0.0f, 0.0f, 4.0f, 4.0f, 4.0f),
            new MoverBoxes.Box(0.0f, 0.0f, 0.0f, 8.0f, 1.0f, 3.0f));
        int passing = 0;
        for (int round = 0; round < 300; round++) {
            MoverBoxes.Box kind = kinds.get(round % kinds.size());
            float x = random.nextFloat() * 24.0f - 12.0f;
            float y = random.nextFloat() * 16.0f - 8.0f;
            float z = random.nextFloat() * 24.0f - 12.0f;
            MoverBoxes.Box box = new MoverBoxes.Box(x, y, z, x + kind.maxX(), y + kind.maxY(), z + kind.maxZ());
            float[] lamp = {random.nextFloat() * 4.0f, random.nextFloat() * 4.0f, random.nextFloat() * 4.0f};
            MoverDirections.Seen seen = MoverDirections.seenFrom(List.of(box), lamp[0], lamp[1], lamp[2], AROUND, REACH);
            for (int ray = 0; ray < 200; ray++) {
                float[] place = {lamp[0] + random.nextFloat() * 32.0f - 16.0f, lamp[1] + random.nextFloat() * 32.0f - 16.0f, lamp[2] + random.nextFloat() * 32.0f - 16.0f};
                // no lamp lights a place further away than it shines
                double away = Math.sqrt(Math.pow(place[0] - lamp[0], 2) + Math.pow(place[1] - lamp[1], 2) + Math.pow(place[2] - lamp[2], 2));
                if (away <= REACH && passes(box, lamp, place, AROUND)) {
                    passing++;
                    assertTrue(faces(seen, place[0] - lamp[0], place[1] - lamp[1], place[2] - lamp[2]), "a way past a mob without its bit");
                }
            }
        }
        assertTrue(passing > 1000, "the rounds have ways past mobs: " + passing);
    }

    @Test
    void aSmallMobLeavesMostWaysFree() {
        MoverBoxes.Box cow = new MoverBoxes.Box(8.0f, 0.0f, 0.0f, 8.9f, 1.4f, 0.9f);
        MoverDirections.Seen seen = MoverDirections.seenFrom(List.of(cow), 0.5f, 0.5f, 0.5f, AROUND, REACH);
        int parts = Long.bitCount(seen.directions());
        assertTrue(parts >= 1 && parts <= 8, "parts of the directions with a cow eight blocks away: " + parts);
        assertTrue(faces(seen, 9.0f, 0.2f, 0.0f));
        assertTrue(!faces(seen, 3.0f, 0.2f, 0.0f), "nearer to the lamp than the cow");
        assertTrue(!faces(seen, -9.0f, 0.0f, 0.0f));
        assertTrue(!faces(seen, 0.0f, 0.0f, 9.0f));
    }

    @Test
    void aMobOutOfReachOrAroundTheLampIsNoneOrAll() {
        MoverBoxes.Box far = new MoverBoxes.Box(40.0f, 0.0f, 0.0f, 41.0f, 2.0f, 1.0f);
        assertEquals(MoverDirections.NOTHING, MoverDirections.seenFrom(List.of(far), 0.5f, 0.5f, 0.5f, AROUND, REACH));
        MoverBoxes.Box around = new MoverBoxes.Box(0.0f, 0.0f, 0.0f, 1.0f, 2.0f, 1.0f);
        assertEquals(MoverDirections.EVERYWHERE, MoverDirections.seenFrom(List.of(around), 0.5f, 0.5f, 0.5f, AROUND, REACH));
        assertEquals(MoverDirections.NOTHING, MoverDirections.seenFrom(List.of(), 0.5f, 0.5f, 0.5f, AROUND, REACH));
    }
}
