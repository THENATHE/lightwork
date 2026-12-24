package net.typho.vibrancy.ext;

import com.thenathe.vibrancyvulkanized.air.SectionContents;

public interface ChunkBuildOutputExt {
    /** Never null: what isn't known counts as open. */
    SectionContents vibrancy$getContents();

    void vibrancy$setContents(SectionContents contents);
}
