package com.thenathe.litelights.render.feature.farterrain.land;

import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import org.jspecify.annotations.Nullable;

/**
 * The edge hollows of the tiles last predicted, read or meshed ({@link EdgeHollows}), each as of the revision of its
 * tile that they were worked out from ({@link LandView#meta}). The four tiles beside it ask for them as they are
 * meshed, and without them read the whole tile again. Any thread.
 */
final class HollowsKept {
    /**
     * How many go into one half: a few kilobytes for a fine tile with caves or trees at its edges, nothing for most
     * coarse ones. Once full it becomes the older half, and what was in that is forgotten and worked out again as wanted.
     */
    static final int HALF = 2_048;

    private record Kept(long revision, EdgeHollows hollows) {
    }

    private volatile Map<Long, Kept> newer = new ConcurrentHashMap<>();
    private volatile Map<Long, Kept> older = Map.of();

    @Nullable EdgeHollows get(long key, long revision) {
        Kept kept = newer.get(key);
        if (kept == null) {
            kept = older.get(key);
        }
        return kept != null && kept.revision == revision ? kept.hollows : null;
    }

    void keep(long key, long revision, EdgeHollows hollows) {
        if (newer.size() >= HALF) {
            turnOver();
        }
        newer.put(key, new Kept(revision, hollows));
    }

    private synchronized void turnOver() {
        if (newer.size() >= HALF) {
            older = newer;
            newer = new ConcurrentHashMap<>();
        }
    }
}
