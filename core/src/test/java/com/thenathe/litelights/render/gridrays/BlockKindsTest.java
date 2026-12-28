package com.thenathe.litelights.render.gridrays;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import net.minecraft.SharedConstants;
import net.minecraft.server.Bootstrap;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

/** The list of blocks that are left out of the grid though they have a model. */
class BlockKindsTest {
    @BeforeAll
    static void boot() {
        SharedConstants.tryDetectVersion();
        Bootstrap.bootStrap();
    }

    @Test
    void glowLichenIsNothingToARayInEveryState() {
        for (BlockState state : Blocks.GLOW_LICHEN.getStateDefinition().getPossibleStates()) {
            assertTrue(BlockKinds.castsNothing(state), state.toString());
        }
    }

    @Test
    void whatGrowsOrHangsBesideItStillCasts() {
        for (Block block : new Block[] {Blocks.VINE, Blocks.SCULK_VEIN, Blocks.TORCH, Blocks.SHORT_GRASS, Blocks.STONE}) {
            assertFalse(BlockKinds.castsNothing(block.defaultBlockState()), block.toString());
        }
    }
}
