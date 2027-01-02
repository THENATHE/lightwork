package com.thenathe.lightwork.engine.client;

import static org.junit.jupiter.api.Assertions.assertEquals;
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
    @DisplayName("the answer is the game's for any place, on the screen or off it, with few elements and with many")
    void findsWhatTheGameFinds() {
        Random random = new Random(8);
        int[] answers = new int[2];
        for (int round = 0; round < 400; round++) {
            LayerList<Element> layer = new LayerList<>();
            for (int i = random.nextInt(round % 4 == 0 ? 300 : 20); i > 0; i--) {
                layer.add(new Element(random.nextInt(9) == 0 ? null : rectangle(random)));
            }
            for (int i = 0; i < 100; i++) {
                ScreenRectangle place = rectangle(random);
                boolean isCovered = search(layer, place);
                assertEquals(isCovered, layer.reaches(place), () -> place + " in " + layer);
                answers[isCovered ? 1 : 0]++;
            }
        }
        assertTrue(answers[0] > 5000 && answers[1] > 5000, answers[0] + " free, " + answers[1] + " covered");
    }

    private static boolean search(List<Element> layer, ScreenRectangle place) {
        return layer.stream().anyMatch(element -> element.bounds() != null && element.bounds().intersects(place));
    }

    @Test
    @DisplayName("once an element was replaced or taken out, only a free place is known without a search")
    void searchesAfterChanges() {
        Element element = new Element(new ScreenRectangle(100, 100, 10, 10));
        ScreenRectangle free = new ScreenRectangle(200, 100, 10, 10);
        for (int change = 0; change < 3; change++) {
            LayerList<Element> layer = new LayerList<>();
            layer.add(element);
            assertTrue(LayerList.isCovered(element.bounds(), layer, () -> false), "no search needed");
            switch (change) {
                case 0 -> layer.set(0, new Element(null));
                case 1 -> layer.removeFirst();
                default -> {
                    layer.clear();
                    layer.add(new Element(null));
                }
            }
            assertFalse(LayerList.isCovered(element.bounds(), layer, () -> search(layer, element.bounds())));
            assertFalse(LayerList.isCovered(free, layer, () -> true));
        }
    }

    private static ScreenRectangle rectangle(Random random) {
        return switch (random.nextInt(12)) {
            case 0 -> new ScreenRectangle(0, 0, 3000, 1600);
            case 1 -> new ScreenRectangle(random.nextInt(3000), random.nextInt(1600), 0, 9);
            case 2 -> new ScreenRectangle(random.nextInt(-200, 3000), random.nextInt(-200, 1600), random.nextInt(900), random.nextInt(400));
            default -> new ScreenRectangle(random.nextInt(-200, 3000), random.nextInt(-200, 1600), random.nextInt(200), random.nextInt(20));
        };
    }

    @Test
    @DisplayName("elements count however they came into the list")
    void everyWayIn() {
        Element element = new Element(new ScreenRectangle(100, 100, 10, 10));
        ScreenRectangle place = new ScreenRectangle(104, 104, 2, 2);
        LayerList<Element> layer = new LayerList<>();
        assertFalse(layer.reaches(place));
        layer.addAll(List.of(element));
        assertTrue(layer.reaches(place));
        layer = new LayerList<>();
        layer.addFirst(element);
        assertTrue(layer.reaches(place));
        layer = new LayerList<>();
        layer.add(new Element(null));
        layer.set(0, element);
        assertTrue(layer.reaches(place));
    }
}
