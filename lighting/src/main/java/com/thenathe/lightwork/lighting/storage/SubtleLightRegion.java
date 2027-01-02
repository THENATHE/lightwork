package com.thenathe.lightwork.lighting.storage;

import com.thenathe.lightwork.lighting.render.SubtleLightAtlas;
import net.caffeinemc.mods.sodium.client.render.chunk.region.RenderRegion;
import org.jspecify.annotations.Nullable;

/** The sections subtle lights shine into that are in the same one of Sodium's regions, by their place in it. */
public final class SubtleLightRegion {
    private final @Nullable SubtleLightSection[] sections = new SubtleLightSection[RenderRegion.REGION_SIZE];
    private int count;

    /** Where the last tile came from. As long as all are on the same page, one draw is enough for the region. */
    private SubtleLightAtlas.@Nullable Page page;

    // what the shader's table has in it
    private boolean tilesChanged = true;
    private int writtenId = -1;
    private int writtenVersion;

    public @Nullable SubtleLightSection get(int index) {
        return sections[index];
    }

    void add(SubtleLightSection section) {
        sections[section.index] = section;
        count++;
    }

    void remove(SubtleLightSection section) {
        sections[section.index] = null;
        count--;
    }

    boolean isEmpty() {
        return count == 0;
    }

    SubtleLightAtlas.Tile allocateTile() {
        SubtleLightAtlas.Tile tile = SubtleLightAtlas.allocate(page);
        page = tile.page;
        tilesChanged = true;
        return tile;
    }

    /** Whether the table has something else for this region, which counts as written from now on. */
    public boolean needsWriting(int id, int version) {
        if (!tilesChanged && writtenId == id && writtenVersion == version) {
            return false;
        }

        tilesChanged = false;
        writtenId = id;
        writtenVersion = version;
        return true;
    }
}
