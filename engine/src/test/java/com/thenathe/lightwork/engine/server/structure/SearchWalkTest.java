package com.thenathe.lightwork.engine.server.structure;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.mojang.datafixers.util.Pair;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Random;
import java.util.Set;
import net.minecraft.SharedConstants;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Holder;
import net.minecraft.core.HolderSet;
import net.minecraft.core.SectionPos;
import net.minecraft.server.Bootstrap;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.levelgen.structure.Structure;
import net.minecraft.world.level.levelgen.structure.StructureCheckResult;
import net.minecraft.world.level.levelgen.structure.StructureType;
import net.minecraft.world.level.levelgen.structure.placement.ConcentricRingsStructurePlacement;
import net.minecraft.world.level.levelgen.structure.placement.RandomSpreadStructurePlacement;
import net.minecraft.world.level.levelgen.structure.placement.RandomSpreadType;
import net.minecraft.world.level.levelgen.structure.placement.StructurePlacement;
import org.jspecify.annotations.Nullable;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/** The walk against the game's order written out plainly, in made up worlds where nothing is known at first. */
class SearchWalkTest {
    private static final int RADIUS = 6;

    @BeforeAll
    static void startGame() {
        SharedConstants.tryDetectVersion();
        Bootstrap.bootStrap();
    }

    private static final class NamedStructure extends Structure {
        NamedStructure() {
            super(null);
        }

        @Override
        protected Optional<GenerationStub> findGenerationPoint(GenerationContext context) {
            return Optional.empty();
        }

        @Override
        public StructureType<?> type() {
            throw new UnsupportedOperationException();
        }
    }

    private record Place(ChunkPos chunk, Structure structure) {
    }

    /** Says what is known so far. The plain search takes from it what the walk asked for, and nothing else. */
    private static final class MadeUpWorld implements SearchWalk.World {
        private final long seed;
        private final int commonness;
        private final Set<Place> known = new HashSet<>();
        private final Set<ChunkPos> loaded = new HashSet<>();
        private final Map<Structure, Integer> numbers = new HashMap<>();

        MadeUpWorld(long seed, int commonness) {
            this.seed = seed;
            this.commonness = commonness;
        }

        StructureCheckResult truth(Place place) {
            int number = new Random(hash(place)).nextInt(commonness);
            return number == 0 ? StructureCheckResult.START_PRESENT : number < 3 ? StructureCheckResult.CHUNK_LOAD_NEEDED : StructureCheckResult.START_NOT_PRESENT;
        }

        boolean isThere(Place place) {
            return new Random(hash(place) + 1).nextInt(3) == 0;
        }

        private long hash(Place place) {
            return seed * 31 + place.chunk().hashCode() * 7919L + numbers.computeIfAbsent(place.structure(), structure -> numbers.size()) * 104729L;
        }

        @Override
        public @Nullable StructureCheckResult peek(ChunkPos pos, Structure structure, StructurePlacement placement) {
            Place place = new Place(pos, structure);
            return known.contains(place) ? truth(place) : null;
        }

        @Override
        public @Nullable Boolean hasStart(ChunkPos pos, Structure structure) {
            return loaded.contains(pos) ? isThere(new Place(pos, structure)) : null;
        }
    }

    @Test
    @DisplayName("comes to the game's answer, and leaves nothing for the game to wait for")
    void sameAnswerAsTheGame() {
        int found = 0;
        for (int seed = 0; seed < 400; seed++) {
            Random random = new Random(seed);
            BlockPos origin = new BlockPos(random.nextInt(20_000) - 10_000, 64, random.nextInt(20_000) - 10_000);
            Map<StructurePlacement, Set<Holder<Structure>>> placements = new LinkedHashMap<>();
            Map<StructurePlacement, List<ChunkPos>> rings = new HashMap<>();
            for (int i = random.nextInt(3) + 1; i > 0; i--) {
                StructurePlacement placement;
                if (random.nextInt(3) == 0) {
                    placement = new ConcentricRingsStructurePlacement(32, 3, 128, HolderSet.empty());
                    List<ChunkPos> positions = new ArrayList<>();
                    for (int j = 0; j < 40; j++) {
                        positions.add(new ChunkPos(random.nextInt(2000) - 1000, random.nextInt(2000) - 1000));
                    }
                    rings.put(placement, positions);
                } else {
                    int spacing = random.nextInt(30) + 4;
                    placement = new RandomSpreadStructurePlacement(spacing, random.nextInt(spacing - 1) + 1, RandomSpreadType.LINEAR, random.nextInt(1_000_000));
                }
                Set<Holder<Structure>> structures = new LinkedHashSet<>();
                for (int j = random.nextInt(3) + 1; j > 0; j--) {
                    structures.add(Holder.direct(new NamedStructure()));
                }
                placements.put(placement, structures);
            }
            // from nearly everywhere to nowhere
            MadeUpWorld world = new MadeUpWorld(seed, new int[] {4, 40, 400, 40_000}[seed % 4]);
            SearchWalk walk = new SearchWalk(world, origin, RADIUS, seed, placements, rings);
            work(walk, world);
            Pair<BlockPos, Holder<Structure>> answer = plainSearch(world, origin, seed, placements, rings);
            assertEquals(answer, walk.answer(), "seed " + seed);
            found += answer == null ? 0 : 1;
        }
        assertTrue(found > 200 && found < 400, found + " found");
    }

    private static void work(SearchWalk walk, MadeUpWorld world) {
        while (true) {
            SearchWalk.Step step = walk.next();
            switch (step) {
                case SearchWalk.Done done -> {
                    return;
                }
                case SearchWalk.Unknown unknown -> {
                    assertTrue(!unknown.candidates().isEmpty() && unknown.candidates().size() <= SearchWalk.CANDIDATES_AT_ONCE);
                    for (SearchWalk.Candidate candidate : unknown.candidates()) {
                        candidate.structures().forEach(structure -> world.known.add(new Place(candidate.chunk(), structure.value())));
                    }
                }
                case SearchWalk.NeedsChunk chunk -> assertTrue(world.loaded.add(chunk.pos()), "asked for a chunk again");
                case SearchWalk.Pause pause -> {
                }
            }
        }
    }

    private static @Nullable Pair<BlockPos, Holder<Structure>> plainSearch(MadeUpWorld world, BlockPos origin, long seed,
                                                                         Map<StructurePlacement, Set<Holder<Structure>>> placements,
                                                                         Map<StructurePlacement, List<ChunkPos>> rings) {
        Pair<BlockPos, Holder<Structure>> nearest = null;
        for (StructurePlacement placement : rings.isEmpty() ? List.<StructurePlacement>of() : placements.keySet()) {
            Pair<BlockPos, Holder<Structure>> nearestOfRing = null;
            double distance = Double.MAX_VALUE;
            for (ChunkPos chunk : rings.getOrDefault(placement, List.of())) {
                double toChunk = new BlockPos(chunk.x() * 16 + 8, 32, chunk.z() * 16 + 8).distSqr(origin);
                if (nearestOfRing == null || toChunk < distance) {
                    Pair<BlockPos, Holder<Structure>> there = startIn(world, placement, placements.get(placement), chunk);
                    if (there != null) {
                        nearestOfRing = there;
                        distance = toChunk;
                    }
                }
            }
            nearest = nearer(origin, nearest, nearestOfRing);
        }
        int chunkX = SectionPos.blockToSectionCoord(origin.getX());
        int chunkZ = SectionPos.blockToSectionCoord(origin.getZ());
        for (int radius = 0; radius <= RADIUS; radius++) {
            boolean isFound = false;
            for (StructurePlacement placement : placements.keySet()) {
                if (placement instanceof RandomSpreadStructurePlacement grid) {
                    Pair<BlockPos, Holder<Structure>> there = firstOnEdge(world, grid, placements.get(placement), chunkX, chunkZ, radius, seed);
                    isFound |= there != null;
                    nearest = nearer(origin, nearest, there);
                }
            }
            if (isFound) {
                return nearest;
            }
        }
        return nearest;
    }

    private static @Nullable Pair<BlockPos, Holder<Structure>> firstOnEdge(MadeUpWorld world, RandomSpreadStructurePlacement grid,
                                                                          Set<Holder<Structure>> structures, int chunkX, int chunkZ, int radius, long seed) {
        for (int x = -radius; x <= radius; x++) {
            for (int z = -radius; z <= radius; z++) {
                if (Math.abs(x) == radius || Math.abs(z) == radius) {
                    ChunkPos chunk = grid.getPotentialStructureChunk(seed, chunkX + grid.spacing() * x, chunkZ + grid.spacing() * z);
                    Pair<BlockPos, Holder<Structure>> there = startIn(world, grid, structures, chunk);
                    if (there != null) {
                        return there;
                    }
                }
            }
        }
        return null;
    }

    private static @Nullable Pair<BlockPos, Holder<Structure>> startIn(MadeUpWorld world, StructurePlacement placement,
                                                                      Set<Holder<Structure>> structures, ChunkPos chunk) {
        for (Holder<Structure> structure : structures) {
            StructureCheckResult result = world.peek(chunk, structure.value(), placement);
            assertNotNull(result, "the game would have to work this out");
            if (result == StructureCheckResult.START_NOT_PRESENT) {
                continue;
            }
            if (result == StructureCheckResult.CHUNK_LOAD_NEEDED) {
                Boolean hasStart = world.hasStart(chunk, structure.value());
                assertNotNull(hasStart, "the game would have to load this chunk");
                if (!hasStart) {
                    continue;
                }
            }
            return Pair.of(placement.getLocatePos(chunk), structure);
        }
        return null;
    }

    private static @Nullable Pair<BlockPos, Holder<Structure>> nearer(BlockPos origin, @Nullable Pair<BlockPos, Holder<Structure>> nearest,
                                                                     @Nullable Pair<BlockPos, Holder<Structure>> other) {
        return other == null || nearest != null && origin.distSqr(other.getFirst()) >= origin.distSqr(nearest.getFirst()) ? nearest : other;
    }
}
