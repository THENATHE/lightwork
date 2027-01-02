package com.thenathe.lightwork.engine.world.entity;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Random;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

class NearestFirstTest {
    private record Mob(int id, double distance) {
    }

    @Test
    @DisplayName("the order is the game's, also between mobs that are equally far away")
    void sameOrder() {
        for (int seed = 0; seed < 300; seed++) {
            Random random = new Random(seed);
            List<Mob> mobs = new ArrayList<>();
            for (int i = random.nextInt(120); i > 0; i--) {
                double distance = random.nextInt(20) == 0 ? Double.NaN : random.nextInt(30) - 0.0;
                mobs.add(new Mob(i, distance));
            }
            List<Mob> expected = new ArrayList<>(mobs);
            expected.sort(Comparator.comparingDouble(Mob::distance));
            NearestFirst.sort(mobs, Mob::distance);
            assertEquals(expected, mobs);
        }
    }
}
