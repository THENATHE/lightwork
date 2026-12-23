package com.thenathe.headroom.meshterrain;

import org.jspecify.annotations.Nullable;

/** A section that was just built, with the meshlets for its solid and its cutout faces. */
public interface BuiltMeshlets {
    /** {@code pass} is Sodium's number of it. Null for a pass without faces, and for all of them while mesh terrain is off. */
    @Nullable Meshlets headroom$meshlets(int pass);
}
