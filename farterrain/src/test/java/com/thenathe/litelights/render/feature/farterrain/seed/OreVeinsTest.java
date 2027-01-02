package com.thenathe.litelights.render.feature.farterrain.seed;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.thenathe.litelights.render.feature.farterrain.land.BlockKinds;
import com.thenathe.litelights.render.feature.farterrain.land.TileKey;
import com.thenathe.litelights.render.feature.farterrain.land.TileVoxels;
import com.thenathe.litelights.render.feature.farterrain.seed.TerrainSamplerTest.TableIds;
import java.util.List;
import java.util.Set;
import net.minecraft.core.Holder;
import net.minecraft.core.registries.Registries;
import net.minecraft.world.level.biome.Biomes;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.dimension.BuiltinDimensionTypes;
import net.minecraft.world.level.levelgen.material.rule.BlockRule;
import net.minecraft.world.level.levelgen.material.rule.ConditionRule;
import net.minecraft.world.level.levelgen.material.rule.MaterialRule;
import net.minecraft.world.level.levelgen.material.rule.OreVeinRule;
import net.minecraft.world.level.levelgen.material.rule.SequenceRule;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

/**
 * Predicted land leaves the dimension's ore veins out: the same land to the voxel and the light, but
 * for the rock in a vein, and next to nothing of that where it shows.
 */
class OreVeinsTest {
    private static final long SEED = 20261125L;
    private static final int MIN_Y = -64;
    private static final int HEIGHT = 384;
    private static final Set<Block> OF_VEINS = Set.of(Blocks.GRANITE, Blocks.COPPER_ORE, Blocks.RAW_COPPER_BLOCK, Blocks.TUFF, Blocks.DEEPSLATE_IRON_ORE,
        Blocks.RAW_IRON_BLOCK);
    private static PredictionInputs inputs;

    @BeforeAll
    static void load() {
        inputs = VanillaGenerationData.get().inputsFor("minecraft:overworld", SEED).orElseThrow();
        VanillaGenerationData.readyBlocks();
    }

    @Test
    void onlyTheRockInAVeinIsAnother() {
        TableIds ids = new TableIds();
        TerrainSampler with = new TerrainSampler(inputs, MIN_Y, HEIGHT, ids, new Canopies(SEED));
        with.columns().oreVeins = true;
        TerrainSampler without = new TerrainSampler(inputs, MIN_Y, HEIGHT, ids, new Canopies(SEED));
        long otherwise = 0;
        long showing = 0;
        long showingOtherwise = 0;
        for (var biome : List.of(Biomes.JAGGED_PEAKS, Biomes.STONY_SHORE, Biomes.ERODED_BADLANDS, Biomes.FROZEN_OCEAN, Biomes.DEEP_OCEAN, Biomes.RIVER)) {
            int[] at = HiddenWorkTest.findBiome(inputs, biome);
            for (int level = 0; level <= TileKey.MAX_LEVEL; level++) {
                long key = TileKey.of(level, Math.floorDiv(at[0], TileKey.span(level)), Math.floorDiv(at[1], TileKey.span(level)));
                TileVoxels before = with.sample(key);
                TileVoxels after = without.sample(key);
                String where = biome.identifier() + " " + TileKey.describe(key);
                assertArrayEquals(before.light, after.light, "light and insets at " + where);
                assertArrayEquals(before.biomes, after.biomes, "biomes at " + where);
                boolean[] open = HiddenWorkTest.openToView(before, ids);
                for (int i = 0; i < before.states.length; i++) {
                    boolean shows = ids.kind(before.states[i]) == BlockKinds.SOLID && besideOpen(open, i, before.height);
                    showing += shows ? 1 : 0;
                    if (before.states[i] == after.states[i]) {
                        continue;
                    }
                    assertEquals(ids.kind(before.states[i]), ids.kind(after.states[i]), "what stands there at " + where);
                    assertTrue(OF_VEINS.contains(ids.state(before.states[i]).getBlock()), ids.state(before.states[i]) + " at " + where);
                    otherwise++;
                    showingOtherwise += shows ? 1 : 0;
                }
            }
        }
        System.out.println("Ore veins left out: " + otherwise + " voxels of other rock, " + showingOtherwise + " of the " + showing + " that can show");
        assertTrue(otherwise > 0, "a vein among the places");
        assertTrue(showingOtherwise * 500 < showing, showingOtherwise + " of " + showing + " showing voxels otherwise");
    }

    /** The game's trees, plants, boulders and springs stand where they stood: none of them asks which rock is under it. */
    @Test
    void theGamesFeaturesStandWhereTheyStood() {
        TableIds ids = new TableIds();
        TerrainSampler with = new TerrainSampler(inputs, MIN_Y, HEIGHT, ids, new Canopies(SEED));
        with.columns().oreVeins = true;
        TerrainSampler without = new TerrainSampler(inputs, MIN_Y, HEIGHT, ids, new Canopies(SEED));
        var overworld = inputs.access().lookupOrThrow(Registries.DIMENSION_TYPE).getValueOrThrow(BuiltinDimensionTypes.OVERWORLD);
        Decorations decorations = Decorations.of(inputs, overworld);
        for (var biome : List.of(Biomes.JAGGED_PEAKS, Biomes.STONY_SHORE, Biomes.JUNGLE, Biomes.RIVER, Biomes.SNOWY_SLOPES)) {
            int[] at = HiddenWorkTest.findBiome(inputs, biome);
            long key = TileKey.of(1, Math.floorDiv(at[0], TileKey.span(1)), Math.floorDiv(at[1], TileKey.span(1)));
            TileVoxels[] before = with.sampleDecorated(key, decorations);
            TileVoxels[] after = without.sampleDecorated(key, decorations);
            for (int tile = 0; tile < before.length; tile++) {
                assertArrayEquals(before[tile].light, after[tile].light, "light and insets at " + biome.identifier());
                for (int i = 0; i < before[tile].states.length; i++) {
                    if (before[tile].states[i] != after[tile].states[i]) {
                        assertTrue(OF_VEINS.contains(ids.state(before[tile].states[i]).getBlock()),
                            ids.state(before[tile].states[i]) + " is " + ids.state(after[tile].states[i]) + " at " + biome.identifier());
                    }
                }
            }
        }
    }

    @Test
    void theVeinsAreTakenOutWhereverTheyStand() {
        OreVeinRule vein = null;
        for (MaterialRule rule : ((SequenceRule) unwrapped(inputs.settings().materialRule().value())).sequence()) {
            if (unwrapped(rule) instanceof OreVeinRule found) {
                vein = found;
            }
        }
        MaterialRule stone = new BlockRule(Blocks.STONE.defaultBlockState());
        MaterialRule nested = new SequenceRule(List.of(new MaterialRule.HolderHolder(Holder.direct(vein)), new SequenceRule(List.of(vein)), stone));
        assertEquals(new SequenceRule(List.of(stone)), MaterialContexts.withoutOreVeins(nested));
        assertSame(stone, MaterialContexts.withoutOreVeins(stone));
        assertSame(vein, MaterialContexts.withoutOreVeins(vein), "a dimension of nothing else keeps its rule");
        assertFalse(holdsVeins(MaterialContexts.withoutOreVeins(inputs.settings().materialRule().value())));
    }

    private static boolean besideOpen(boolean[] open, int index, int height) {
        int x = index % TileVoxels.SIZE;
        int z = index / TileVoxels.SIZE % TileVoxels.SIZE;
        int y = index / TileVoxels.COLUMNS;
        return x > 0 && open[index - 1] || x < TileVoxels.SIZE - 1 && open[index + 1]
            || z > 0 && open[index - TileVoxels.SIZE] || z < TileVoxels.SIZE - 1 && open[index + TileVoxels.SIZE]
            || y > 0 && open[index - TileVoxels.COLUMNS] || y < height - 1 && open[index + TileVoxels.COLUMNS];
    }

    private static boolean holdsVeins(MaterialRule rule) {
        return switch (unwrapped(rule)) {
            case OreVeinRule vein -> true;
            case SequenceRule sequence -> sequence.sequence().stream().anyMatch(OreVeinsTest::holdsVeins);
            case ConditionRule condition -> holdsVeins(condition.thenRun());
            default -> false;
        };
    }

    private static MaterialRule unwrapped(MaterialRule rule) {
        return rule instanceof MaterialRule.HolderHolder(Holder<MaterialRule> held) ? unwrapped(held.value()) : rule;
    }
}
