package com.thenathe.litelights.render.feature.shapes;

import com.thenathe.litelights.render.compat.SharedSpaces;
import java.util.ArrayList;
import java.util.Collections;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Predicate;
import net.fabricmc.fabric.api.client.model.loading.v1.wrapper.WrapperBlockStateModel;
import net.fabricmc.fabric.api.client.renderer.v1.mesh.QuadEmitter;
import net.minecraft.client.renderer.block.BlockAndTintGetter;
import net.minecraft.client.renderer.block.dispatch.BlockStateModel;
import net.minecraft.client.renderer.block.dispatch.BlockStateModelPart;
import net.minecraft.client.renderer.block.dispatch.WeightedVariants;
import net.minecraft.client.resources.model.geometry.BakedQuad;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.block.state.BlockState;
import org.jspecify.annotations.Nullable;

/**
 * The model of a block made of flat pictures, with a thickness while its row is on, and the model it wraps otherwise. The
 * thick parts are made when a block is first drawn with them. Any thread.
 */
final class ThickBlockModel extends WrapperBlockStateModel {
    private final FlatBlock kind;
    /** By the flat part. One that has to stay as it is stands for itself. */
    private final Map<BlockStateModelPart, BlockStateModelPart> parts = Collections.synchronizedMap(new IdentityHashMap<>());
    private volatile float madeWith;

    ThickBlockModel(BlockStateModel wrapped, FlatBlock kind) {
        super(wrapped);
        this.kind = kind;
    }

    BlockStateModel flat() {
        return wrapped;
    }

    @Override
    public void collectParts(RandomSource random, List<BlockStateModelPart> output) {
        int before = output.size();
        super.collectParts(random, output);
        if (kind.isOn()) {
            for (int index = before; index < output.size(); index++) {
                output.set(index, thick(output.get(index)));
            }
        }
    }

    @Override
    public void emitQuads(QuadEmitter emitter, BlockAndTintGetter region, BlockPos pos, BlockState state, RandomSource random,
                          Predicate<@Nullable Direction> cullTest) {
        if (!kind.isOn()) {
            super.emitQuads(emitter, region, pos, state, random, cullTest);
            return;
        }
        List<BlockStateModelPart> chosen = new ArrayList<>();
        collectParts(random, chosen);
        // ladder on ladder and cane on cane go on into each other, unless each block has a model of its own by chance
        Predicate<Direction> hasSame = direction -> !(wrapped instanceof WeightedVariants) && region.getBlockState(pos.relative(direction)) == state;
        for (BlockStateModelPart part : chosen) {
            if (part instanceof ThickPart thick && SharedSpaces.isReadingShapes()) {
                for (BakedQuad quad : thick.shadowFaces()) {
                    emitter.fromBakedQuad(quad).emit();
                }
                continue;
            }
            BlockStateModelPart placed = part instanceof ThickPart thick ? thick.joinedTo(hasSame) : part;
            placed.emitQuads(emitter, cullTest);
        }
    }

    @Override
    public @Nullable Object createGeometryKey(BlockAndTintGetter region, BlockPos pos, BlockState state, RandomSource random) {
        // it depends on the blocks around it
        return kind.isOn() ? null : super.createGeometryKey(region, pos, state, random);
    }

    private BlockStateModelPart thick(BlockStateModelPart flat) {
        float thickness = kind.thickness();
        if (madeWith != thickness) {
            parts.clear();
            madeWith = thickness;
        }
        return parts.computeIfAbsent(flat, part -> {
            ThickPart thick = ThickPart.of(part, thickness);
            return thick == null ? part : thick;
        });
    }
}
