package com.thenathe.litelights.render.feature.shapes;

import net.fabricmc.fabric.api.client.renderer.v1.mesh.QuadEmitter;
import net.fabricmc.fabric.api.util.TriState;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.block.BlockAndTintGetter;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.util.LightCoordsUtil;
import net.minecraft.world.level.block.state.BlockState;

/**
 * Lights what grows out of a block as Smooth Lighting lights the block itself: each corner gets the light and the shade of the
 * eight blocks nearest to it, half a block in front of the face. For a corner on the face of a whole block those are the four the
 * game takes, so a branch starts out exactly as bright as the bark it comes from and changes slowly from there. Without Smooth
 * Lighting all of it has the light of the block it is in.
 */
final class GrowthLight {
    private static final int SIDE = 5;
    private static final int MIDDLE = 2;

    private final BlockAndTintGetter region;
    private final BlockPos host;
    private final boolean isSmooth = Minecraft.getInstance().options.ambientOcclusion().get();
    private final BlockPos.MutableBlockPos pos = new BlockPos.MutableBlockPos();
    /** Of the blocks around the host, read when they are first needed. A shade of 0 is one that wasn't. */
    private final float[] shades = new float[SIDE * SIDE * SIDE];
    private final int[] lights = new int[SIDE * SIDE * SIDE];
    private final boolean[] isClosed = new boolean[SIDE * SIDE * SIDE];

    GrowthLight(BlockAndTintGetter region, BlockPos host) {
        this.region = region;
        this.host = host;
    }

    /** Ends a quad whose corners and picture are set. {@code place} is the block it is in. */
    void finish(QuadEmitter quad, Direction face, BlockPos place) {
        quad.ambientOcclusion(TriState.FALSE);
        if (!isSmooth) {
            quad.minLightmap(LightCoordsUtil.getLightCoords(region, place)).emit();
            return;
        }
        for (int corner = 0; corner < 4; corner++) {
            light(quad, corner, face);
        }
        quad.emit();
    }

    /** Ends a quad that light comes through from both sides, and that so has the light of its place whichever way it faces. */
    void finishThin(QuadEmitter quad, BlockPos place) {
        quad.ambientOcclusion(TriState.FALSE).minLightmap(LightCoordsUtil.getLightCoords(region, place)).emit();
    }

    private void light(QuadEmitter quad, int corner, Direction face) {
        // from the middle of one block to the middle of the next
        float x = quad.x(corner) + 0.5F * face.getStepX() - 0.5F;
        float y = quad.y(corner) + 0.5F * face.getStepY() - 0.5F;
        float z = quad.z(corner) + 0.5F * face.getStepZ() - 0.5F;
        int blockX = (int) Math.floor(x);
        int blockY = (int) Math.floor(y);
        int blockZ = (int) Math.floor(z);
        float shade = 0.0F;
        float open = 0.0F;
        float blockLight = 0.0F;
        float skyLight = 0.0F;
        for (int near = 0; near < 8; near++) {
            int east = near & 1;
            int up = near >> 1 & 1;
            int south = near >> 2;
            float weight = share(x - blockX, east) * share(y - blockY, up) * share(z - blockZ, south);
            if (weight < 1.0E-4F) {
                continue;
            }
            int cell = read(blockX + east, blockY + up, blockZ + south);
            shade += weight * shades[cell];
            if (!isClosed[cell]) {
                open += weight;
                blockLight += weight * LightCoordsUtil.smoothBlock(lights[cell]);
                skyLight += weight * LightCoordsUtil.smoothSky(lights[cell]);
            }
        }
        if (open > 0.0F) {
            quad.lightmap(corner, LightCoordsUtil.smoothPack(Math.round(blockLight / open), Math.round(skyLight / open)));
        }
        int grey = Math.round(Math.clamp(shade, 0.0F, 1.0F) * 255.0F);
        int colour = quad.color(corner);
        quad.color(corner, colour & 0xFF000000 | scaled(colour >> 16, grey) << 16 | scaled(colour >> 8, grey) << 8 | scaled(colour, grey));
    }

    private static float share(float fraction, int step) {
        return step == 0 ? 1.0F - fraction : fraction;
    }

    private static int scaled(int channel, int by) {
        return (channel & 0xFF) * by / 255;
    }

    private int read(int x, int y, int z) {
        int cell = ((Math.clamp(y, -MIDDLE, MIDDLE) + MIDDLE) * SIDE + Math.clamp(z, -MIDDLE, MIDDLE) + MIDDLE) * SIDE + Math.clamp(x, -MIDDLE, MIDDLE) + MIDDLE;
        if (shades[cell] == 0.0F) {
            pos.setWithOffset(host, x, y, z);
            BlockState state = region.getBlockState(pos);
            shades[cell] = Math.max(state.getShadeBrightness(region, pos), 1.0E-3F);
            isClosed[cell] = state.isSolidRender();
            lights[cell] = LightCoordsUtil.getLightCoords(region, pos);
        }
        return cell;
    }
}
