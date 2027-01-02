package com.thenathe.lightwork.engine.terrain;

import com.thenathe.lightwork.api.VulkanOnly;
import it.unimi.dsi.fastutil.longs.Long2IntMap;
import it.unimi.dsi.fastutil.longs.Long2IntOpenHashMap;
import it.unimi.dsi.fastutil.longs.LongArrayList;
import it.unimi.dsi.fastutil.longs.LongCollection;
import it.unimi.dsi.fastutil.longs.LongIterator;
import it.unimi.dsi.fastutil.longs.LongList;
import it.unimi.dsi.fastutil.longs.LongOpenHashSet;
import it.unimi.dsi.fastutil.longs.LongSet;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.LevelLoadingScreen;
import net.minecraft.client.multiplayer.ClientLevel;
import org.jspecify.annotations.Nullable;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * Chunks that have arrived whole but that the near renderer was never told of. Nothing is drawn there, and the land behind them
 * isn't built either, as Sodium only builds what it can reach through its neighbours. With ScalableLux that happens to a block of
 * chunks in many a first world of a game, never in a later one. They are handed to the renderer once more.
 *
 * <p>A chunk that just arrived is unknown for a frame as well, so it counts only when two looks in a row find it missing. Each is
 * handed over {@value #MOST_TRIES} times at most in one world, whatever comes of it.
 */
public final class MissingChunks {
    private static final Logger LOGGER = LoggerFactory.getLogger("Lightwork engine");
    private static final int TICKS_BETWEEN = 20;
    /** They go missing in the first second of a world, so a minute is plenty. */
    private static final int LOOKS = 60;
    private static final int MOST_TRIES = 2;

    /** What there is to ask and to tell the near renderer. Chunks are as {@code ChunkPos.pack} gives them. */
    interface NearRenderer {
        /** The chunks that have arrived with their light and their neighbours, and so should be drawn. */
        LongCollection complete();

        boolean knows(long chunk);

        void add(long chunk);
    }

    private @Nullable ClientLevel level;
    private int ticks;
    private LongSet missingBefore = new LongOpenHashSet();
    private final Long2IntMap tries = new Long2IntOpenHashMap();

    /** Looks at the world that is open as if it had just been joined. */
    public void startAgain() {
        level = null;
    }

    public void tick(Minecraft client) {
        if (!TerrainRows.MISSING_CHUNKS.isActive() || VulkanOnly.switchedOff()) {
            return;
        }
        if (client.level != level) {
            begin(client.level);
        }
        // behind the loading screen no land is drawn yet, and Sodium only takes in new chunks when it is
        if (level == null || client.gui.screen() instanceof LevelLoadingScreen || ticks >= LOOKS * TICKS_BETWEEN || ++ticks % TICKS_BETWEEN != 0) {
            return;
        }
        try {
            NearRenderer renderer = SodiumChunks.of(level);
            int added = renderer == null ? 0 : look(renderer);
            if (added > 0) {
                LOGGER.info("Had {} chunks built that were still missing {} s after the world was joined, as happens with ScalableLux", added, ticks / 20);
            }
        } catch (LinkageError | RuntimeException problem) {
            TerrainRows.MISSING_CHUNKS.fail(problem.toString());
        }
    }

    private void begin(@Nullable ClientLevel joined) {
        level = joined;
        ticks = 0;
        missingBefore.clear();
        tries.clear();
    }

    /** Hands over what was missing at the last look and still is. Returns how many chunks that were. */
    int look(NearRenderer renderer) {
        LongSet missing = new LongOpenHashSet();
        LongList toAdd = new LongArrayList();
        for (LongIterator chunks = renderer.complete().iterator(); chunks.hasNext(); ) {
            long chunk = chunks.nextLong();
            if (renderer.knows(chunk)) {
                continue;
            }
            missing.add(chunk);
            if (missingBefore.contains(chunk) && tries.get(chunk) < MOST_TRIES) {
                toAdd.add(chunk);
            }
        }
        missingBefore = missing;
        for (long chunk : toAdd) {
            tries.put(chunk, tries.get(chunk) + 1);
            renderer.add(chunk);
        }
        return toAdd.size();
    }
}
