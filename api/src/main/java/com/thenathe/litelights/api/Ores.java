package com.thenathe.litelights.api;

import net.fabricmc.fabric.api.tag.convention.v2.ConventionalBlockTags;
import net.minecraft.tags.BlockTags;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;

/** What counts as an ore, for every module alike. */
public final class Ores {
    private Ores() {
    }

    /** Vanilla's ores by their tag, and modded ones by the Conventional {@code c:ores} tag. */
    public static boolean isOre(BlockState state) {
        return state.is(BlockTags.ORES) || state.is(ConventionalBlockTags.ORES) || state.is(Blocks.NETHER_QUARTZ_ORE);
    }
}
