package com.thenathe.litelights.render.feature.shapes;

import com.thenathe.litelights.render.RenderSettings;
import com.thenathe.litelights.render.RenderSettingsAccess;
import com.thenathe.litelights.render.compat.SharedSpaces;
import com.thenathe.litelights.render.feature.weather.snow.SnowOnGrowths;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.Predicate;
import net.fabricmc.fabric.api.client.model.loading.v1.wrapper.WrapperBlockStateModel;
import net.fabricmc.fabric.api.client.renderer.v1.mesh.QuadEmitter;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.block.BlockAndTintGetter;
import net.minecraft.client.renderer.block.dispatch.BlockStateModel;
import net.minecraft.client.resources.model.geometry.BakedQuad;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.block.LeavesBlock;
import net.minecraft.world.level.block.state.BlockState;
import org.jspecify.annotations.Nullable;

/** The model of a block with what grows out of it ({@link GrowthRules}), and the wrapped model alone while all of that is off. Any thread. */
final class GrowingModel extends WrapperBlockStateModel {
    private final Map<GrowthRules.Placed, List<BakedQuad>> quads = new ConcurrentHashMap<>();

    GrowingModel(BlockStateModel wrapped) {
        super(wrapped);
    }

    @Override
    public void emitQuads(QuadEmitter emitter, BlockAndTintGetter region, BlockPos pos, BlockState state, RandomSource random,
                          Predicate<@Nullable Direction> cullTest) {
        super.emitQuads(emitter, region, pos, state, random, cullTest);
        RenderSettings.Extras extras = RenderSettingsAccess.current().shapes().extras();
        // the shadows have what grows from elsewhere
        if (!extras.isAnyOn() || SharedSpaces.isReadingShapes()) {
            return;
        }
        ClientLevel level = Minecraft.getInstance().level;
        if (level == null) {
            return;
        }
        List<GrowthRules.Placed> growths = GrowthRules.growths(new GrowthWorld(level, region, pos), pos.getX(), pos.getY(), pos.getZ(), extras, false);
        if (growths.isEmpty()) {
            return;
        }
        GrowthLight light = new GrowthLight(region, pos);
        for (GrowthRules.Placed placed : growths) {
            BlockPos place = pos.relative(placed.side());
            for (BakedQuad quad : quads.computeIfAbsent(placed, growth -> GrowthQuads.of(growth, state.getBlock() instanceof LeavesBlock))) {
                emitter.fromBakedQuad(quad);
                if (placed.growth() == Growth.COBWEB) {
                    light.finishThin(emitter, place);
                } else {
                    light.finish(emitter, quad.direction(), place);
                }
            }
            if (placed.growth().takesSnow()) {
                SnowOnGrowths.emit(emitter, region, pos, place, GrowthQuads.tops(placed), (quad, face) -> light.finish(quad, face, place));
            }
        }
    }

    @Override
    public @Nullable Object createGeometryKey(BlockAndTintGetter region, BlockPos pos, BlockState state, RandomSource random) {
        // it depends on the place and the blocks around it
        return RenderSettingsAccess.current().shapes().extras().isAnyOn() ? null : super.createGeometryKey(region, pos, state, random);
    }
}
