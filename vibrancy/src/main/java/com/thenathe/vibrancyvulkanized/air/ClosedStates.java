package com.thenathe.vibrancyvulkanized.air;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import net.minecraft.client.renderer.block.BlockStateModelSet;
import net.minecraft.client.renderer.block.dispatch.BlockStateModel;
import net.minecraft.client.renderer.block.dispatch.BlockStateModelPart;
import net.minecraft.client.renderer.chunk.ChunkSectionLayer;
import net.minecraft.core.Direction;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.block.RenderShape;
import net.minecraft.world.level.block.state.BlockState;
import org.jspecify.annotations.Nullable;

/** Which blocks neither light nor sight gets through: full cubes that are drawn without any holes. For all meshing threads. */
final class ClosedStates {
    private static final int FULLY_DARK = 15;
    /** How many times a model that has several looks is asked. */
    private static final int LOOKS = 8;

    private static volatile ClosedStates current = new ClosedStates(null);

    private final @Nullable BlockStateModelSet models;
    private final Map<BlockState, Boolean> known = new ConcurrentHashMap<>();

    private ClosedStates(@Nullable BlockStateModelSet models) {
        this.models = models;
    }

    /** Resource packs can have other models, or holes in the textures. */
    static ClosedStates with(BlockStateModelSet models) {
        ClosedStates states = current;

        if (states.models != models) {
            states = new ClosedStates(models);
            current = states;
        }

        return states;
    }

    boolean isClosed(BlockState state) {
        // the rest of the blocks don't need to be remembered
        if (!state.isSolidRender()) {
            return false;
        }

        // asked first, as handing over how to work it out makes garbage for every block there is
        Boolean isClosed = known.get(state);
        return isClosed == null ? known.computeIfAbsent(state, this::isDrawnClosed) : isClosed;
    }

    /** What a section is made of. */
    @FunctionalInterface
    interface SectionStates {
        BlockState get(int x, int y, int z);
    }

    /** Most blocks are the same as the one before them, so only others are looked up. For one thread, which goes through them once. */
    SectionAir.ClosedBlocks of(SectionStates section) {
        return new SectionAir.ClosedBlocks() {
            private @Nullable BlockState last;
            private boolean isLastClosed;

            @Override
            public boolean isClosed(int x, int y, int z) {
                BlockState state = section.get(x, y, z);

                if (state != last) {
                    last = state;
                    isLastClosed = ClosedStates.this.isClosed(state);
                }

                return isLastClosed;
            }
        };
    }

    private boolean isDrawnClosed(BlockState state) {
        if (state.getLightDampening() < FULLY_DARK || state.getRenderShape() != RenderShape.MODEL) {
            return false;
        }

        BlockStateModel model = models.get(state);

        for (int look = 0; look < LOOKS; look++) {
            List<BlockStateModelPart> parts = new ArrayList<>();
            model.collectParts(RandomSource.create(look), parts);

            for (Direction side : Direction.values()) {
                if (parts.stream().noneMatch(part -> hasSolidSide(part, side))) {
                    return false;
                }
            }
        }

        return true;
    }

    private static boolean hasSolidSide(BlockStateModelPart part, Direction side) {
        return part.getQuads(side).stream().anyMatch(quad -> quad.materialInfo().layer() == ChunkSectionLayer.SOLID);
    }
}
