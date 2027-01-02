package com.thenathe.lightwork.engine.client;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.ArrayList;
import java.util.List;
import java.util.Random;
import net.minecraft.util.RandomSource;
import net.minecraft.util.random.WeightedRandom;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

class ExplosionsTest {
    private record Blast(int weight) {
    }

    @Test
    @DisplayName("every number picks the explosion the game would pick")
    void sameAsTheGame() {
        Random random = new Random(4);
        for (int round = 0; round < 200; round++) {
            List<Blast> blasts = new ArrayList<>();
            int total = 0;
            for (int i = random.nextInt(1, 40); i > 0; i--) {
                Blast blast = new Blast(random.nextInt(4) * random.nextInt(9));
                blasts.add(blast);
                total += blast.weight();
            }
            int[] ends = ExplosionPicker.addUp(blasts, Blast::weight);
            for (int selection = 0; selection < total; selection++) {
                assertSame(WeightedRandom.getWeightedItem(blasts, selection, Blast::weight).orElseThrow(), blasts.get(ExplosionPicker.find(ends, selection)));
            }
        }
    }

    @Test
    @DisplayName("the random numbers that follow stay the same, and a new tick's explosions are added up anew")
    void randomNumbers() {
        ExplosionPicker picker = new ExplosionPicker();
        for (int seed = 1; seed < 20; seed++) {
            RandomSource ours = RandomSource.create(seed);
            RandomSource vanilla = RandomSource.create(seed);
            List<Blast> blasts = List.of(new Blast(seed), new Blast(0), new Blast(20 - seed));
            picker.start();
            for (int i = 0; i < 50; i++) {
                assertEquals(WeightedRandom.getRandomItem(vanilla, blasts, 20, Blast::weight), picker.pick(ours, blasts, 20, Blast::weight));
            }
            assertEquals(vanilla.nextLong(), ours.nextLong());
        }
    }

    @Test
    @DisplayName("as many explosions as set are heard each tick")
    void sounds() {
        ExplosionSounds sounds = new ExplosionSounds();
        assertTrue(sounds.isHeard(10, 2));
        assertTrue(sounds.isHeard(10, 2));
        assertFalse(sounds.isHeard(10, 2));
        assertTrue(sounds.isHeard(11, 2));
        // a world joined later may be younger
        assertTrue(sounds.isHeard(3, 1));
        assertFalse(sounds.isHeard(3, 1));
    }
}
