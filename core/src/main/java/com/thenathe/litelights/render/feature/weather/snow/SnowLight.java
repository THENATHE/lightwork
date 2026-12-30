package com.thenathe.litelights.render.feature.weather.snow;

import java.util.function.Supplier;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.BlockAndLightGetter;
import net.minecraft.world.level.LightLayer;
import org.jspecify.annotations.Nullable;

/**
 * How light it is where snow could lie, as the world says that a chunk mesh is built from. Not every such world can say it:
 * Joinery hands a fence that shares its space a world of its own, and that asks the light engine of the one around it. Sodium's
 * copy of a section has none and throws. The level itself is asked then, as the game's own chunk meshes do on their threads.
 */
final class SnowLight {
    /** The last kind of world that couldn't say it, so that each of its blocks isn't another exception. */
    private static volatile @Nullable Class<?> cannotSay;

    private SnowLight() {
    }

    static int at(BlockAndLightGetter world, LightLayer layer, BlockPos pos) {
        return at(world, () -> VisualSnow.state().level(), layer, pos);
    }

    static int at(BlockAndLightGetter world, Supplier<? extends @Nullable BlockAndLightGetter> level, LightLayer layer, BlockPos pos) {
        if (world.getClass() != cannotSay) {
            try {
                return world.getBrightness(layer, pos);
            } catch (UnsupportedOperationException withoutLightEngine) {
                cannotSay = world.getClass();
            }
        }
        BlockAndLightGetter whole = level.get();
        return whole == null ? 0 : whole.getBrightness(layer, pos);
    }
}
