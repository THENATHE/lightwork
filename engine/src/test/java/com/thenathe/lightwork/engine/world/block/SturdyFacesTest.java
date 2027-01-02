package com.thenathe.lightwork.engine.world.block;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import net.minecraft.SharedConstants;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.Bootstrap;
import net.minecraft.world.level.EmptyBlockGetter;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.SupportType;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.shapes.VoxelShape;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

class SturdyFacesTest {
    @BeforeAll
    static void startGame() {
        SharedConstants.tryDetectVersion();
        Bootstrap.bootStrap();
    }

    @Test
    @DisplayName("every side of every block state carries what it does in the game")
    void sameForAllStates() {
        SturdyFaces.forget();
        int states = 0;
        for (BlockState state : Block.BLOCK_STATE_REGISTRY) {
            if (state.getBlock().hasDynamicShape()) {
                continue;
            }
            states++;
            VoxelShape shape = state.getBlockSupportShape(EmptyBlockGetter.INSTANCE, BlockPos.ZERO);
            for (Direction direction : Direction.values()) {
                for (SupportType type : SupportType.values()) {
                    boolean ours = SturdyFaces.carries(shape, type, direction,
                            (otherType, otherDirection) -> otherType.isSupporting(state, EmptyBlockGetter.INSTANCE, BlockPos.ZERO, otherDirection));
                    assertEquals(type.isSupporting(state, EmptyBlockGetter.INSTANCE, BlockPos.ZERO, direction), ours, () -> state + " " + type + " " + direction);
                }
            }
        }
        assertTrue(states > 20_000, "only " + states + " states");
    }
}
