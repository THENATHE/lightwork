package com.thenathe.litelights.render.feature.farterrain.seed;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.thenathe.litelights.render.feature.farterrain.land.EdgeHollows;
import com.thenathe.litelights.render.feature.farterrain.land.EdgeTops;
import com.thenathe.litelights.render.feature.farterrain.land.FaceLooks;
import com.thenathe.litelights.render.feature.farterrain.land.FarMesher;
import com.thenathe.litelights.render.feature.farterrain.land.FarShape;
import com.thenathe.litelights.render.feature.farterrain.land.FarStore;
import com.thenathe.litelights.render.feature.farterrain.land.TileKey;
import com.thenathe.litelights.render.feature.farterrain.land.TileVoxels;
import com.thenathe.litelights.render.feature.farterrain.seed.TerrainSamplerTest.TableIds;
import java.io.IOException;
import java.nio.file.Path;
import java.util.List;
import net.minecraft.core.Holder;
import net.minecraft.core.registries.Registries;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.level.biome.Biomes;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.dimension.BuiltinDimensionTypes;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

/**
 * The edge hollows worked out from a tile as it is predicted, in the prediction's own ids, against
 * those from the same tile read from the store again in the other store's ids, as they were up to
 * 2.2.1, and against those the tile's own mesh finds.
 */
class HollowsWhilePredictedTest {
    private static final long SEED = 20261125L;
    private static final int MIN_Y = -64;
    private static final int HEIGHT = 384;
    private static PredictionInputs inputs;

    @TempDir
    Path folder;

    private final Ids predicted = new Ids();
    private final Ids seen = new Ids();
    /** As on a worker, which goes from tile to tile with the same one. */
    private final FarMesher predicting = new FarMesher();
    private final FarMesher meshing = new FarMesher();
    private int tiles;
    private int withHollows;

    @BeforeAll
    static void load() {
        inputs = VanillaGenerationData.get().inputsFor("minecraft:overworld", SEED).orElseThrow();
        VanillaGenerationData.readyBlocks();
    }

    @Test
    void theyAreThoseOfTheTileReadAgain() throws IOException {
        // Other numbers for the same blocks, as the two stores have.
        seen.idOf(Blocks.BEDROCK.defaultBlockState());
        seen.idOf(Blocks.WATER.defaultBlockState());
        TerrainSampler sampler = new TerrainSampler(inputs, MIN_Y, HEIGHT, predicted, new Canopies(SEED));
        FarStore store = new FarStore(folder);
        var overworld = inputs.access().lookupOrThrow(Registries.DIMENSION_TYPE).getValueOrThrow(BuiltinDimensionTypes.OVERWORLD);
        Decorations decorations = Decorations.of(inputs, overworld);
        for (var biome : List.of(Biomes.JAGGED_PEAKS, Biomes.STONY_SHORE, Biomes.ERODED_BADLANDS, Biomes.DEEP_OCEAN, Biomes.FROZEN_OCEAN, Biomes.JUNGLE,
            Biomes.RIVER, Biomes.SNOWY_SLOPES)) {
            int[] at = HiddenWorkTest.findBiome(inputs, biome);
            for (int level = 0; level <= TileKey.MAX_LEVEL; level++) {
                int span = TileKey.span(level);
                for (int beside = 0; beside < (level < 3 ? 3 : 1); beside++) {
                    long key = TileKey.of(level, Math.floorDiv(at[0], span) + beside, Math.floorDiv(at[1], span));
                    compare(store, key, sampler.sample(key));
                }
            }
            long parent = TileKey.of(1, Math.floorDiv(at[0], TileKey.span(1)), Math.floorDiv(at[1], TileKey.span(1)));
            compareFamily(store, parent, sampler.sampleWithChildren(parent));
            compareFamily(store, parent, sampler.sampleDecorated(parent, decorations));
        }
        System.out.println("Edge hollows of " + tiles + " tiles the same both ways, " + withHollows + " of them with any");
        assertTrue(withHollows > tiles / 4, withHollows + " of " + tiles + " tiles with hollows");
    }

    private void compareFamily(FarStore store, long parent, TileVoxels[] family) throws IOException {
        compare(store, parent, family[0]);
        for (int quadrant = 0; quadrant < 4; quadrant++) {
            compare(store, TileKey.child(parent, quadrant), family[quadrant + 1]);
        }
    }

    private void compare(FarStore store, long key, TileVoxels tile) throws IOException {
        for (boolean caveCulling : new boolean[] {true, false}) {
            predicting.edgeHollows(new TileVoxels(0, MIN_Y, 1), predicted, caveCulling);
            EdgeHollows found = predicting.edgeHollows(tile, predicted, caveCulling);
            store.write(key, tile, predicted);
            TileVoxels read = store.read(key);
            for (int i = 0; i < read.states.length; i++) {
                read.states[i] = read.states[i] == 0 ? 0 : seen.idOf(predicted.state(read.states[i]));
            }
            String where = TileKey.describe(key) + (caveCulling ? "" : " without cave culling");
            assertEquals(new FarMesher().edgeHollows(read, seen, caveCulling), found, "read again, " + where);
            meshing.mesh(read, EdgeTops.UNKNOWN, seen, caveCulling);
            assertEquals(meshing.edgeHollows(read, seen, caveCulling), found, "after its mesh, " + where);
            tiles++;
            withHollows += found.any() ? 1 : 0;
        }
    }

    /** A store's numbers for blocks, and plain looks for them. */
    private static final class Ids implements TileIds, FaceLooks {
        private final TableIds table = new TableIds();

        @Override
        public int idOf(BlockState state) {
            return table.idOf(state);
        }

        @Override
        public short biomeIdOf(Holder<Biome> biome) {
            return table.biomeIdOf(biome);
        }

        BlockState state(int id) {
            return table.state(id);
        }

        @Override
        public int kind(int state) {
            return table.kind(state);
        }

        @Override
        public boolean iceTop(int state) {
            return state != 0 && table.state(state).is(Blocks.ICE);
        }

        @Override
        public int appearance(int state, int face) {
            return state + 1;
        }

        @Override
        public int tint(int state, int face, int biome) {
            return 0xFFFFFF;
        }

        @Override
        public FarShape shape(int state) {
            return state == 0 || kind(state) != SOLID ? FarShape.EMPTY : FarShape.WHOLE;
        }

        @Override
        public int lightEmission(int state) {
            return 0;
        }

        @Override
        public int lightColour(int state) {
            return 0xFFFFFF;
        }
    }
}
