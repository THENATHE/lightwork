package com.thenathe.vibrancyvulkanized.rt;

import net.minecraft.core.BlockPos;
import net.minecraft.world.level.BlockAndLightGetter;
import net.minecraft.world.level.LightLayer;
import net.minecraft.world.level.block.state.BlockState;
import org.lwjgl.system.MemoryUtil;

/**
 * What the opaque blocks of a section look like, for rays that see them in a mirror. The quads in the acceleration structure
 * are joined over many blocks and have no texture any more, so the shader looks up the block it met: a table has one entry per
 * block, with a bit for each side that is there and the number of the first of them. See {@code traced_reflections.glsl}.
 *
 * <p>{@link #readLight} gives the light in and around the section, which comes to the graphics card on its own, as it changes
 * without the blocks doing so.
 */
final class SectionLooks {
    static final int CELLS = 4096;
    /** Six on the outside of the block and six inside of it, in the order of {@link SectionSurfaces}. */
    static final int SIDES = 12;
    private static final int INSIDE = 6;
    /** Of a quad that isn't flat along the axes. */
    static final int NO_SIDE = 15;
    static final int BYTES_PER_LOOK = 20;
    private static final int HEADER_BYTES = 8;

    /** The section and one block around it, so that light is smooth across its borders. */
    static final int LIGHT_SIZE = 18;
    static final int LIGHT_BYTES = LIGHT_SIZE * LIGHT_SIZE * LIGHT_SIZE;
    /** In place of the light of a block that fills all of its space. The brightest there is is kept one step below that. */
    static final int SOLID = 255;

    /** A quad this close to the end of its block counts as being there. The shader has the same number. */
    private static final float OUTSIDE_DEPTH = 1.0F / 64.0F;

    /** One side of a block: where its quad is on it, and the texture coordinates at three of the corners. */
    private record Look(int start, int alongU, int alongV, int rectangle, int tintAndLight, float area) {
    }

    private final Look[][] cells = new Look[CELLS][];
    private int count;

    /** Takes the corners like {@link OpaqueQuads#add}, for a quad of the block at {@code x}, {@code y} and {@code z}. */
    void add(BlockState state, int x, int y, int z, float[] corners, float[] uvs, int tint) {
        int direction = directionOf(corners);
        if (direction == NO_SIDE || (x | y | z) >>> 4 != 0) {
            return;
        }
        int axis = axisOf(direction);
        int u = (axis + 1) % 3;
        int v = (axis + 2) % 3;
        int[] block = {x, y, z};
        float inBlock = corners[axis] - block[axis];
        float depth = (direction & 1) == 1 ? 1 - inBlock : inBlock;
        int side = depth < OUTSIDE_DEPTH ? direction : direction + INSIDE;

        float minU = least(corners, u);
        float maxU = most(corners, u);
        float minV = least(corners, v);
        float maxV = most(corners, v);
        float area = (maxU - minU) * (maxV - minV);
        int cell = y << 8 | z << 4 | x;
        Look[] sides = cells[cell];
        if (sides == null) {
            sides = cells[cell] = new Look[SIDES];
        }
        // the largest one stands for all, and the first one if there are layers like on the sides of grass
        if (sides[side] != null && sides[side].area >= area) {
            return;
        }
        if (sides[side] == null) {
            count++;
        }

        int rectangle = part(minU - block[u]) | part(minV - block[v]) << 8 | part(maxU - block[u]) << 16 | part(maxV - block[v]) << 24;
        sides[side] = new Look(uvAt(corners, uvs, u, minU, v, minV), uvAt(corners, uvs, u, maxU, v, minV), uvAt(corners, uvs, u, minU, v, maxV),
                rectangle, tint & 0xFFFFFF | state.getLightEmission() << 24, area);
    }

    private static int part(float inBlock) {
        return Math.round(Math.clamp(inBlock, 0.0F, 1.0F) * 255.0F);
    }

    /** The texture coordinates of the corner closest to a place on the quad. */
    private static int uvAt(float[] corners, float[] uvs, int u, float atU, int v, float atV) {
        int closest = 0;
        float distance = Float.MAX_VALUE;
        for (int corner = 0; corner < 4; corner++) {
            float away = Math.abs(corners[corner * 3 + u] - atU) + Math.abs(corners[corner * 3 + v] - atV);
            if (away < distance) {
                distance = away;
                closest = corner;
            }
        }
        return Math.round(Math.clamp(uvs[closest * 2], 0.0F, 1.0F) * 65535.0F) | Math.round(Math.clamp(uvs[closest * 2 + 1], 0.0F, 1.0F) * 65535.0F) << 16;
    }

    /** Which way a quad faces, in the game's order of directions: down, up, north, south, west, east. */
    static int directionOf(float[] corners) {
        for (int axis = 0; axis < 3; axis++) {
            if (most(corners, axis) - least(corners, axis) < 1.0e-3F) {
                int u = (axis + 1) % 3;
                int v = (axis + 2) % 3;
                float around = (corners[3 + u] - corners[u]) * (corners[6 + v] - corners[v]) - (corners[3 + v] - corners[v]) * (corners[6 + u] - corners[u]);
                return around == 0 ? NO_SIDE : (axis == 0 ? 4 : axis == 1 ? 0 : 2) + (around > 0 ? 1 : 0);
            }
        }
        return NO_SIDE;
    }

    private static int axisOf(int direction) {
        return direction < 2 ? 1 : direction < 4 ? 2 : 0;
    }

    private static float least(float[] corners, int axis) {
        return Math.min(Math.min(corners[axis], corners[3 + axis]), Math.min(corners[6 + axis], corners[9 + axis]));
    }

    private static float most(float[] corners, int axis) {
        return Math.max(Math.max(corners[axis], corners[3 + axis]), Math.max(corners[6 + axis], corners[9 + axis]));
    }

    /** With what {@link SectionMesh#sides} says about each quad. */
    long bytes(int quads) {
        return HEADER_BYTES + CELLS * 4L + (long) count * BYTES_PER_LOOK + (quads + 3 & ~3);
    }

    /** The {@code Looks} struct of traced_reflections.glsl. */
    void write(long target, int opaqueQuads, byte[] quadSides) {
        long table = target + HEADER_BYTES;
        long records = table + CELLS * 4L;
        MemoryUtil.memPutInt(target, count);
        MemoryUtil.memPutInt(target + 4, opaqueQuads);
        int next = 0;
        for (int cell = 0; cell < CELLS; cell++) {
            int entry = 0;
            Look[] sides = cells[cell];
            if (sides != null) {
                entry = next << SIDES;
                for (int side = 0; side < SIDES; side++) {
                    if (sides[side] != null) {
                        entry |= 1 << side;
                        writeLook(records + (long) next * BYTES_PER_LOOK, sides[side]);
                        next++;
                    }
                }
            }
            MemoryUtil.memPutInt(table + cell * 4L, entry);
        }
        long sides = records + (long) count * BYTES_PER_LOOK;
        for (int quad = 0; quad < quadSides.length; quad++) {
            MemoryUtil.memPutByte(sides + quad, quadSides[quad]);
        }
    }

    private static void writeLook(long record, Look look) {
        MemoryUtil.memPutInt(record, look.start);
        MemoryUtil.memPutInt(record + 4, look.alongU);
        MemoryUtil.memPutInt(record + 8, look.alongV);
        MemoryUtil.memPutInt(record + 12, look.rectangle);
        MemoryUtil.memPutInt(record + 16, look.tintAndLight);
    }

    /** The light of the sky in the upper half of each byte and that of blocks in the lower one, x first, then z and y. */
    static byte[] readLight(BlockAndLightGetter level, BlockPos origin) {
        byte[] light = new byte[LIGHT_BYTES];
        BlockPos.MutableBlockPos pos = new BlockPos.MutableBlockPos();
        int next = 0;
        for (int y = -1; y < LIGHT_SIZE - 1; y++) {
            for (int z = -1; z < LIGHT_SIZE - 1; z++) {
                for (int x = -1; x < LIGHT_SIZE - 1; x++) {
                    pos.set(origin.getX() + x, origin.getY() + y, origin.getZ() + z);
                    BlockState state = level.getBlockState(pos);
                    light[next++] = (byte) (state.isSolidRender() && state.getLightEmission() == 0 ? SOLID
                            : pack(level.getBrightness(LightLayer.SKY, pos), level.getBrightness(LightLayer.BLOCK, pos)));
                }
            }
        }
        return light;
    }

    static int pack(int sky, int block) {
        return Math.min(sky << 4 | block, SOLID - 1);
    }
}
