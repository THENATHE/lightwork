package com.thenathe.litelights.api;

/** How a light finds out what is in its shadow. */
public enum ShadowMethod {
    /** A depth map drawn ahead and kept until the light or the blocks have changed enough, such as LiteLights' sun map. */
    CACHED_MAP,
    /** A depth map that never falls behind its light, such as LiteLights' sun map in Realtime. */
    REALTIME_MAP,
    /** Rays through the hardware ray tracing scene. */
    RAYS
}
