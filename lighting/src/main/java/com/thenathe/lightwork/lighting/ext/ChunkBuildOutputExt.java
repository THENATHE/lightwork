package com.thenathe.lightwork.lighting.ext;

import com.thenathe.lightwork.lighting.air.SectionContents;

public interface ChunkBuildOutputExt {
    /** Never null: what isn't known counts as open. */
    SectionContents lightwork$getContents();

    void lightwork$setContents(SectionContents contents);
}
