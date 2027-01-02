package com.thenathe.lightwork.lighting.ext;

import com.thenathe.lightwork.lighting.air.RegionContents;
import com.thenathe.lightwork.lighting.storage.BlockLightStorage;

public interface RenderRegionExt {
    BlockLightStorage lightwork$getBlockLightStorage();

    /**
     * Changes whenever Sodium moves or replaces any of the region's geometry. Draw lists built from the region's mesh
     * data are only valid while this stays the same.
     */
    int lightwork$getGeometryVersion();

    /** Sodium has no callback for a section getting a new mesh, so that is reported from outside. */
    void lightwork$onGeometryChanged();

    /**
     * What is in the meshes. Its caster version is for those that draw all of them into something that is kept: it leaves out
     * the changes of {@link #lightwork$getGeometryVersion} that can't be seen in a shadow.
     */
    RegionContents lightwork$getContents();
}
