package com.thenathe.litelights.farterrain.api;

import net.minecraft.world.level.block.state.BlockState;

/** @deprecated use {@link com.thenathe.lightwork.farterrain.api.PredictedSquare} */
@Deprecated
public interface PredictedSquare extends com.thenathe.lightwork.farterrain.api.PredictedSquare {
    /** The square as the old type. */
    static PredictedSquare of(com.thenathe.lightwork.farterrain.api.PredictedSquare square) {
        return new PredictedSquare() {
            @Override
            public String dimension() {
                return square.dimension();
            }

            @Override
            public long seed() {
                return square.seed();
            }

            @Override
            public int minX() {
                return square.minX();
            }

            @Override
            public int minZ() {
                return square.minZ();
            }

            @Override
            public int size() {
                return square.size();
            }

            @Override
            public int minY() {
                return square.minY();
            }

            @Override
            public int height() {
                return square.height();
            }

            @Override
            public BlockState getBlock(int x, int y, int z) {
                return square.getBlock(x, y, z);
            }

            @Override
            public void setBlock(int x, int y, int z, BlockState state) {
                square.setBlock(x, y, z, state);
            }

            @Override
            public int topY(int x, int z) {
                return square.topY(x, z);
            }
        };
    }
}
