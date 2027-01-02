package com.thenathe.lightwork.engine.client;

import com.thenathe.lightwork.engine.core.CheckMode;
import com.thenathe.lightwork.engine.core.Counter;
import java.util.Collection;
import java.util.Comparator;
import java.util.List;
import java.util.function.Supplier;
import net.minecraft.world.scores.Objective;
import net.minecraft.world.scores.PlayerScoreEntry;
import org.jspecify.annotations.Nullable;

/**
 * The scores of the sidebar, in order. The game collects and sorts every score of the objective each frame, even on servers
 * with thousands of them, to show fifteen. It still goes through what it gets from here, which is quick once in order.
 */
public final class SidebarCache {
    /** The order of the game's sidebar. */
    static final Comparator<PlayerScoreEntry> ORDER = Comparator.comparing(PlayerScoreEntry::value).reversed()
            .thenComparing(PlayerScoreEntry::owner, String.CASE_INSENSITIVE_ORDER);

    private static final Counter REUSED = Counter.of("client.sidebar_cache.reused");
    private static final Counter SORTED = Counter.of("client.sidebar_cache.sorted");

    private @Nullable Objective objective;
    private int changes;
    private List<PlayerScoreEntry> scores = List.of();

    public Collection<PlayerScoreEntry> get(Objective wanted, Supplier<Collection<PlayerScoreEntry>> vanilla) {
        if (!ClientRows.SIDEBAR_CACHE.isActive() || !(wanted.getScoreboard() instanceof CountedScoreboard counted)) {
            forget();
            return vanilla.get();
        }
        if (wanted != objective || counted.lightwork$changes() != changes) {
            SORTED.add();
            scores = inOrder(vanilla.get());
            objective = wanted;
            changes = counted.lightwork$changes();
            return scores;
        }
        REUSED.add();
        return CheckMode.isOn() ? CheckMode.compare(ClientRows.SIDEBAR_CACHE, "the sidebar", scores, () -> inOrder(vanilla.get())) : scores;
    }

    /** Drops the last world's scoreboard as well. */
    public void forget() {
        objective = null;
        scores = List.of();
    }

    static List<PlayerScoreEntry> inOrder(Collection<PlayerScoreEntry> scores) {
        return scores.stream().filter(score -> !score.isHidden()).sorted(ORDER).toList();
    }
}
