package com.thenathe.litelights.render.gridrays;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.thenathe.litelights.api.FrameWork;
import java.util.HashSet;
import java.util.Random;
import java.util.Set;
import net.minecraft.core.BlockPos;
import org.junit.jupiter.api.Test;

class LampClearanceTest {
    /** The box around a lamp, grown to its end in one go. */
    private static int measure(int blockX, int blockY, int blockZ, LampClearance.Casts casts) {
        LampClearance.Growth growth = new LampClearance.Growth(BlockPos.asLong(blockX, blockY, blockZ));
        while (!growth.isDone()) {
            growth.next(casts);
        }
        return growth.box();
    }

    /** How far the box goes on a side, in the order the shader reads them: less and more x, then y, then z. */
    private static int reach(int box, int side) {
        return box >> side * 4 & 15;
    }

    @Test
    void aLampInARoomHasTheRoomAroundIt() {
        // walls at three blocks to each side, a floor right below and a ceiling two blocks up
        int box = measure(10, 64, -5, (x, y, z) -> Math.abs(x - 10) > 3 || Math.abs(z + 5) > 3 || y < 64 || y > 66);
        assertEquals(3, reach(box, 0));
        assertEquals(3, reach(box, 1));
        assertEquals(0, reach(box, 2));
        assertEquals(2, reach(box, 3));
        assertEquals(3, reach(box, 4));
        assertEquals(3, reach(box, 5));
    }

    @Test
    void whatStandsInTheRoomEndsTheBoxBeforeIt() {
        // a post two blocks towards more x, and nothing else anywhere
        int box = measure(0, 0, 0, (x, y, z) -> x == 2 && z == 0);
        assertEquals(1, reach(box, 1));
        assertEquals(LampClearance.MOST, reach(box, 0));
        assertEquals(LampClearance.MOST, reach(box, 3));
    }

    @Test
    void nothingInTheBoxCastsAShadow() {
        Random random = new Random(7);
        for (int round = 0; round < 200; round++) {
            Set<Long> filled = new HashSet<>();
            for (int i = 0; i < 40; i++) {
                filled.add(BlockPos.asLong(random.nextInt(31) - 15, random.nextInt(31) - 15, random.nextInt(31) - 15));
            }
            filled.remove(BlockPos.asLong(0, 0, 0));
            int box = measure(0, 0, 0, (x, y, z) -> filled.contains(BlockPos.asLong(x, y, z)));
            for (int x = -reach(box, 0); x <= reach(box, 1); x++) {
                for (int y = -reach(box, 2); y <= reach(box, 3); y++) {
                    for (int z = -reach(box, 4); z <= reach(box, 5); z++) {
                        assertFalse(filled.contains(BlockPos.asLong(x, y, z)));
                    }
                }
            }
        }
    }

    @Test
    void aLampWithSomethingOnEverySideHasNoRoom() {
        assertEquals(0, measure(0, 0, 0, (x, y, z) -> true));
    }

    @Test
    void lampsInTheOpenTakeAFewFramesAndNoFrameReadsMoreThanItsShare() {
        LampClearance clearance = new LampClearance();
        for (int lamp = 0; lamp < 6; lamp++) {
            assertEquals(0, clearance.around(lamp * 40, 70, 0));
        }
        int frames = 0;
        while (clearance.around(200, 70, 0) == 0) {
            long before = FrameWork.total(FrameWork.Kind.CLEARANCE_BLOCKS);
            clearance.update((x, y, z) -> y < 70);
            long read = FrameWork.total(FrameWork.Kind.CLEARANCE_BLOCKS) - before;
            assertTrue(read <= LampClearance.MOST_BLOCKS_PER_FRAME + 625, "read " + read);
            frames++;
        }
        assertTrue(frames > 6 && frames < 40, "took " + frames);
        assertEquals(0, reach(clearance.around(0, 70, 0), 2));
        assertEquals(LampClearance.MOST, reach(clearance.around(0, 70, 0), 3));
    }

    @Test
    void aBlockPlacedWhileTheBoxGrowsIsNotInIt() {
        LampClearance clearance = new LampClearance();
        clearance.around(0, 70, 0);
        clearance.update((x, y, z) -> false);
        assertEquals(0, clearance.around(0, 70, 0), "not done in one frame");
        clearance.blockChanged(1, 70, 0);
        for (int frame = 0; frame < 20; frame++) {
            clearance.update((x, y, z) -> x == 1 && y == 70 && z == 0);
        }
        assertEquals(0, reach(clearance.around(0, 70, 0), 1));
        assertEquals(LampClearance.MOST, reach(clearance.around(0, 70, 0), 0));
    }
}
