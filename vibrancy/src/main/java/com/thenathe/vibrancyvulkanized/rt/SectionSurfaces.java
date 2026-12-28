package com.thenathe.vibrancyvulkanized.rt;

import it.unimi.dsi.fastutil.ints.Int2IntMap;
import it.unimi.dsi.fastutil.ints.Int2IntOpenHashMap;
import java.util.ArrayList;
import java.util.List;
import org.jspecify.annotations.Nullable;
import org.lwjgl.system.MemoryUtil;

/**
 * The surfaces of one chunk section that keep the light bouncing off them, and the lamps in it. A surface is one side of a
 * block, or a side that lies inside of it like the top of a slab. Only surfaces along the axes are here, which leaves out
 * plants, torches and the like.
 *
 * <p>The shader looks a surface up by its block and side: a table has one entry per block, with a bit for each side that is
 * there and the number of the first of them.
 */
final class SectionSurfaces {
    static final int CELLS = 4096;
    /** Six on the outside of the block and six inside of it. */
    static final int SIDES = 12;
    static final int INSIDE = 6;
    static final int BYTES_PER_SURFACE = 20;
    /** Of a surface that has no room in the textures. */
    static final int NO_PAGE = -1;
    /**
     * Under this side a block has the surface that something small in it grows out of, such as a branch in the air beside a trunk.
     * The shaders know it by a sky light that no surface has.
     */
    static final int GROWN_FROM = INSIDE;
    private static final int GROWTH_SKY = 0xFF;

    /** A surface this close to the end of its block counts as being there. The shaders have the same number. */
    private static final float OUTSIDE_DEPTH = 1.0F / 64.0F;
    /** Smaller ones, in parts of a block's side, aren't worth it. */
    private static final float MIN_AREA = 0.24F;

    /** A lamp relative to the section. */
    record Lamp(float x, float y, float z, float radius, float red, float green, float blue) {
    }

    /** What is known about a surface apart from its place. */
    static final class Surface {
        /** Number of the block, y * 256 + z * 16 + x. */
        final int cell;
        final int side;
        /** Distance from the end of the block, in 1/255 block. */
        final int depth;
        final int uvMin;
        final int uvMax;
        final int tint;
        final int glow;
        int sky;
        int page = NO_PAGE;

        private final float area;
        /** Null for a surface of its own. Otherwise the one whose light this place has, which may turn out not to be there. */
        private @Nullable Surface grownFrom;

        Surface(int cell, int side, int depth, int uvMin, int uvMax, int tint, int glow, float area) {
            this.cell = cell;
            this.side = side;
            this.depth = depth;
            this.uvMin = uvMin;
            this.uvMax = uvMax;
            this.tint = tint;
            this.glow = glow;
            this.area = area;
        }

        int direction() {
            return side % INSIDE;
        }

        /** The block in front of it, whose light it gets. */
        boolean isInside() {
            return side >= INSIDE;
        }

        int key() {
            return cell * SIDES + side;
        }

        /** Whether it gets light of its own, and a page to keep that in. */
        boolean isLit() {
            return grownFrom == null;
        }

        boolean looksLike(Surface other) {
            return key() == other.key() && depth == other.depth && uvMin == other.uvMin && uvMax == other.uvMax
                    && tint == other.tint && glow == other.glow
                    && (isLit() ? other.isLit() : !other.isLit() && grownFrom.key() == other.grownFrom.key());
        }
    }

    static final SectionSurfaces EMPTY = new SectionSurfaces(new Surface[0], List.of());

    /** Sorted by block and side. */
    final Surface[] surfaces;
    final List<Lamp> lamps;
    /** Whether the sky reaches any of them. */
    boolean hasSky;

    private SectionSurfaces(Surface[] surfaces, List<Lamp> lamps) {
        this.surfaces = surfaces;
        this.lamps = lamps;
    }

    boolean isEmpty() {
        return surfaces.length == 0;
    }

    boolean looksLike(SectionSurfaces other) {
        if (surfaces.length != other.surfaces.length || !lamps.equals(other.lamps)) {
            return false;
        }
        for (int i = 0; i < surfaces.length; i++) {
            if (!surfaces[i].looksLike(other.surfaces[i])) {
                return false;
            }
        }
        return true;
    }

    long bytes() {
        return bytes(surfaces.length);
    }

    static long bytes(int surfaces) {
        return (long) CELLS * Integer.BYTES + (long) surfaces * BYTES_PER_SURFACE;
    }

    /**
     * The {@code Surfaces} struct of traced_surfaces.glsl. Nothing is read from {@code target}: it is memory for uploads, which
     * the processor can write quickly and only read very slowly. The surfaces of a block follow each other, so its entry is
     * put together here and written once.
     */
    void write(long target) {
        MemoryUtil.memSet(target, 0, (long) CELLS * Integer.BYTES);
        int cell = -1;
        int entry = 0;
        for (int i = 0; i < surfaces.length; i++) {
            Surface surface = surfaces[i];
            if (surface.cell != cell) {
                if (cell >= 0) {
                    MemoryUtil.memPutInt(target + (long) cell * Integer.BYTES, entry);
                }
                cell = surface.cell;
                entry = i << SIDES;
            }
            entry |= 1 << surface.side;

            long record = target + (long) CELLS * Integer.BYTES + (long) i * BYTES_PER_SURFACE;
            boolean isLit = surface.isLit();
            MemoryUtil.memPutInt(record, isLit ? surface.page : surface.grownFrom.page);
            MemoryUtil.memPutInt(record + 4, surface.uvMin);
            MemoryUtil.memPutInt(record + 8, surface.uvMax);
            MemoryUtil.memPutInt(record + 12, surface.tint & 0xFFFFFF | surface.depth << 24);
            MemoryUtil.memPutInt(record + 16, surface.glow & 0xFFFFFF | (isLit ? surface.sky : GROWTH_SKY) << 24);
        }
        if (cell >= 0) {
            MemoryUtil.memPutInt(target + (long) cell * Integer.BYTES, entry);
        }
    }

    /** Whether a quad with these corners is flat along the axes and large enough. */
    static boolean canBeSurface(float[] corners) {
        int axis = flatAxis(corners);
        return axis >= 0 && extent(corners, (axis + 1) % 3) * extent(corners, (axis + 2) % 3) >= MIN_AREA;
    }

    private static int flatAxis(float[] corners) {
        for (int axis = 0; axis < 3; axis++) {
            if (extent(corners, axis) < 1.0e-3F) {
                return axis;
            }
        }
        return -1;
    }

    private static float extent(float[] corners, int axis) {
        float min = corners[axis];
        float max = min;
        for (int corner = 1; corner < 4; corner++) {
            min = Math.min(min, corners[corner * 3 + axis]);
            max = Math.max(max, corners[corner * 3 + axis]);
        }
        return max - min;
    }

    /** Collects surfaces from the quads of a section. */
    static final class Builder {
        private final Surface[][] cells = new Surface[CELLS][];
        private final List<Lamp> lamps = new ArrayList<>();
        /** The key of the surface that each block with something small in it has its light from. */
        private final Int2IntOpenHashMap growths = new Int2IntOpenHashMap();
        private int count;

        void addLamp(Lamp lamp) {
            lamps.add(lamp);
        }

        /** Takes the corners like {@link OpaqueQuads#add}, for a quad of the block at {@code x}, {@code y} and {@code z}. */
        void add(int x, int y, int z, float[] corners, float[] uvs, int tint, int glow) {
            int axis = flatAxis(corners);
            if (axis < 0 || (x | y | z) >>> 4 != 0) {
                return;
            }

            int u = (axis + 1) % 3;
            int v = (axis + 2) % 3;
            float area = extent(corners, u) * extent(corners, v);
            if (area < MIN_AREA) {
                return;
            }

            float around = (corners[3 + u] - corners[u]) * (corners[6 + v] - corners[v]) - (corners[3 + v] - corners[v]) * (corners[6 + u] - corners[u]);
            boolean isPositive = around > 0;
            float inBlock = corners[axis] - (axis == 0 ? x : axis == 1 ? y : z);
            float depth = isPositive ? 1 - inBlock : inBlock;
            if (around == 0 || depth < -OUTSIDE_DEPTH || depth > 1) {
                return;
            }

            // the game's order of directions: down, up, north, south, west, east
            int direction = (axis == 0 ? 4 : axis == 1 ? 0 : 2) + (isPositive ? 1 : 0);
            boolean isOutside = depth < OUTSIDE_DEPTH;
            int side = isOutside ? direction : direction + INSIDE;
            int cell = y << 8 | z << 4 | x;
            Surface[] sides = cells[cell];
            if (sides == null) {
                sides = cells[cell] = new Surface[SIDES];
            }
            // the largest one stands for all, and the first one if there are layers like on the sides of grass
            if (sides[side] != null && sides[side].area >= area) {
                return;
            }
            if (sides[side] == null) {
                count++;
            }
            sides[side] = new Surface(cell, side, isOutside ? 0 : Math.round(depth * 255), pack(uvs, false), pack(uvs, true), tint & 0xFFFFFF, glow & 0xFFFFFF, area);
        }

        /**
         * For a quad of something that grows out of a block, whose middle is outside of that block. It has the light of the side it
         * grows out of, so that it looks like the rest of the block, and because light on something this small would take as many
         * rays as on a whole side. In the next section already it is at the block itself, where the shader looks then.
         */
        void addGrowth(int x, int y, int z, float[] corners) {
            if ((x | y | z) >>> 4 != 0) {
                return;
            }
            int[] block = {x, y, z};
            int[] place = {x, y, z};
            int direction = -1;
            for (int axis = 0; axis < 3; axis++) {
                float middle = (corners[axis] + corners[3 + axis] + corners[6 + axis] + corners[9 + axis]) / 4 - block[axis];
                if (middle < 0 || middle > 1) {
                    direction = (axis == 0 ? 4 : axis == 1 ? 0 : 2) + (middle > 1 ? 1 : 0);
                    place[axis] = Math.clamp(block[axis] + (middle > 1 ? 1 : -1), 0, 15);
                }
            }
            if (direction >= 0) {
                growths.putIfAbsent(place[1] << 8 | place[2] << 4 | place[0], (y << 8 | z << 4 | x) * SIDES + direction);
            }
        }

        private void addGrowths() {
            for (Int2IntMap.Entry growth : growths.int2IntEntrySet()) {
                int cell = growth.getIntKey();
                int direction = growth.getIntValue() % SIDES;
                Surface[] host = cells[growth.getIntValue() / SIDES];
                Surface[] sides = cells[cell];
                if (host == null || host[direction] == null || sides != null && sides[GROWN_FROM] != null) {
                    continue;
                }
                if (sides == null) {
                    sides = cells[cell] = new Surface[SIDES];
                }
                int axis = direction >= 4 ? 0 : direction < 2 ? 1 : 2;
                sides[GROWN_FROM] = new Surface(cell, GROWN_FROM, 0, 0, 0, 0, axis, 0);
                sides[GROWN_FROM].grownFrom = host[direction];
                count++;
            }
        }

        SectionSurfaces build() {
            addGrowths();
            if (count == 0 && lamps.isEmpty()) {
                return EMPTY;
            }
            Surface[] sorted = new Surface[count];
            int next = 0;
            for (Surface[] sides : cells) {
                if (sides != null) {
                    for (Surface surface : sides) {
                        if (surface != null) {
                            sorted[next++] = surface;
                        }
                    }
                }
            }
            return new SectionSurfaces(sorted, List.copyOf(lamps));
        }

        /** The lower or upper end of the texture coordinates. */
        private static int pack(float[] uvs, boolean isUpper) {
            float[] ends = {uvs[0], uvs[1]};
            for (int corner = 1; corner < 4; corner++) {
                for (int axis = 0; axis < 2; axis++) {
                    float value = uvs[corner * 2 + axis];
                    ends[axis] = isUpper ? Math.max(ends[axis], value) : Math.min(ends[axis], value);
                }
            }
            return Math.round(Math.clamp(ends[0], 0.0F, 1.0F) * 65535.0F) | Math.round(Math.clamp(ends[1], 0.0F, 1.0F) * 65535.0F) << 16;
        }
    }
}
