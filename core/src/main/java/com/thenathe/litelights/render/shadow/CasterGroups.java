package com.thenathe.litelights.render.shadow;

import com.mojang.renderpearl.api.buffers.GpuBuffer;
import com.thenathe.litelights.render.shadow.ShadowCasterStore.SectionCasters;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.core.SectionPos;

/**
 * The sections with casters, put together by what one draw call can take: those in the same buffer and
 * in the same tile, a cube {@link #TILE_SECTIONS} sections wide. A vertex knows where its section is within the
 * tile (see {@link CasterMesh}), so all of a group share one transform.
 */
final class CasterGroups {
    /** The three numbers in a vertex have five bits each. */
    static final int TILE_SECTIONS = 32;
    /** Tiles begin eight sections below 0, so that all of the Overworld's height is in one. */
    private static final int LOWEST_SECTION = -8;

    static final class Group {
        final GpuBuffer buffer;
        final int tileX;
        final int tileY;
        final int tileZ;
        final List<SectionCasters> sections = new ArrayList<>();

        private Group(GpuBuffer buffer, int tileX, int tileY, int tileZ) {
            this.buffer = buffer;
            this.tileX = tileX;
            this.tileY = tileY;
            this.tileZ = tileZ;
        }

        double originX() {
            return originOfTile(tileX);
        }

        double originY() {
            return originOfTile(tileY) + LOWEST_SECTION * 16.0;
        }

        double originZ() {
            return originOfTile(tileZ);
        }

        private boolean takes(SectionCasters casters) {
            long key = casters.sectionKey();
            return buffer == casters.buffer() && tileX == tile(SectionPos.x(key))
                && tileY == tile(SectionPos.y(key) - LOWEST_SECTION) && tileZ == tile(SectionPos.z(key));
        }
    }

    private final List<Group> groups = new ArrayList<>();
    private int largestQuadCount;

    List<Group> all() {
        return groups;
    }

    void add(SectionCasters casters) {
        Group group = find(casters);
        if (group == null) {
            long key = casters.sectionKey();
            group = new Group(casters.buffer(), tile(SectionPos.x(key)), tile(SectionPos.y(key) - LOWEST_SECTION), tile(SectionPos.z(key)));
            groups.add(group);
        }
        group.sections.add(casters);
        largestQuadCount = Math.max(largestQuadCount, casters.quadCount());
    }

    void remove(SectionCasters casters) {
        Group group = find(casters);
        if (group == null) {
            return;
        }
        // the order means nothing, so the last one can fill the gap
        int index = group.sections.indexOf(casters);
        SectionCasters last = group.sections.removeLast();
        if (index < group.sections.size()) {
            group.sections.set(index, last);
        }
        if (group.sections.isEmpty()) {
            groups.remove(group);
        }
    }

    /** The most quads that a section has, or had: an index buffer for this many does for all of them. */
    int largestQuadCount() {
        return largestQuadCount;
    }

    void clear() {
        groups.clear();
    }

    private Group find(SectionCasters casters) {
        for (Group group : groups) {
            if (group.takes(casters)) {
                return group;
            }
        }
        return null;
    }

    /** Where a section is within its tile, as the vertices have it: five bits each for x, y and z. */
    static int placeInTile(long sectionKey) {
        int x = SectionPos.x(sectionKey) & TILE_SECTIONS - 1;
        int y = SectionPos.y(sectionKey) - LOWEST_SECTION & TILE_SECTIONS - 1;
        int z = SectionPos.z(sectionKey) & TILE_SECTIONS - 1;
        return x | y << 5 | z << 10;
    }

    /** Whether two sections are in the same tile, so that one transform does for the vertices of both. */
    static boolean inSameTile(long sectionKey, long otherKey) {
        return tile(SectionPos.x(sectionKey)) == tile(SectionPos.x(otherKey))
            && tile(SectionPos.y(sectionKey) - LOWEST_SECTION) == tile(SectionPos.y(otherKey) - LOWEST_SECTION)
            && tile(SectionPos.z(sectionKey)) == tile(SectionPos.z(otherKey));
    }

    /** Where the tile of a section begins, in blocks. */
    static double tileOriginX(long sectionKey) {
        return originOfTile(tile(SectionPos.x(sectionKey)));
    }

    static double tileOriginY(long sectionKey) {
        return originOfTile(tile(SectionPos.y(sectionKey) - LOWEST_SECTION)) + LOWEST_SECTION * 16.0;
    }

    static double tileOriginZ(long sectionKey) {
        return originOfTile(tile(SectionPos.z(sectionKey)));
    }

    private static double originOfTile(int tile) {
        return tile * TILE_SECTIONS * 16.0;
    }

    private static int tile(int section) {
        return Math.floorDiv(section, TILE_SECTIONS);
    }
}
