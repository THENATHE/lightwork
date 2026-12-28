package com.thenathe.litelights.render.feature.water;

import static org.junit.jupiter.api.Assertions.assertEquals;

import net.minecraft.SharedConstants;
import net.minecraft.core.BlockPos;
import net.minecraft.server.Bootstrap;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.CrossCollisionBlock;
import net.minecraft.world.level.block.WallBlock;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.block.state.properties.WallSide;
import net.minecraft.world.level.material.FluidState;
import org.jspecify.annotations.Nullable;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

/** Which blocks keep the ground under them dry, and how far down the ground is under those that don't. */
class RainGapsTest {
    @BeforeAll
    static void startGame() {
        SharedConstants.tryDetectVersion();
        Bootstrap.bootStrap();
    }

    /** One column, given from its highest block down; air under it. */
    private record Column(BlockState... blocks) implements BlockGetter {
        @Override
        public BlockState getBlockState(BlockPos pos) {
            int down = -pos.getY();
            return down >= 0 && down < blocks.length ? blocks[down] : Blocks.AIR.defaultBlockState();
        }

        @Override
        public FluidState getFluidState(BlockPos pos) {
            return getBlockState(pos).getFluidState();
        }

        @Override
        public @Nullable BlockEntity getBlockEntity(BlockPos pos) {
            return null;
        }

        @Override
        public int getHeight() {
            return 384;
        }

        @Override
        public int getMinY() {
            return -64;
        }
    }

    private static int groundBelow(Object... blocks) {
        BlockState[] column = new BlockState[blocks.length];
        for (int i = 0; i < blocks.length; i++) {
            column[i] = blocks[i] instanceof Block block ? block.defaultBlockState() : (BlockState) blocks[i];
        }
        return new RainGaps().groundBelow(new Column(column), new BlockPos.MutableBlockPos(), 0, 0, 0, -64);
    }

    @Test
    void rainReachesTheGroundUnderThinThings() {
        BlockState crossing = Blocks.OAK_FENCE.defaultBlockState().setValue(CrossCollisionBlock.NORTH, true)
            .setValue(CrossCollisionBlock.SOUTH, true).setValue(CrossCollisionBlock.EAST, true).setValue(CrossCollisionBlock.WEST, true);
        BlockState wallCrossing = Blocks.COBBLESTONE_WALL.defaultBlockState().setValue(WallBlock.NORTH, WallSide.TALL)
            .setValue(WallBlock.SOUTH, WallSide.TALL).setValue(WallBlock.EAST, WallSide.TALL).setValue(WallBlock.WEST, WallSide.TALL);
        for (Object thin : new Object[] {Blocks.OAK_FENCE, crossing, Blocks.NETHER_BRICK_FENCE, Blocks.OAK_FENCE_GATE, Blocks.COBBLESTONE_WALL,
            wallCrossing, Blocks.IRON_BARS, Blocks.GLASS_PANE, Blocks.IRON_CHAIN, Blocks.LANTERN, Blocks.OAK_SIGN, Blocks.OAK_DOOR}) {
            assertEquals(1, groundBelow(thin, Blocks.STONE), thin.toString());
        }
    }

    @Test
    void whatCoversTheFloorKeepsItDry() {
        for (Object cover : new Object[] {Blocks.STONE, Blocks.OAK_SLAB, Blocks.OAK_STAIRS, Blocks.MOSS_CARPET, Blocks.OAK_LEAVES,
            Blocks.CHEST, Blocks.CACTUS, Blocks.COMPOSTER, Blocks.SCAFFOLDING}) {
            assertEquals(0, groundBelow(cover, Blocks.STONE), cover.toString());
        }
    }

    @Test
    void theGroundIsFoundUnderSeveralThinThingsAndAir() {
        assertEquals(2, groundBelow(Blocks.OAK_FENCE, Blocks.OAK_FENCE, Blocks.STONE));
        // A lantern hung from the arm of a lamp post.
        assertEquals(4, groundBelow(Blocks.OAK_FENCE, Blocks.LANTERN, Blocks.AIR, Blocks.AIR, Blocks.GRASS_BLOCK));
        assertEquals(1, groundBelow(Blocks.OAK_FENCE, Blocks.OAK_SLAB, Blocks.STONE), "a slab under a fence is what gets wet");
    }

    @Test
    void waterAndTheDepthsHaveNoGround() {
        assertEquals(0, groundBelow(Blocks.OAK_FENCE, Blocks.WATER, Blocks.STONE));
        assertEquals(0, groundBelow(Blocks.OAK_FENCE.defaultBlockState().setValue(BlockStateProperties.WATERLOGGED, true), Blocks.STONE));
        assertEquals(0, groundBelow(Blocks.OAK_FENCE), "nothing under it within reach");
    }
}
