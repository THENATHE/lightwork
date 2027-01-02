package com.thenathe.lightwork.engine.server.structure;

import com.mojang.datafixers.util.Pair;
import com.thenathe.lightwork.engine.core.CheckMode;
import com.thenathe.lightwork.engine.core.Counter;
import com.thenathe.lightwork.engine.mixin.server.structure.ServerLevelAccessor;
import com.thenathe.lightwork.engine.server.ServerRows;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.TimeoutException;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Holder;
import net.minecraft.core.HolderSet;
import net.minecraft.server.level.ChunkLevel;
import net.minecraft.server.level.ChunkResult;
import net.minecraft.server.level.ServerChunkCache;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.Ticket;
import net.minecraft.server.level.TicketType;
import net.minecraft.util.Util;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.chunk.ChunkAccess;
import net.minecraft.world.level.chunk.status.ChunkStatus;
import net.minecraft.world.level.levelgen.structure.Structure;
import net.minecraft.world.level.levelgen.structure.StructureCheckResult;
import net.minecraft.world.level.levelgen.structure.StructureStart;
import net.minecraft.world.level.levelgen.structure.placement.StructurePlacement;
import org.jspecify.annotations.Nullable;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * Gets everything ready that the game's own search for a structure would have to wait for: saved chunks are read and
 * calculations made on other threads, and chunks are loaded by the chunk system between ticks. It gives no answer itself.
 * Whoever wanted one asks the game when this is ready, and the game finds all it needs in its caches.
 *
 * <p>All of it runs on the server's thread, apart from {@link PresenceCache#lightwork$workOut}.
 */
public final class StructureSearch {
    /** How to search, the same as for the game's own. */
    record Request(ServerLevel level, HolderSet<Structure> structures, BlockPos origin, int radius, boolean isUnreferencedOnly) {
        @Nullable Pair<BlockPos, Holder<Structure>> askTheGame() {
            return level.getChunkSource().getGenerator().findNearestMapStructure(level, structures, origin, radius, isUnreferencedOnly);
        }
    }

    private static final Logger LOGGER = LoggerFactory.getLogger("Lightwork engine");
    private static final Counter WORKED_OUT = Counter.of("server.structure_search.worked_out");
    private static final Counter CHUNKS_ASKED_FOR = Counter.of("server.structure_search.chunks_asked_for");
    /** The game keeps a chunk for a tick after such a request. If it still got lost this often, the game may have a go. */
    private static final int MOST_REQUESTS = 20;
    /** Another mod's chunk system may never answer a request, and other searches wait for this one. */
    private static final int MOST_TICKS_WITHOUT_NEWS = 1200;

    private final Request request;
    /** Without it, the search ends at the first chunk it would have to load. */
    private final boolean mayLoadChunks;
    private final Runnable whenReady;
    private final PresenceCache known;
    private final Map<ChunkPos, ChunkAccess> chunks = new HashMap<>();
    private final Set<ChunkPos> unreadable = new HashSet<>();
    private final SearchWalk walk;
    private @Nullable ChunkPos awaitedChunk;
    private int requests;
    private int ticksWithoutNews;
    private boolean isPaused;
    private boolean isReady;

    StructureSearch(Request request, Map<StructurePlacement, Set<Holder<Structure>>> placements, Map<StructurePlacement, List<ChunkPos>> ringPositions,
                    boolean mayLoadChunks, Runnable whenReady) {
        this.request = request;
        this.mayLoadChunks = mayLoadChunks;
        this.whenReady = whenReady;
        this.known = (PresenceCache) ((ServerLevelAccessor) request.level()).lightwork$structureCheck();
        this.walk = new SearchWalk(new KnownWorld(), request.origin(), request.radius(), request.level().getChunkSource().getGeneratorState().getLevelSeed(),
                placements, ringPositions);
        known.lightwork$prepareForSearch();
    }

    public boolean isReady() {
        return isReady;
    }

    /** Goes on until something is missing, and has that fetched. */
    void goOn() {
        isPaused = false;
        ticksWithoutNews = 0;
        try {
            while (!isReady) {
                switch (walk.next()) {
                    case SearchWalk.Done done -> finish(true);
                    case SearchWalk.Pause pause -> {
                        isPaused = true;
                        return;
                    }
                    case SearchWalk.Unknown unknown -> {
                        workOut(unknown.candidates());
                        return;
                    }
                    case SearchWalk.NeedsChunk needed -> {
                        if (!mayLoadChunks) {
                            finish(false);
                            return;
                        }
                        awaitedChunk = needed.pos();
                        requests = 0;
                        loadChunk(needed.pos());
                        return;
                    }
                }
            }
        } catch (RuntimeException problem) {
            giveUp(problem);
        }
    }

    /** Once a tick. */
    void tick() {
        if (isPaused) {
            goOn();
        } else if (++ticksWithoutNews > MOST_TICKS_WITHOUT_NEWS) {
            giveUp(new TimeoutException(awaitedChunk != null ? "chunk " + awaitedChunk + " never came" : "the calculations never ended"));
        } else if (awaitedChunk != null) {
            // the ticket from asking for the chunk lasts for a tick
            request.level().getChunkSource().addTicket(new Ticket(TicketType.UNKNOWN, ChunkLevel.byStatus(ChunkStatus.STRUCTURE_STARTS)), awaitedChunk);
        }
    }

    private void workOut(List<SearchWalk.Candidate> candidates) {
        WORKED_OUT.add(candidates.size());
        List<CompletableFuture<PresenceCache.Findings>> all = candidates.stream()
                .map(candidate -> known.lightwork$workOut(candidate.chunk(), candidate.structures().stream().map(Holder::value).toList(), candidate.placement()))
                .toList();
        CompletableFuture.allOf(all.toArray(CompletableFuture[]::new)).whenComplete((nothing, problem) -> onServer(problem, () -> {
            for (CompletableFuture<PresenceCache.Findings> findings : all) {
                known.lightwork$remember(findings.join());
                if (!findings.join().isReadable()) {
                    unreadable.add(findings.join().pos());
                }
            }
            goOn();
        }));
    }

    private void loadChunk(ChunkPos pos) {
        CHUNKS_ASKED_FOR.add();
        ServerChunkCache source = request.level().getChunkSource();
        // on the server's own thread this method would wait for the chunk
        CompletableFuture.supplyAsync(() -> source.getChunkFuture(pos.x(), pos.z(), ChunkStatus.STRUCTURE_STARTS, true), Util.backgroundExecutor())
                .thenCompose(future -> future)
                .whenComplete((result, problem) -> onServer(problem, () -> receiveChunk(pos, result)));
    }

    private void receiveChunk(ChunkPos pos, ChunkResult<ChunkAccess> result) {
        ChunkAccess chunk = result.orElse(null);
        if (chunk != null) {
            awaitedChunk = null;
            chunks.put(pos, chunk);
            goOn();
        } else if (++requests < MOST_REQUESTS) {
            loadChunk(pos);
        } else {
            throw new IllegalStateException("chunk " + pos + " was not loaded: " + result.getError());
        }
    }

    private void onServer(@Nullable Throwable problem, Runnable next) {
        request.level().getServer().execute(() -> {
            if (isReady) {
                return;
            }
            if (problem != null) {
                giveUp(problem);
                return;
            }
            try {
                next.run();
            } catch (RuntimeException failure) {
                giveUp(failure);
            }
        });
    }

    /** Nobody is told, for when the server stops. */
    void cancel() {
        isReady = true;
        chunks.clear();
    }

    private void giveUp(Throwable problem) {
        LOGGER.warn("Couldn't prepare the search for a structure near {}, leaving it to the game", request.origin(), problem);
        finish(false);
    }

    private void finish(boolean isAnswerKnown) {
        if (isReady) {
            return;
        }
        isReady = true;
        awaitedChunk = null;
        chunks.clear();
        if (isAnswerKnown && CheckMode.isOn() && !request.isUnreferencedOnly()) {
            CheckMode.compare(ServerRows.STRUCTURE_SEARCH, "the nearest structure to " + request.origin(), walk.answer(), request::askTheGame);
        }
        whenReady.run();
    }

    private final class KnownWorld implements SearchWalk.World {
        @Override
        public @Nullable StructureCheckResult peek(ChunkPos pos, Structure structure, StructurePlacement placement) {
            StructureCheckResult result = known.lightwork$peek(pos, structure, placement, request.isUnreferencedOnly());
            return result == null && unreadable.contains(pos) ? StructureCheckResult.CHUNK_LOAD_NEEDED : result;
        }

        @Override
        public @Nullable Boolean hasStart(ChunkPos pos, Structure structure) {
            ChunkAccess chunk = chunks.get(pos);
            if (chunk == null) {
                return null;
            }
            StructureStart start = request.level().structureManager().getStartForStructure(structure, chunk);
            return start != null && (!request.isUnreferencedOnly() || start.canBeReferenced());
        }
    }
}
