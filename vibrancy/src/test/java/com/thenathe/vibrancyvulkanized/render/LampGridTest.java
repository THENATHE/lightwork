package com.thenathe.vibrancyvulkanized.render;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Random;
import org.junit.jupiter.api.Test;

class LampGridTest {
    private record Lamp(double x, double y, double z, float radius) {
        boolean reaches(double x, double y, double z) {
            double distanceX = x - this.x;
            double distanceY = y - this.y;
            double distanceZ = z - this.z;
            return distanceX * distanceX + distanceY * distanceY + distanceZ * distanceZ <= (radius + 0.1) * (radius + 0.1);
        }
    }

    private static LampGrid build(List<Lamp> lamps) {
        LampGrid grid = new LampGrid();
        grid.build(lamps.stream().map(lamp -> LampGrid.cellsOf(lamp.x, lamp.y, lamp.z, lamp.radius)).toList());
        return grid;
    }

    @Test
    void nothingIsFoundWithoutLamps() {
        assertEquals(0, build(List.of()).lampsAt(3, 70, -5).length);
    }

    @Test
    void everyLampIsFoundWhereItReaches() {
        Random random = new Random(7);
        List<Lamp> lamps = new ArrayList<>();

        for (int index = 0; index < 400; index++) {
            lamps.add(new Lamp(random.nextDouble(-200, 200), random.nextDouble(-64, 100), random.nextDouble(-30_000_000, -29_999_600), random.nextFloat(1, 16)));
        }

        LampGrid grid = build(lamps);

        for (int sample = 0; sample < 20_000; sample++) {
            double x = random.nextDouble(-220, 220);
            double y = random.nextDouble(-80, 120);
            double z = random.nextDouble(-30_000_020, -29_999_580);
            int[] found = grid.lampsAt(x, y, z);

            for (int index = 0; index < lamps.size(); index++) {
                int lamp = index;
                assertTrue(!lamps.get(index).reaches(x, y, z) || Arrays.stream(found).anyMatch(other -> other == lamp));
            }
        }
    }

    @Test
    void noneIsLeftOutHoweverManyThereAre() {
        List<Lamp> lamps = new ArrayList<>();

        for (int index = 0; index < 1000; index++) {
            lamps.add(new Lamp(4.5, 64.5, 4.5, 14));
        }

        int[] found = build(lamps).lampsAt(5, 65, 5);
        assertEquals(1000, found.length);
        assertEquals(1000, Arrays.stream(found).distinct().count());
    }

    @Test
    void cellsOutOfReachAreEmpty() {
        LampGrid grid = build(List.of(new Lamp(4, 64, 4, 7)));
        assertEquals(1, grid.lampsAt(4, 71, 4).length);
        assertEquals(0, grid.lampsAt(4, 80, 4).length);
        assertEquals(0, grid.lampsAt(-9, 64, 4).length);
    }

    @Test
    void theTableIsAtMostHalfFull() {
        List<Lamp> lamps = new ArrayList<>();

        for (int index = 0; index < 300; index++) {
            lamps.add(new Lamp(index * 20, 64, 0, 16));
        }

        LampGrid grid = build(lamps);
        int[] table = grid.getTable();
        int used = 0;

        for (int place = 1; place < table.length; place += 2) {
            used += table[place] == 0 ? 0 : 1;
        }

        assertTrue(used * 4 <= table.length);
        assertEquals(table.length / 2, 1 << Integer.SIZE - grid.getShift());
    }
}
