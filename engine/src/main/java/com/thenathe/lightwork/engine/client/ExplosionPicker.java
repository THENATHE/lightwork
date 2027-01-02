package com.thenathe.lightwork.engine.client;

import com.thenathe.lightwork.engine.core.CheckMode;
import com.thenathe.lightwork.engine.core.Counter;
import java.util.Arrays;
import java.util.List;
import java.util.Optional;
import java.util.function.ToIntFunction;
import net.minecraft.util.RandomSource;
import net.minecraft.util.random.WeightedRandom;

/**
 * Picks which of a tick's explosions a particle belongs to. The game goes through the list for each of up to 512 particles.
 * This adds the weights up once and then halves the list until it has the one. The same random number gives the same pick.
 */
public final class ExplosionPicker {
    private static final Counter PICKED = Counter.of("client.explosion_particles.picked");

    private int[] ends = new int[0];

    /** Called when a tick's explosions are all known. */
    public void start() {
        ends = new int[0];
    }

    public <T> Optional<T> pick(RandomSource random, List<T> items, int total, ToIntFunction<T> weight) {
        if (ends.length != items.size()) {
            ends = addUp(items, weight);
        }
        PICKED.add();
        int selection = random.nextInt(total);
        Optional<T> picked = Optional.of(items.get(find(ends, selection)));
        if (CheckMode.isOn()) {
            return CheckMode.compare(ClientRows.EXPLOSION_PARTICLES, "which explosion a particle belongs to", picked,
                    () -> WeightedRandom.getWeightedItem(items, selection, weight), (first, second) -> first.orElse(null) == second.orElse(null));
        }
        return picked;
    }

    static <T> int[] addUp(List<T> items, ToIntFunction<T> weight) {
        int[] ends = new int[items.size()];
        int sum = 0;
        for (int i = 0; i < ends.length; i++) {
            sum += weight.applyAsInt(items.get(i));
            ends[i] = sum;
        }
        return ends;
    }

    /** The first item whose end is past the number. Items without weight share their end with the one before, and are never it. */
    static int find(int[] ends, int selection) {
        int found = Arrays.binarySearch(ends, selection + 1);
        if (found < 0) {
            return -found - 1;
        }
        while (found > 0 && ends[found - 1] == ends[found]) {
            found--;
        }
        return found;
    }
}
