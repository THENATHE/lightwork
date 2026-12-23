package com.thenathe.vibrancyvulkanized.dynamic;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.thenathe.vibrancyvulkanized.dynamic.LightChoice.Candidate;
import java.util.ArrayList;
import java.util.List;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

class LightChoiceTest {
    private static Candidate at(int id, double x, int luminance, boolean isChosen) {
        return new Candidate(id, new Glow(x, 0, 0, x, 0, 0, luminance), x, isChosen);
    }

    private static List<Integer> ids(List<Candidate> chosen) {
        return chosen.stream().map(Candidate::id).toList();
    }

    @Test
    @DisplayName("all are taken while there is room, brightest first")
    void allAreTakenWhileThereIsRoom() {
        assertEquals(List.of(2, 1, 3), ids(LightChoice.choose(List.of(at(1, 0, 14, false), at(2, 20, 15, false), at(3, 40, 7, false)), 16)));
        assertEquals(List.of(), LightChoice.choose(List.of(), 16));
    }

    @Test
    @DisplayName("the nearest and the brightest come first")
    void theNearestAndTheBrightestComeFirst() {
        var far = at(1, 30, 14, false);
        var near = at(2, 5, 14, false);
        var dim = at(3, 18, 5, false);
        assertEquals(List.of(2), ids(LightChoice.choose(List.of(far, near, dim), 1)));
        // 7 blocks further, but 9 levels brighter
        assertEquals(List.of(4, 2), ids(LightChoice.choose(List.of(far, near, dim, at(4, 25, 15, false)), 2)));
    }

    @Test
    @DisplayName("one that casts shadows isn't given up for one that is barely closer")
    void oneThatCastsShadowsIsKept() {
        assertEquals(List.of(1), ids(LightChoice.choose(List.of(at(1, 22, 14, true), at(2, 20, 14, false)), 1)));
        assertEquals(List.of(2), ids(LightChoice.choose(List.of(at(1, 32, 14, true), at(2, 20, 14, false)), 1)));
    }

    @Test
    @DisplayName("a light inside of a brighter one is left out")
    void aLightInsideOfABrighterOneIsLeftOut() {
        assertEquals(List.of(1), ids(LightChoice.choose(List.of(at(1, 0, 15, false), at(2, 2, 7, false)), 16)));
        // but not where it shines past it
        assertEquals(List.of(1, 2), ids(LightChoice.choose(List.of(at(1, 0, 15, false), at(2, 6, 7, false)), 16)));
    }

    @Test
    @DisplayName("a heap of the same is one light, whichever was there first")
    void aHeapOfTheSameIsOneLight() {
        List<Candidate> heap = new ArrayList<>();

        for (int id = 0; id < 10; id++) {
            heap.add(at(id, 10 + id * 0.05, 14, id == 7));
        }

        assertEquals(List.of(7), ids(LightChoice.choose(heap, 16)));
    }

    @Test
    @DisplayName("the light falls off evenly to nothing")
    void theLightFallsOffEvenly() {
        var glow = new Glow(1, 2, 3, 0, 0, 0, 15);
        assertEquals(15, glow.levelAt(1, 2, 3));
        assertEquals(7.5F, glow.levelAt(1, 2 + Glow.REACH / 2, 3), 1e-3F);
        assertEquals(0, glow.levelAt(1, 2, 3 - Glow.REACH - 1));
        assertTrue(glow.outshines(new Glow(1, 2, 4, 0, 0, 0, 13), 0));
        assertFalse(glow.outshines(new Glow(1, 2, 4, 0, 0, 0, 14), 0));
    }
}
