package com.thenathe.headroom.client;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;
import java.util.Random;
import net.minecraft.client.gui.navigation.ScreenRectangle;
import net.minecraft.client.renderer.state.gui.ScreenArea;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

class LayerListTest {
    private record Element(ScreenRectangle bounds) implements ScreenArea {
    }

    @Test
    @DisplayName("a place is never called free when an element is there, on the screen or off it")
    void neverMissesOne() {
        Random random = new Random(8);
        int free = 0;
        for (int round = 0; round < 300; round++) {
            LayerList<Element> layer = new LayerList<>();
            for (int i = random.nextInt(12); i > 0; i--) {
                layer.add(new Element(random.nextInt(9) == 0 ? null : rectangle(random)));
            }
            for (int i = 0; i < 50; i++) {
                ScreenRectangle place = rectangle(random);
                boolean isCovered = layer.stream().anyMatch(element -> element.bounds() != null && element.bounds().intersects(place));
                if (!layer.mayReach(place)) {
                    free++;
                    assertFalse(isCovered, () -> place + " in " + layer);
                }
            }
        }
        assertTrue(free > 1000, "only " + free + " found free");
    }

    private static ScreenRectangle rectangle(Random random) {
        return new ScreenRectangle(random.nextInt(-200, 1500), random.nextInt(-200, 1000), random.nextInt(200), random.nextInt(100));
    }

    @Test
    @DisplayName("elements count however they came into the list")
    void everyWayIn() {
        Element element = new Element(new ScreenRectangle(100, 100, 10, 10));
        ScreenRectangle place = new ScreenRectangle(104, 104, 2, 2);
        LayerList<Element> layer = new LayerList<>();
        assertFalse(layer.mayReach(place));
        layer.addAll(List.of(element));
        assertTrue(layer.mayReach(place));
        layer = new LayerList<>();
        layer.addFirst(element);
        assertTrue(layer.mayReach(place));
        layer = new LayerList<>();
        layer.add(new Element(null));
        layer.set(0, element);
        assertTrue(layer.mayReach(place));
    }
}
