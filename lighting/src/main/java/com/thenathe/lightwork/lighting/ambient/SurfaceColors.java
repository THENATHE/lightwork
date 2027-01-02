package com.thenathe.lightwork.lighting.ambient;

import com.mojang.blaze3d.platform.NativeImage;
import com.thenathe.lightwork.lighting.compat.Offenders;
import com.thenathe.lightwork.lighting.mixin.atlas.SpriteContentsAccessor;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import net.minecraft.client.Minecraft;
import net.minecraft.client.color.block.BlockTintSource;
import net.minecraft.client.renderer.block.dispatch.BlockStateModelPart;
import net.minecraft.client.renderer.texture.SpriteContents;
import net.minecraft.client.resources.model.geometry.BakedQuad;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.util.ARGB;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.EmptyBlockGetter;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.PalettedContainer;
import net.minecraft.world.level.material.MapColor;
import org.jspecify.annotations.Nullable;

/**
 * How much of each colour blocks reflect: what their texture has, for the most part, as with ray tracing. Its colour is that
 * of the top, where the light of the sun falls. Its brightness is halfway to the one on maps, as fewer and coarser rays
 * bring less of the light back than ray tracing does, and that makes up for it. Textures are only read on the render thread,
 * as others could still be reading while resources are loaded again.
 */
final class SurfaceColors {
    private static final float LEVEL_GROUND = MapColor.Brightness.NORMAL.modifier / 255.0F;
    /** Along each side of a texture, however large it is. */
    private static final int TAPS = 16;
    /** Same as in traced_surfaces/light.fsh. */
    private static final int LEAST_ALPHA = 26;

    private final Map<BlockState, Integer> known = new ConcurrentHashMap<>();
    private final Offenders<Block> offenders = new Offenders<>("light that bounces off it has its colour on maps", block -> "The model of " + block);

    /** On the render thread, before the worker sees any of these. */
    void learn(PalettedContainer<BlockState> states) {
        boolean isUnlisted = states.maybeHas(state -> {
            learn(state);
            return false;
        });

        // with very many kinds of blocks a section has no list of its own
        if (isUnlisted) {
            states.getAll(this::learn);
        }
    }

    private void learn(BlockState state) {
        if (!state.isAir() && !known.containsKey(state)) {
            known.put(state, read(state));
        }
    }

    int of(BlockState state) {
        Integer color = known.get(state);
        return color == null ? onMap(state) : color;
    }

    private int read(BlockState state) {
        int[] color = {onMap(state)};
        offenders.guard(state.getBlock(), () -> {
            BakedQuad quad = topQuad(state);

            if (quad == null) {
                return;
            }

            BlockTintSource tint = tintOf(state, quad);
            int texture = averageOf(quad.materialInfo().sprite().contents());

            if (tint != null) {
                texture = ARGB.multiply(texture, tint.color(state)) & 0xFFFFFF;
            }

            if (texture != 0) {
                // the usual tint of grass is bluer than most places have it, the green of maps isn't
                int hue = tint == null ? texture : color[0];
                color[0] = withBrightness(hue, (brightness(texture) + brightness(mapColor(state)) * LEVEL_GROUND) / 2);
            }
        });
        return color[0];
    }

    private static @Nullable BlockTintSource tintOf(BlockState state, BakedQuad quad) {
        int index = quad.materialInfo().tintIndex();
        return index < 0 ? null : Minecraft.getInstance().getBlockColors().getTintSource(state, index);
    }

    /** Null if nothing of the block looks up. */
    private static @Nullable BakedQuad topQuad(BlockState state) {
        List<BlockStateModelPart> parts = new ArrayList<>();
        Minecraft.getInstance().getModelManager().getBlockStateModelSet().get(state).collectParts(RandomSource.create(0), parts);

        for (BlockStateModelPart part : parts) {
            for (Direction side : new Direction[] {Direction.UP, null}) {
                for (BakedQuad quad : part.getQuads(side)) {
                    if (quad.direction() == Direction.UP) {
                        return quad;
                    }
                }
            }
        }

        return null;
    }

    /** Black if there is nothing to see. */
    private static int averageOf(SpriteContents sprite) {
        NativeImage image = ((SpriteContentsAccessor) sprite).lightwork$originalImage();
        int red = 0;
        int green = 0;
        int blue = 0;
        int count = 0;

        for (int y = 0; y < TAPS; y++) {
            for (int x = 0; x < TAPS; x++) {
                int color = image.getPixel(x * sprite.width() / TAPS, y * sprite.height() / TAPS);

                if (ARGB.alpha(color) >= LEAST_ALPHA) {
                    red += ARGB.red(color);
                    green += ARGB.green(color);
                    blue += ARGB.blue(color);
                    count++;
                }
            }
        }

        return count == 0 ? 0 : ARGB.color(red / count, green / count, blue / count) & 0xFFFFFF;
    }

    private static int mapColor(BlockState state) {
        return state.getMapColor(EmptyBlockGetter.INSTANCE, BlockPos.ZERO).col;
    }

    /**
     * Colours on maps are stronger than most textures they stand for, and are the ones of slopes facing north. Level ground is
     * darker. Without that a white room would lose none of its light, however often it is reflected.
     */
    private static int onMap(BlockState state) {
        int color = mapColor(state);
        float grey = brightness(color) * 0.4F;
        return ARGB.color(
                (int) ((ARGB.red(color) * 0.6F + grey) * LEVEL_GROUND),
                (int) ((ARGB.green(color) * 0.6F + grey) * LEVEL_GROUND),
                (int) ((ARGB.blue(color) * 0.6F + grey) * LEVEL_GROUND)) & 0xFFFFFF;
    }

    static float brightness(int color) {
        return ARGB.red(color) * 0.3F + ARGB.green(color) * 0.59F + ARGB.blue(color) * 0.11F;
    }

    /** The same colour lighter or darker. What can't be that bright without losing its colour stays darker. */
    static int withBrightness(int color, float brightness) {
        int brightest = Math.max(ARGB.red(color), Math.max(ARGB.green(color), ARGB.blue(color)));

        if (brightest == 0) {
            return 0;
        }

        float scale = Math.min(brightness / brightness(color), 255.0F / brightest);
        return ARGB.color(Math.round(ARGB.red(color) * scale), Math.round(ARGB.green(color) * scale), Math.round(ARGB.blue(color) * scale)) & 0xFFFFFF;
    }
}
