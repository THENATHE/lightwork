package com.thenathe.lightwork.engine.core;

import java.util.Map;
import java.util.Objects;
import java.util.TreeMap;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.LongAdder;
import java.util.function.BiPredicate;
import java.util.function.Supplier;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * Does the work of an optimization both ways and compares. The first difference is logged with its cause and turns the
 * optimization off until the next start, and the game gets its own answer. Turned on with {@code check_mode}.
 *
 * <pre>
 * if (CheckMode.isOn()) {
 *     return CheckMode.compare(ROW, "the friends list", remembered, () -> vanillaFriends());
 * }
 * return remembered;
 * </pre>
 */
public final class CheckMode {
    /** How often answers were compared, and how often they were different. */
    public record Tally(long checked, long different) {
    }

    private static final class Counts {
        private final LongAdder checked = new LongAdder();
        private final LongAdder different = new LongAdder();
    }

    private static final Logger LOGGER = LoggerFactory.getLogger("Lightwork engine");
    private static final Map<String, Counts> COUNTS = new ConcurrentHashMap<>();
    /** Not volatile, as this is read in hot code and a moment's delay does no harm. */
    private static boolean isOn;

    private CheckMode() {
    }

    public static boolean isOn() {
        return isOn;
    }

    static void follow(Setting<Boolean> setting) {
        isOn = setting.get();
        setting.onChange(() -> isOn = setting.get());
    }

    /** {@code what} says in the log what was compared. */
    public static <T> T compare(Optimization row, String what, T ours, Supplier<T> vanilla) {
        return compare(row, what, ours, vanilla, Objects::equals);
    }

    /** For answers without an {@code equals} that fits. */
    public static <T> T compare(Optimization row, String what, T ours, Supplier<T> vanilla, BiPredicate<T, T> isSame) {
        Counts counts = COUNTS.computeIfAbsent(row.id(), id -> new Counts());
        T expected = vanilla.get();
        counts.checked.increment();
        if (isSame.test(ours, expected)) {
            return ours;
        }
        counts.different.increment();
        if (row.isActive()) {
            LOGGER.error("Check mode: {} was different for {}. Vanilla: {}, ours: {}", what, row.id(), expected, ours);
            row.fail("check mode found a difference in " + what);
        }
        return expected;
    }

    /** What was compared since the start, by the id of the row. */
    public static Map<String, Tally> tallies() {
        Map<String, Tally> tallies = new TreeMap<>();
        COUNTS.forEach((id, counts) -> tallies.put(id, new Tally(counts.checked.sum(), counts.different.sum())));
        return tallies;
    }
}
