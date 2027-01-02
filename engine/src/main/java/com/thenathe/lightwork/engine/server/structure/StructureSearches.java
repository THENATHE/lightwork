package com.thenathe.lightwork.engine.server.structure;

import com.thenathe.lightwork.engine.core.Counter;
import com.thenathe.lightwork.engine.server.ServerRows;
import it.unimi.dsi.fastutil.objects.Object2ObjectArrayMap;
import it.unimi.dsi.fastutil.objects.ObjectArraySet;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Deque;
import java.util.HashMap;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.WeakHashMap;
import java.util.concurrent.CompletableFuture;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerBlockEntityEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerLifecycleEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Holder;
import net.minecraft.core.HolderSet;
import net.minecraft.core.registries.Registries;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.tags.TagKey;
import net.minecraft.util.Util;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.chunk.ChunkGeneratorStructureState;
import net.minecraft.world.level.levelgen.structure.Structure;
import net.minecraft.world.level.levelgen.structure.placement.ConcentricRingsStructurePlacement;
import net.minecraft.world.level.levelgen.structure.placement.StructurePlacement;

/** The searches that are being prepared, see {@link StructureSearch}. Only for the server's thread. */
public final class StructureSearches {
    private static final Counter IMMEDIATE = Counter.of("server.structure_search.immediate");
    private static final Counter PREPARED = Counter.of("server.structure_search.prepared");
    private static final int MOST_AT_ONCE = 4;

    private static final List<StructureSearch> RUNNING = new ArrayList<>();
    private static final Deque<StructureSearch> WAITING = new ArrayDeque<>();
    /** The game has these ready soon after a world was opened, but only gives them out to those who wait. */
    private static final Map<ChunkGeneratorStructureState, Map<StructurePlacement, List<ChunkPos>>> RINGS = new WeakHashMap<>();

    private static boolean isOpen;

    private StructureSearches() {
    }

    /** Searches are only prepared while the server runs. */
    public static void register() {
        ServerLifecycleEvents.SERVER_STARTED.register(server -> isOpen = true);
        ServerLifecycleEvents.SERVER_STOPPING.register(server -> close());
        ServerLifecycleEvents.END_DATA_PACK_RELOAD.register((server, resources, isSuccessful) -> MapSearches.forgetTables());
        ServerTickEvents.END_SERVER_TICK.register(server -> {
            tick();
            MapSearches.tick();
        });
        ServerBlockEntityEvents.BLOCK_ENTITY_LOAD.register(MapSearches::onLoad);
        ServerBlockEntityEvents.BLOCK_ENTITY_UNLOAD.register(MapSearches::onUnload);
    }

    /** Like the other one for the structures with a tag. */
    public static boolean prepare(ServerLevel level, TagKey<Structure> tag, BlockPos origin, int radius, Runnable whenReady) {
        Optional<HolderSet.Named<Structure>> structures = level.registryAccess().lookupOrThrow(Registries.STRUCTURE).get(tag);
        return structures.isEmpty() || prepare(level, structures.get(), origin, radius, whenReady);
    }

    /**
     * Gets a search ready that will load chunks where the game would. True if the game can answer without a wait now, and
     * {@code whenReady} is never run then. Otherwise it is run once that is so, or once the search turned out to be one for
     * the game alone.
     */
    public static boolean prepare(ServerLevel level, HolderSet<Structure> structures, BlockPos origin, int radius, Runnable whenReady) {
        return prepare(new StructureSearch.Request(level, structures, origin, radius, false), true, whenReady);
    }

    /** Gets as much of a search ready as is possible without loading a chunk. The world stays as it is. */
    static void prepareAhead(StructureSearch.Request request, Runnable whenReady) {
        if (prepare(request, false, whenReady)) {
            whenReady.run();
        }
    }

    private static boolean prepare(StructureSearch.Request request, boolean mayLoadChunks, Runnable whenReady) {
        ServerLevel level = request.level();
        if (!isOpen || !ServerRows.STRUCTURE_SEARCH.isActive() || !level.getServer().getWorldGenSettings().options().generateStructures()) {
            return true;
        }
        Map<StructurePlacement, Set<Holder<Structure>>> placements = findPlacements(level, request.structures());
        if (placements.isEmpty()) {
            return true;
        }
        ChunkGeneratorStructureState state = level.getChunkSource().getGeneratorState();
        Map<StructurePlacement, List<ChunkPos>> rings = RINGS.computeIfAbsent(state, added -> new IdentityHashMap<>());
        List<ConcentricRingsStructurePlacement> missing = placements.keySet().stream()
                .filter(ConcentricRingsStructurePlacement.class::isInstance)
                .map(ConcentricRingsStructurePlacement.class::cast)
                .filter(placement -> !rings.containsKey(placement))
                .toList();
        if (missing.isEmpty()) {
            boolean[] isCalledBack = {false};
            StructureSearch search = new StructureSearch(request, placements, rings, mayLoadChunks, () -> {
                if (isCalledBack[0]) {
                    whenReady.run();
                }
            });
            if (RUNNING.size() >= MOST_AT_ONCE) {
                WAITING.addLast(search);
            } else {
                search.goOn();
                if (search.isReady()) {
                    IMMEDIATE.add();
                    return true;
                }
                RUNNING.add(search);
            }
            isCalledBack[0] = true;
            PREPARED.add();
            return false;
        }
        CompletableFuture.supplyAsync(() -> {
            Map<StructurePlacement, List<ChunkPos>> found = new HashMap<>();
            missing.forEach(placement -> found.put(placement, Optional.ofNullable(state.getRingPositionsFor(placement)).orElse(List.of())));
            return found;
        }, Util.ioPool()).whenComplete((found, problem) -> level.getServer().execute(() -> {
            if (!isOpen) {
                return;
            }
            // without them the game's own search fails too, in the way it always does
            rings.putAll(found != null ? found : Map.of());
            if (found == null || prepare(request, mayLoadChunks, whenReady)) {
                whenReady.run();
            }
        }));
        return false;
    }

    /** In the order in which the game goes through them, as that decides between two that are equally far away. */
    private static Map<StructurePlacement, Set<Holder<Structure>>> findPlacements(ServerLevel level, HolderSet<Structure> structures) {
        ChunkGeneratorStructureState state = level.getChunkSource().getGeneratorState();
        Map<StructurePlacement, Set<Holder<Structure>>> placements = new Object2ObjectArrayMap<>();
        for (Holder<Structure> structure : structures) {
            for (StructurePlacement placement : state.getPlacementsForStructure(structure)) {
                placements.computeIfAbsent(placement, added -> new ObjectArraySet<>()).add(structure);
            }
        }
        return placements;
    }

    private static void tick() {
        for (StructureSearch search : List.copyOf(RUNNING)) {
            search.tick();
        }
        RUNNING.removeIf(StructureSearch::isReady);
        while (RUNNING.size() < MOST_AT_ONCE && !WAITING.isEmpty()) {
            StructureSearch search = WAITING.pollFirst();
            search.goOn();
            if (!search.isReady()) {
                RUNNING.add(search);
            }
        }
    }

    private static void close() {
        isOpen = false;
        RUNNING.forEach(StructureSearch::cancel);
        RUNNING.clear();
        WAITING.clear();
        RINGS.clear();
        EyeThrows.forgetAll();
        MapSearches.forgetAll();
    }

    static boolean isBusy() {
        return !RUNNING.isEmpty() || !WAITING.isEmpty();
    }
}
