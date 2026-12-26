package com.thenathe.vibrancyvulkanized.rt;

import it.unimi.dsi.fastutil.longs.Long2ObjectOpenHashMap;
import it.unimi.dsi.fastutil.longs.LongArrayList;
import it.unimi.dsi.fastutil.longs.LongIterator;
import it.unimi.dsi.fastutil.longs.LongLinkedOpenHashSet;
import java.util.Arrays;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.SectionPos;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.LightLayer;
import net.minecraft.world.level.chunk.DataLayer;
import net.minecraft.world.level.chunk.LevelChunk;
import org.jspecify.annotations.Nullable;

/**
 * What rays to the sun and moon can meet when they go as far as shadows reach: every section with blocks that light of the sky
 * gets to, or that is next to such a one. All of the ground below would be many times as much, and a ray that starts in the open
 * never gets there, as it ends at the surface.
 */
final class SunSections {
    /** The nearest are taken if there are more. */
    static final int MOST_SECTIONS = 12_288;
    /** Looking through one takes some microseconds. */
    private static final int COLUMNS_PER_FRAME = 64;
    /** How much further than shadows reach the scene goes to the east and west, in sections, for what a low sun shines past. */
    private static final int LOW_SUN_MARGIN = 4;

    private final ClientLevel level;
    /** By the chunk, the sections of it that are needed. Those of chunks that aren't loaded are missing. */
    private final Long2ObjectOpenHashMap<long[]> columns = new Long2ObjectOpenHashMap<>();
    /** Chunks that have to be looked through, in the order they are. */
    private final LongLinkedOpenHashSet due = new LongLinkedOpenHashSet();
    private @Nullable ChunkPos center;
    private int reach;
    private long[] chosen = {};

    SunSections(ClientLevel level) {
        this.level = level;
    }

    /** Sections to the side of the camera's that are needed for shadows up to {@code reach} blocks away. */
    static int radius(int reach) {
        return (reach + 15) / 16 + 1;
    }

    /** The same towards where the sun rises and sets. */
    static int radiusAlongSun(int reach) {
        return radius(reach) + LOW_SUN_MARGIN;
    }

    /** Follows the camera, with a {@code reach} of 0 for none at all. Returns whether {@link #chosen} is different from before. */
    boolean update(SectionPos camera, int reach) {
        if (reach == 0) {
            boolean hadAny = !isEmpty();
            columns.clear();
            due.clear();
            center = null;
            chosen = new long[0];
            return hadAny;
        }

        boolean hasChanged = false;
        if (center == null || center.x() != camera.x() || center.z() != camera.z() || reach != this.reach) {
            center = new ChunkPos(camera.x(), camera.z());
            this.reach = reach;
            hasChanged = columns.keySet().removeIf(column -> !isNeeded(ChunkPos.getX(column), ChunkPos.getZ(column)));
            findNewColumns();
        }
        hasChanged |= lookThrough();
        if (hasChanged) {
            choose();
        }
        return hasChanged;
    }

    private boolean isNeeded(int x, int z) {
        return center != null && Math.abs(x - center.x()) <= radiusAlongSun(reach) && Math.abs(z - center.z()) <= radius(reach)
                && level.getChunkSource().hasChunk(x, z);
    }

    private void findNewColumns() {
        LongArrayList found = new LongArrayList();
        int radiusX = radiusAlongSun(reach);
        int radiusZ = radius(reach);
        for (int x = center.x() - radiusX; x <= center.x() + radiusX; x++) {
            for (int z = center.z() - radiusZ; z <= center.z() + radiusZ; z++) {
                long column = ChunkPos.pack(x, z);
                if (isNeeded(x, z) && !columns.containsKey(column)) {
                    found.add(column);
                }
            }
        }
        found.sort((a, b) -> Long.compare(distanceOf(a), distanceOf(b)));
        due.addAll(found);
    }

    private long distanceOf(long column) {
        long x = ChunkPos.getX(column) - center.x();
        long z = ChunkPos.getZ(column) - center.z();
        return x * x + z * z;
    }

    private long distanceOfSection(long section) {
        return distanceOf(ChunkPos.pack(SectionPos.x(section), SectionPos.z(section)));
    }

    private boolean lookThrough() {
        boolean hasChanged = false;
        LongIterator next = due.iterator();
        for (int i = 0; i < COLUMNS_PER_FRAME && next.hasNext(); i++) {
            long column = next.nextLong();
            next.remove();
            int x = ChunkPos.getX(column);
            int z = ChunkPos.getZ(column);
            if (isNeeded(x, z)) {
                long[] sections = sectionsInLight(level.getChunk(x, z));
                hasChanged |= !Arrays.equals(sections, columns.put(column, sections));
            } else {
                hasChanged |= columns.remove(column) != null;
            }
        }
        return hasChanged;
    }

    private long[] sectionsInLight(LevelChunk chunk) {
        LongArrayList found = new LongArrayList();
        int x = chunk.getPos().x();
        int z = chunk.getPos().z();
        for (int y = level.getMinSectionY(); y <= level.getMaxSectionY(); y++) {
            if (!chunk.getSection(chunk.getSectionIndexFromSectionY(y)).hasOnlyAir() && isNextToLight(x, y, z)) {
                found.add(SectionPos.asLong(x, y, z));
            }
        }
        return found.toLongArray();
    }

    private boolean isNextToLight(int x, int y, int z) {
        if (hasSkyLight(x, y, z)) {
            return true;
        }
        for (Direction side : Direction.values()) {
            if (hasSkyLight(x + side.getStepX(), y + side.getStepY(), z + side.getStepZ())) {
                return true;
            }
        }
        return false;
    }

    private boolean hasSkyLight(int x, int y, int z) {
        if (!level.getChunkSource().hasChunk(x, z)) {
            return false;
        }
        DataLayer light = level.getLightEngine().getLayerListener(LightLayer.SKY).getDataLayerData(SectionPos.of(x, y, z));
        // there is none above everything there is, and before it has arrived
        return light == null || hasAny(light);
    }

    private static boolean hasAny(DataLayer light) {
        if (light.isEmpty()) {
            return false;
        }
        for (byte two : light.getData()) {
            if (two != 0) {
                return true;
            }
        }
        return false;
    }

    private void choose() {
        LongArrayList found = new LongArrayList();
        for (long[] sections : columns.values()) {
            found.addElements(found.size(), sections);
        }
        if (found.size() > MOST_SECTIONS) {
            found.sort((a, b) -> Long.compare(distanceOfSection(a), distanceOfSection(b)));
            found.size(MOST_SECTIONS);
        }
        chosen = found.toLongArray();
    }

    long[] chosen() {
        return chosen;
    }

    boolean isEmpty() {
        return chosen.length == 0;
    }

    /** Whether all chunks have been looked through. */
    boolean isSettled() {
        return due.isEmpty();
    }

    void blockChanged(BlockPos pos) {
        lookAgain(pos.getX() >> 4, pos.getZ() >> 4);
    }

    /** For light in one chunk, which counts for those next to it as well. */
    void lightChanged(int x, int z) {
        lookAgain(x, z);
        for (Direction side : Direction.Plane.HORIZONTAL) {
            lookAgain(x + side.getStepX(), z + side.getStepZ());
        }
    }

    void chunkLoaded(int x, int z) {
        lightChanged(x, z);
    }

    private void lookAgain(int x, int z) {
        if (isNeeded(x, z)) {
            due.add(ChunkPos.pack(x, z));
        }
    }
}
