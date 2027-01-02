package com.thenathe.lightwork.engine.world.entity;

import java.util.Arrays;
import java.util.Comparator;
import java.util.List;
import java.util.function.ToDoubleFunction;

/** Sorts by distance and works out each distance once. The game does it twice for every pair that it compares. */
public final class NearestFirst {
    private record Ranked<T>(T value, double distance) {
    }

    private NearestFirst() {
    }

    /** The same order as a sort with {@link Comparator#comparingDouble}, also for equal distances. */
    public static <T> void sort(List<T> values, ToDoubleFunction<? super T> distance) {
        int count = values.size();
        if (count < 2) {
            return;
        }
        @SuppressWarnings("unchecked")
        Ranked<T>[] ranked = new Ranked[count];
        for (int i = 0; i < count; i++) {
            T value = values.get(i);
            ranked[i] = new Ranked<>(value, distance.applyAsDouble(value));
        }
        Arrays.sort(ranked, Comparator.comparingDouble(Ranked::distance));
        for (int i = 0; i < count; i++) {
            values.set(i, ranked[i].value());
        }
    }
}
