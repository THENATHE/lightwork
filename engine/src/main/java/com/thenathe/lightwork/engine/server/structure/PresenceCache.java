package com.thenathe.lightwork.engine.server.structure;

import it.unimi.dsi.fastutil.objects.Object2IntMap;
import java.util.Map;
import java.util.concurrent.CompletableFuture;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.levelgen.structure.Structure;
import net.minecraft.world.level.levelgen.structure.StructureCheckResult;
import net.minecraft.world.level.levelgen.structure.placement.StructurePlacement;
import org.jspecify.annotations.Nullable;

/**
 * What the game remembers about which chunks have which structures, implemented by its {@code StructureCheck}. Working out
 * what is missing is what makes a search slow. Everything but the future of {@link #lightwork$workOut} is for the server's
 * thread only.
 */
public interface PresenceCache {
    /**
     * What is known about a chunk after looking.
     *
     * @param saved the structures in the saved chunk with their reference counts, or null if none are saved
     * @param canGenerate for a chunk without saved ones, whether each structure asked for can be there
     * @param isReadable false if reading the saved chunk went wrong
     */
    record Findings(ChunkPos pos, @Nullable Object2IntMap<Structure> saved, Map<Structure, Boolean> canGenerate, boolean isReadable) {
    }

    /** The answer the game would give, or null if it would have to work it out first. */
    @Nullable StructureCheckResult lightwork$peek(ChunkPos pos, Structure structure, StructurePlacement placement, boolean isUnreferencedOnly);

    /** Does what the game would, on other threads. */
    CompletableFuture<Findings> lightwork$workOut(ChunkPos pos, Iterable<Structure> structures, StructurePlacement placement);

    /** Adds findings for the game to use, unless it has learned about the chunk in the meantime. */
    void lightwork$remember(Findings findings);

    /** Makes room, as the game forgets everything at once when it has remembered too many chunks. */
    void lightwork$prepareForSearch();
}
