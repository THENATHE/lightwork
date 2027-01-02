package com.thenathe.lightwork.lighting.render;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.ArrayList;
import java.util.List;
import org.junit.jupiter.api.Test;

class LampSlotsTest {
    @Test
    void lampsThatShareNoCellShareASlot() {
        int[] slots = LampSlots.assign(List.of(new int[] {1, 2}, new int[] {3, 4}, new int[] {5}));
        assertArrayEquals(new int[] {0, 0, 0}, slots);
    }

    @Test
    void lampsThatShareACellHaveSlotsOfTheirOwn() {
        int[] slots = LampSlots.assign(List.of(new int[] {1, 2}, new int[] {2, 3}, new int[] {3, 4}, new int[] {1, 4}));
        assertNotEquals(slots[0], slots[1]);
        assertNotEquals(slots[1], slots[2]);
        assertNotEquals(slots[2], slots[3]);
        assertNotEquals(slots[0], slots[3]);
    }

    @Test
    void torchesAlongAStreetNeedFewSlots() {
        // a torch every six blocks, each reaching fourteen: no place has more than a handful
        List<int[]> lamps = new ArrayList<>();
        for (int i = 0; i < 200; i++) {
            lamps.add(LampGrid.cellsOf(i * 6 + 0.5, 64.5, 0.5, 14.0F));
        }
        int[] slots = LampSlots.assign(lamps);
        for (int i = 0; i < slots.length; i++) {
            assertTrue(slots[i] >= 0 && slots[i] < 16, "lamp " + i + " has slot " + slots[i]);
            for (int j = 0; j < i; j++) {
                if (slots[i] == slots[j]) {
                    assertTrue(sharesNoCell(lamps.get(i), lamps.get(j)), "lamps " + j + " and " + i);
                }
            }
        }
    }

    @Test
    void aLampKeepsItsSlotWhenOthersComeAndGo() {
        // the second lamp of three is gone and a new one comes first in the list
        int[] before = LampSlots.assign(List.of(new int[] {1, 2}, new int[] {2, 3}, new int[] {3, 4}));
        int[] slots = LampSlots.assign(List.of(new int[] {3}, new int[] {1, 2}, new int[] {3, 4}), new int[] {LampSlots.NONE, before[0], before[2]});
        assertEquals(before[0], slots[1]);
        assertEquals(before[2], slots[2]);
        assertNotEquals(slots[2], slots[0]);
    }

    @Test
    void aSlotThatIsTakenByNowIsNotKept() {
        int[] slots = LampSlots.assign(List.of(new int[] {1}, new int[] {1}), new int[] {5, 5});
        assertEquals(5, slots[0]);
        assertNotEquals(5, slots[1]);
        assertNotEquals(LampSlots.NONE, slots[1]);
    }

    @Test
    void theLampsPastTheLastSlotHaveNone() {
        List<int[]> lamps = new ArrayList<>();
        for (int i = 0; i < LampSlots.MOST + 3; i++) {
            lamps.add(new int[] {7});
        }
        int[] slots = LampSlots.assign(lamps);
        for (int i = 0; i < LampSlots.MOST; i++) {
            assertEquals(i, slots[i]);
        }
        for (int i = LampSlots.MOST; i < slots.length; i++) {
            assertEquals(LampSlots.NONE, slots[i]);
        }
    }

    private static boolean sharesNoCell(int[] one, int[] other) {
        for (int cell : one) {
            for (int theirs : other) {
                if (cell == theirs) {
                    return false;
                }
            }
        }
        return true;
    }

    @Test
    void lampsThatNeedASlotComeBeforeThoseThatDont() {
        // every slot of the place was taken by lamps that can do without one, and then a torch is placed
        List<int[]> lamps = new ArrayList<>();
        int[] before = new int[LampSlots.MOST + 1];
        lamps.add(new int[] {1});
        before[0] = LampSlots.NONE;
        for (int i = 1; i <= LampSlots.MOST; i++) {
            lamps.add(new int[] {1});
            before[i] = i - 1;
        }
        int[] slots = LampSlots.assign(lamps, before, 1);
        assertEquals(0, slots[0]);
        assertEquals(LampSlots.NONE, slots[1]);
        assertEquals(1, slots[2], "the others keep theirs");
    }
}
