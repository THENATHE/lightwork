package com.thenathe.lightwork.farterrain.seed;

import net.fabricmc.fabric.api.tag.convention.v2.ConventionalBiomeTags;
import net.minecraft.core.Holder;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;

/**
 * What a generated road is made of in a biome. Milestones doesn't tell a planned road's blocks:
 * they follow the biome of each column as the road is laid (its DESIGN.md, "Laying"), so predicted
 * land works them out by the same table. Kept in step with Milestones' by hand; a road whose real
 * blocks differ is put right when its chunks are seen, like everything predicted.
 *
 * @param surface what most of the road is
 * @param patches what turns up between, where it was mended
 * @param edge    loose ground along its sides
 * @param steps   the slabs it climbs on
 * @param lining  what lies under a slab and fills under the road in sand
 */
record RoadPalette(Block surface, Block patches, Block edge, Block steps, Block lining, Block planks, Block plankSteps, Block log) {
    private static final RoadPalette TEMPERATE = new RoadPalette(Blocks.DIRT_PATH, Blocks.COBBLESTONE, Blocks.COARSE_DIRT, Blocks.COBBLESTONE_SLAB,
        Blocks.COBBLESTONE, Blocks.OAK_PLANKS, Blocks.OAK_SLAB, Blocks.OAK_LOG);
    private static final RoadPalette NORTHERN = new RoadPalette(Blocks.DIRT_PATH, Blocks.COBBLESTONE, Blocks.COARSE_DIRT, Blocks.COBBLESTONE_SLAB,
        Blocks.COBBLESTONE, Blocks.SPRUCE_PLANKS, Blocks.SPRUCE_SLAB, Blocks.SPRUCE_LOG);
    private static final RoadPalette MOUNTAIN = new RoadPalette(Blocks.COBBLESTONE, Blocks.DIRT_PATH, Blocks.GRAVEL, Blocks.COBBLESTONE_SLAB,
        Blocks.STONE_BRICKS, Blocks.SPRUCE_PLANKS, Blocks.SPRUCE_SLAB, Blocks.SPRUCE_LOG);
    private static final RoadPalette DEEP_FOREST = new RoadPalette(Blocks.DIRT_PATH, Blocks.MOSSY_COBBLESTONE, Blocks.COARSE_DIRT,
        Blocks.MOSSY_COBBLESTONE_SLAB, Blocks.MOSSY_COBBLESTONE, Blocks.DARK_OAK_PLANKS, Blocks.DARK_OAK_SLAB, Blocks.DARK_OAK_LOG);
    private static final RoadPalette JUNGLE = new RoadPalette(Blocks.DIRT_PATH, Blocks.MOSSY_COBBLESTONE, Blocks.COARSE_DIRT,
        Blocks.MOSSY_COBBLESTONE_SLAB, Blocks.MOSSY_COBBLESTONE, Blocks.JUNGLE_PLANKS, Blocks.JUNGLE_SLAB, Blocks.JUNGLE_LOG);
    private static final RoadPalette SAVANNA = new RoadPalette(Blocks.DIRT_PATH, Blocks.PACKED_MUD, Blocks.COARSE_DIRT, Blocks.MUD_BRICK_SLAB,
        Blocks.MUD_BRICKS, Blocks.ACACIA_PLANKS, Blocks.ACACIA_SLAB, Blocks.ACACIA_LOG);
    private static final RoadPalette SWAMP = new RoadPalette(Blocks.PACKED_MUD, Blocks.DIRT_PATH, Blocks.COARSE_DIRT, Blocks.MUD_BRICK_SLAB,
        Blocks.MUD_BRICKS, Blocks.SPRUCE_PLANKS, Blocks.SPRUCE_SLAB, Blocks.SPRUCE_LOG);
    private static final RoadPalette DESERT = new RoadPalette(Blocks.PACKED_MUD, Blocks.SMOOTH_SANDSTONE, Blocks.SANDSTONE, Blocks.SMOOTH_SANDSTONE_SLAB,
        Blocks.CUT_SANDSTONE, Blocks.JUNGLE_PLANKS, Blocks.JUNGLE_SLAB, Blocks.JUNGLE_LOG);
    private static final RoadPalette BADLANDS = new RoadPalette(Blocks.SMOOTH_RED_SANDSTONE, Blocks.CUT_RED_SANDSTONE, Blocks.RED_SANDSTONE,
        Blocks.SMOOTH_RED_SANDSTONE_SLAB, Blocks.CUT_RED_SANDSTONE, Blocks.ACACIA_PLANKS, Blocks.ACACIA_SLAB, Blocks.ACACIA_LOG);

    static RoadPalette of(Holder<Biome> biome) {
        if (biome.is(ConventionalBiomeTags.IS_BADLANDS)) {
            return BADLANDS;
        }
        if (biome.is(ConventionalBiomeTags.IS_DESERT)) {
            return DESERT;
        }
        if (biome.is(ConventionalBiomeTags.IS_SWAMP)) {
            return SWAMP;
        }
        if (biome.is(ConventionalBiomeTags.IS_SAVANNA)) {
            return SAVANNA;
        }
        if (biome.is(ConventionalBiomeTags.IS_JUNGLE)) {
            return JUNGLE;
        }
        if (biome.is(ConventionalBiomeTags.IS_DARK_FOREST)) {
            return DEEP_FOREST;
        }
        if (biome.is(ConventionalBiomeTags.IS_MOUNTAIN_PEAK) || biome.is(ConventionalBiomeTags.IS_STONY_SHORES) || biome.is(ConventionalBiomeTags.IS_WINDSWEPT)) {
            return MOUNTAIN;
        }
        if (biome.is(ConventionalBiomeTags.IS_TAIGA) || biome.is(ConventionalBiomeTags.IS_SNOWY) || biome.is(ConventionalBiomeTags.IS_MOUNTAIN)) {
            return NORTHERN;
        }
        return TEMPERATE;
    }
}
