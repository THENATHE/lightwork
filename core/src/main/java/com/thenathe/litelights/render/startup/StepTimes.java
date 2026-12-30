package com.thenathe.litelights.render.startup;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.TimeUnit;
import java.util.function.LongSupplier;
import java.util.function.Supplier;
import net.minecraft.util.profiling.ProfilerFiller;
import net.minecraft.util.profiling.metrics.MetricCategory;
import org.jspecify.annotations.Nullable;

/**
 * Takes down how long each step of one frame took, by the names the game, Lightwork and other mods give their work in the
 * profiler. For a frame or a few seconds of them: every step costs two readings of the clock.
 */
final class StepTimes implements ProfilerFiller {
    private final LongSupplier clock;
    private Step root = new Step("", null);
    private Step current = root;

    StepTimes(LongSupplier clock) {
        this.clock = clock;
    }

    /** One name at one place among the others. */
    private static final class Step {
        private final String path;
        private final @Nullable Step outer;
        private final Map<String, Step> inner = new LinkedHashMap<>();
        private long startedNanos;
        private long totalNanos;

        private Step(String path, @Nullable Step outer) {
            this.path = path;
            this.outer = outer;
        }

        private Step inner(String name) {
            return inner.computeIfAbsent(name, added -> new Step(path.isEmpty() ? added : path + " > " + added, this));
        }

        /** Without what has a name of its own inside it. */
        private long ownNanos() {
            return totalNanos - inner.values().stream().mapToLong(step -> step.totalNanos).sum();
        }

        private void addTo(List<Step> steps) {
            steps.add(this);
            inner.values().forEach(step -> step.addTo(steps));
        }
    }

    @Override
    public void startTick() {
        root = new Step("", null);
        root.startedNanos = clock.getAsLong();
        current = root;
    }

    /** Also ends what somebody forgot to. */
    @Override
    public void endTick() {
        long now = clock.getAsLong();
        for (Step step = current; step != null; step = step.outer) {
            step.totalNanos += now - step.startedNanos;
        }
        current = root;
    }

    @Override
    public void push(String name) {
        current = current.inner(name);
        current.startedNanos = clock.getAsLong();
    }

    @Override
    public void push(Supplier<String> name) {
        push(name.get());
    }

    @Override
    public void pop() {
        if (current.outer != null) {
            current.totalNanos += clock.getAsLong() - current.startedNanos;
            current = current.outer;
        }
    }

    @Override
    public void popPush(String name) {
        pop();
        push(name);
    }

    @Override
    public void popPush(Supplier<String> name) {
        popPush(name.get());
    }

    long totalNanos() {
        return root.totalNanos;
    }

    /** The steps that took longest by themselves, the longest first, and how much is in all the others together. */
    String longest(int most, long atLeastNanos) {
        List<Step> steps = new ArrayList<>();
        root.inner.values().forEach(step -> step.addTo(steps));
        List<Step> longest = steps.stream()
            .filter(step -> step.ownNanos() >= atLeastNanos)
            .sorted(Comparator.comparingLong(Step::ownNanos).reversed())
            .limit(most)
            .toList();
        StringBuilder text = new StringBuilder();
        long rest = root.totalNanos;
        for (Step step : longest) {
            rest -= step.ownNanos();
            text.append(TimeUnit.NANOSECONDS.toMillis(step.ownNanos())).append(" ms ").append(step.path).append("; ");
        }
        return text.append(TimeUnit.NANOSECONDS.toMillis(rest)).append(" ms in everything else").toString();
    }

    @Override
    public void markForCharting(MetricCategory category) {
    }

    @Override
    public void incrementCounter(String name, int amount) {
    }

    @Override
    public void incrementCounter(Supplier<String> name, int amount) {
    }
}
