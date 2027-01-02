package com.thenathe.lightwork.engine.culling;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.block.BlockStateModelSet;
import net.minecraft.client.renderer.block.dispatch.BlockStateModel;
import net.minecraft.client.renderer.block.dispatch.BlockStateModelPart;
import net.minecraft.client.resources.model.geometry.BakedQuad;
import net.minecraft.core.Direction;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.block.state.BlockState;
import org.joml.Vector3fc;

/** Whether leaves are a plain full block in the resource packs in use. Asked by every thread that meshes chunks. */
final class LeafModels {
    /** Answers for one set of models. A resource reload makes another set. */
    private record Known(BlockStateModelSet models, Map<BlockState, Boolean> isFull) {
    }

    /** A model can have variants, which are picked by chance. All that turn up have to be full. */
    private static final int TRIES = 16;

    private static volatile Known known = new Known(null, Map.of());

    private LeafModels() {
    }

    static boolean isFullBlock(BlockState state) {
        BlockStateModelSet models = Minecraft.getInstance().getModelManager().getBlockStateModelSet();
        Known current = known;
        if (current.models != models) {
            current = new Known(models, new ConcurrentHashMap<>());
            known = current;
        }
        // computeIfAbsent can take a lock even for a state it has
        Boolean isFull = current.isFull.get(state);
        return isFull != null ? isFull : current.isFull.computeIfAbsent(state, key -> isFullBlock(models.get(key)));
    }

    private static boolean isFullBlock(BlockStateModel model) {
        RandomSource random = RandomSource.create(0);
        List<BlockStateModelPart> parts = new ArrayList<>();
        for (int seed = 0; seed < TRIES; seed++) {
            random.setSeed(seed);
            parts.clear();
            model.collectParts(random, parts);
            if (!isFullBlock(parts)) {
                return false;
            }
        }
        return true;
    }

    private static boolean isFullBlock(List<BlockStateModelPart> parts) {
        for (BlockStateModelPart part : parts) {
            if (!part.getQuads(null).isEmpty()) {
                return false;
            }
        }
        for (Direction direction : Direction.values()) {
            if (parts.stream().noneMatch(part -> part.getQuads(direction).stream().anyMatch(quad -> coversSide(quad, direction)))) {
                return false;
            }
        }
        return true;
    }

    /** Whether the four corners of the quad are those of the block's side. */
    static boolean coversSide(BakedQuad quad, Direction side) {
        int corners = 0;
        for (int i = 0; i < BakedQuad.VERTEX_COUNT; i++) {
            Vector3fc position = quad.position(i);
            int corner = 0;
            for (int axis = 0; axis < 3; axis++) {
                float value = position.get(axis);
                if (Math.abs(value - Math.round(value)) > 1.0e-4F || Math.round(value) < 0 || Math.round(value) > 1) {
                    return false;
                }
                corner |= Math.round(value) << axis;
            }
            int axis = side.getAxis().ordinal();
            if ((corner >> axis & 1) != (side.getAxisDirection() == Direction.AxisDirection.POSITIVE ? 1 : 0)) {
                return false;
            }
            corners |= 1 << corner;
        }
        return Integer.bitCount(corners) == 4;
    }
}
