package com.thenathe.lightwork.engine.server.structure;

import com.mojang.datafixers.util.Pair;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Collections;
import java.util.Deque;
import java.util.Iterator;
import java.util.List;
import java.util.Map;
import java.util.Set;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Holder;
import net.minecraft.core.SectionPos;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.levelgen.structure.Structure;
import net.minecraft.world.level.levelgen.structure.StructureCheckResult;
import net.minecraft.world.level.levelgen.structure.placement.ConcentricRingsStructurePlacement;
import net.minecraft.world.level.levelgen.structure.placement.RandomSpreadStructurePlacement;
import net.minecraft.world.level.levelgen.structure.placement.StructurePlacement;
import org.jspecify.annotations.Nullable;

/**
 * Goes through the same chunks as the game's search and in the same order, but stops wherever the game would have to wait
 * and says for what. {@link #next} carries on from there.
 */
final class SearchWalk {
    /** What is needed before the walk can go on. */
    sealed interface Step {
    }

    /** The game can answer without waiting now. */
    record Done() implements Step {
    }

    /** Candidates that nothing is known about, the next one and some that come after it. */
    record Unknown(List<Candidate> candidates) implements Step {
    }

    /** A chunk has to be there up to its structures. */
    record NeedsChunk(ChunkPos pos) implements Step {
    }

    /** Nothing is missing, but this was enough for one go. */
    record Pause() implements Step {
    }

    /** What the walk asks of the world. */
    interface World {
        /** Null if the game would have to work it out. */
        @Nullable StructureCheckResult peek(ChunkPos pos, Structure structure, StructurePlacement placement);

        /** Whether a structure that can be used starts in the chunk, or null if the chunk isn't there. */
        @Nullable Boolean hasStart(ChunkPos pos, Structure structure);
    }

    /**
     * A chunk that may have one of the structures.
     *
     * @param round for structures on a grid the distance in grid cells, which the search goes through one by one. -1 for
     *              strongholds and others in rings
     */
    record Candidate(StructurePlacement placement, Collection<Holder<Structure>> structures, ChunkPos chunk, int round, double distance) {
    }

    static final int CANDIDATES_AT_ONCE = 128;
    private static final int CANDIDATES_IN_A_GO = 2048;

    private final World world;
    private final BlockPos origin;
    private final Iterator<Candidate> candidates;
    /** Taken from {@link #candidates} already, to see what will be needed. */
    private final Deque<Candidate> ahead = new ArrayDeque<>();

    private @Nullable Pair<BlockPos, Holder<Structure>> nearest;
    private double nearestDistance = Double.MAX_VALUE;
    /** The nearest of the ring that is being gone through, by the distance to its chunk. */
    private @Nullable Pair<BlockPos, Holder<Structure>> nearestOfRing;
    private double nearestOfRingDistance;
    private @Nullable StructurePlacement placement;
    private int round = -1;
    private boolean isFoundInRound;
    /** A placement is left for this round once it had a structure. */
    private boolean isPlacementDone;
    private boolean isDone;

    /** {@code ringPositions} has the chunks of every placement in {@code placements} that goes by rings. */
    SearchWalk(World world, BlockPos origin, int radius, long seed, Map<StructurePlacement, Set<Holder<Structure>>> placements,
               Map<StructurePlacement, List<ChunkPos>> ringPositions) {
        this.world = world;
        this.origin = origin;
        List<Candidate> inRings = new ArrayList<>();
        List<Map.Entry<StructurePlacement, Set<Holder<Structure>>>> onGrids = new ArrayList<>();
        for (Map.Entry<StructurePlacement, Set<Holder<Structure>>> entry : placements.entrySet()) {
            if (entry.getKey() instanceof ConcentricRingsStructurePlacement) {
                for (ChunkPos chunk : ringPositions.getOrDefault(entry.getKey(), List.of())) {
                    BlockPos middle = new BlockPos(SectionPos.sectionToBlockCoord(chunk.x(), 8), 32, SectionPos.sectionToBlockCoord(chunk.z(), 8));
                    inRings.add(new Candidate(entry.getKey(), entry.getValue(), chunk, -1, middle.distSqr(origin)));
                }
            } else if (entry.getKey() instanceof RandomSpreadStructurePlacement) {
                onGrids.add(entry);
            }
        }
        Iterator<Candidate> grids = onGrids.isEmpty() ? Collections.emptyIterator() : new GridCandidates(onGrids, origin, radius, seed);
        this.candidates = new Joined<>(inRings.iterator(), grids);
    }

    Step next() {
        int left = CANDIDATES_IN_A_GO;
        while (!isDone) {
            Candidate candidate = ahead.isEmpty() ? candidates.hasNext() ? candidates.next() : null : ahead.pollFirst();
            moveTo(candidate);
            if (isDone || candidate == null) {
                isDone = true;
                break;
            }
            if (isSkipped(candidate)) {
                continue;
            }
            if (left-- == 0) {
                ahead.addFirst(candidate);
                return new Pause();
            }
            Step need = look(candidate);
            if (need != null) {
                ahead.addFirst(candidate);
                return need instanceof Unknown ? new Unknown(lookAhead()) : need;
            }
        }
        return new Done();
    }

    /** What the game's search should come to, once done. */
    @Nullable Pair<BlockPos, Holder<Structure>> answer() {
        return nearest;
    }

    private void moveTo(@Nullable Candidate candidate) {
        if (candidate != null && candidate.placement() == placement && candidate.round() == round) {
            return;
        }
        if (nearestOfRing != null) {
            keepIfNearer(nearestOfRing);
            nearestOfRing = null;
        }
        int newRound = candidate == null ? round : candidate.round();
        if (newRound != round) {
            if (isFoundInRound) {
                isDone = true;
            }
            round = newRound;
        }
        placement = candidate == null ? null : candidate.placement();
        isPlacementDone = false;
    }

    private boolean isSkipped(Candidate candidate) {
        return candidate.round() < 0 ? nearestOfRing != null && candidate.distance() >= nearestOfRingDistance : isPlacementDone;
    }

    /** What is missing to decide about the candidate, or null after deciding. */
    private @Nullable Step look(Candidate candidate) {
        for (Holder<Structure> structure : candidate.structures()) {
            StructureCheckResult result = world.peek(candidate.chunk(), structure.value(), candidate.placement());
            if (result == null) {
                return new Unknown(List.of());
            }
            if (result == StructureCheckResult.START_NOT_PRESENT) {
                continue;
            }
            Boolean hasStart = result == StructureCheckResult.START_PRESENT ? Boolean.TRUE : world.hasStart(candidate.chunk(), structure.value());
            if (hasStart == null) {
                return new NeedsChunk(candidate.chunk());
            }
            if (hasStart) {
                found(candidate, Pair.of(candidate.placement().getLocatePos(candidate.chunk()), structure));
                return null;
            }
        }
        return null;
    }

    private void found(Candidate candidate, Pair<BlockPos, Holder<Structure>> structure) {
        if (candidate.round() < 0) {
            nearestOfRing = structure;
            nearestOfRingDistance = candidate.distance();
        } else {
            isPlacementDone = true;
            isFoundInRound = true;
            keepIfNearer(structure);
        }
    }

    private void keepIfNearer(Pair<BlockPos, Holder<Structure>> structure) {
        double distance = origin.distSqr(structure.getFirst());
        if (distance < nearestDistance) {
            nearestDistance = distance;
            nearest = structure;
        }
    }

    /** The next candidates that the game would have to work something out for. Some of them may turn out not to matter. */
    private List<Candidate> lookAhead() {
        List<Candidate> unknown = new ArrayList<>();
        for (Candidate candidate : ahead) {
            if (isUnknown(candidate)) {
                unknown.add(candidate);
            }
        }
        // the first rounds of a search are small and often enough, so it only looks further ahead the further it had to go
        int most = round < 0 ? CANDIDATES_AT_ONCE : Math.clamp(16L * (round + 1), 16, CANDIDATES_AT_ONCE);
        while (unknown.size() < most && ahead.size() < CANDIDATES_IN_A_GO && candidates.hasNext()) {
            Candidate candidate = candidates.next();
            ahead.addLast(candidate);
            if (isUnknown(candidate)) {
                unknown.add(candidate);
            }
        }
        return unknown;
    }

    private boolean isUnknown(Candidate candidate) {
        if (candidate.placement() == placement && candidate.round() == round && isSkipped(candidate)) {
            return false;
        }
        for (Holder<Structure> structure : candidate.structures()) {
            if (world.peek(candidate.chunk(), structure.value(), candidate.placement()) == null) {
                return true;
            }
        }
        return false;
    }

    /** The edges of larger and larger squares, for one placement after the other. */
    private static final class GridCandidates implements Iterator<Candidate> {
        private final List<Map.Entry<StructurePlacement, Set<Holder<Structure>>>> placements;
        private final int chunkX;
        private final int chunkZ;
        private final int lastRadius;
        private final long seed;
        private int radius;
        private int placement;
        private int x;
        private int z;

        GridCandidates(List<Map.Entry<StructurePlacement, Set<Holder<Structure>>>> placements, BlockPos origin, int lastRadius, long seed) {
            this.placements = placements;
            this.chunkX = SectionPos.blockToSectionCoord(origin.getX());
            this.chunkZ = SectionPos.blockToSectionCoord(origin.getZ());
            this.lastRadius = lastRadius;
            this.seed = seed;
        }

        @Override
        public boolean hasNext() {
            return radius <= lastRadius;
        }

        @Override
        public Candidate next() {
            Map.Entry<StructurePlacement, Set<Holder<Structure>>> entry = placements.get(placement);
            RandomSpreadStructurePlacement grid = (RandomSpreadStructurePlacement) entry.getKey();
            ChunkPos chunk = grid.getPotentialStructureChunk(seed, chunkX + grid.spacing() * x, chunkZ + grid.spacing() * z);
            Candidate candidate = new Candidate(grid, entry.getValue(), chunk, radius, 0);
            moveOn();
            return candidate;
        }

        private void moveOn() {
            boolean isWholeColumn = Math.abs(x) == radius;
            z += isWholeColumn || z == radius ? 1 : 2 * radius;
            if (z <= radius) {
                return;
            }
            x++;
            if (x > radius) {
                placement++;
                if (placement == placements.size()) {
                    placement = 0;
                    radius++;
                }
                x = -radius;
            }
            z = -radius;
        }
    }

    private record Joined<T>(Iterator<T> first, Iterator<T> second) implements Iterator<T> {
        @Override
        public boolean hasNext() {
            return first.hasNext() || second.hasNext();
        }

        @Override
        public T next() {
            return first.hasNext() ? first.next() : second.next();
        }
    }
}
