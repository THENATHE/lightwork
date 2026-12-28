package com.thenathe.litelights.render.feature.weather.snow;

import java.util.List;
import java.util.function.BiConsumer;
import net.fabricmc.fabric.api.client.renderer.v1.mesh.QuadEmitter;
import net.minecraft.client.renderer.block.BlockAndTintGetter;
import net.minecraft.client.renderer.chunk.ChunkSectionLayer;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.Holder;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.level.block.Blocks;

/**
 * Fake snow on the small things that grow out of blocks (3D Details): cactus arms, branches, pebbles. They lie in the space of a
 * block of air and are snowed under the same rule as a block there would be ({@link FakeSnow}): in the open, in the season, in
 * the cold. Thinner than on a block, as there is less for it to lie on, and without the overlay over the edges.
 */
public final class SnowOnGrowths {
    private static final float PIXEL = 1.0F / 16.0F;
    private static final int MOST_PIXELS = 2;

    private SnowOnGrowths() {
    }

    /**
     * {@code place} is the space it is in, and the block that is being drawn is wherever {@code emitter} is. {@code tops} are
     * {x, z, x, z, height} in that space. {@code finish} lights a quad and ends it.
     */
    public static void emit(QuadEmitter emitter, BlockAndTintGetter region, BlockPos host, BlockPos place, List<float[]> tops,
                            BiConsumer<QuadEmitter, Direction> finish) {
        SnowState snow = VisualSnow.state();
        if (!snow.drawsAny() || !snow.blocks()) {
            return;
        }
        Holder<Biome> biome = region.getBiomeFabric(place);
        if (biome == null) {
            return;
        }
        int layers = FakeSnow.layers(snow, region, biome, place, place, true);
        if (layers <= 0 || !FakeSnow.topOfColumn(region, place, Blocks.AIR.defaultBlockState())) {
            return;
        }
        float height = Math.min(layers, MOST_PIXELS) * PIXEL;
        int x = place.getX() - host.getX();
        int y = place.getY() - host.getY();
        int z = place.getZ() - host.getZ();
        for (float[] top : tops) {
            box(emitter, snow.sprite(), top, height, x, y, z, finish);
        }
    }

    private static void box(QuadEmitter emitter, TextureAtlasSprite sprite, float[] top, float height, int x, int y, int z,
                            BiConsumer<QuadEmitter, Direction> finish) {
        float west = top[0];
        float north = top[1];
        float east = top[2];
        float south = top[3];
        float bottom = top[4];
        float upper = bottom + height;
        quad(emitter, sprite, Direction.UP, finish, x, y, z, new float[][] {{west, upper, north}, {west, upper, south}, {east, upper, south}, {east, upper, north}});
        quad(emitter, sprite, Direction.NORTH, finish, x, y, z, new float[][] {{east, upper, north}, {east, bottom, north}, {west, bottom, north}, {west, upper, north}});
        quad(emitter, sprite, Direction.SOUTH, finish, x, y, z, new float[][] {{west, upper, south}, {west, bottom, south}, {east, bottom, south}, {east, upper, south}});
        quad(emitter, sprite, Direction.WEST, finish, x, y, z, new float[][] {{west, upper, north}, {west, bottom, north}, {west, bottom, south}, {west, upper, south}});
        quad(emitter, sprite, Direction.EAST, finish, x, y, z, new float[][] {{east, upper, south}, {east, bottom, south}, {east, bottom, north}, {east, upper, north}});
    }

    private static void quad(QuadEmitter emitter, TextureAtlasSprite sprite, Direction face, BiConsumer<QuadEmitter, Direction> finish, int x, int y, int z,
                             float[][] corners) {
        for (int corner = 0; corner < 4; corner++) {
            float[] place = corners[corner];
            float across = face.getAxis() == Direction.Axis.X ? place[2] : place[0];
            float along = face.getAxis() == Direction.Axis.Y ? place[2] : 1.0F - place[1];
            emitter.pos(corner, x + place[0], y + place[1], z + place[2]);
            emitter.uv(corner, sprite.getU(Math.clamp(across, 0.0F, 1.0F)), sprite.getV(Math.clamp(along, 0.0F, 1.0F)));
            emitter.color(corner, -1);
        }
        emitter.nominalFace(face);
        emitter.cullFace(null);
        emitter.tintIndex(-1);
        emitter.chunkLayer(ChunkSectionLayer.SOLID);
        finish.accept(emitter, face);
    }
}
