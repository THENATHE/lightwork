package com.thenathe.lightwork.api;

/** How a light finds out what is in its shadow. */
public enum ShadowMethod {
    /**
     * Grid rays, in the mode Grid. The name is from when a depth map was drawn ahead and kept for a while; there is no such map
     * any more, and nothing tells this from {@link #REALTIME_MAP} but the mode that asks.
     */
    CACHED_MAP,
    /** Grid rays, in Realtime and wherever Ray Traced leaves the sun to them. Once a depth map that kept up with its light. */
    REALTIME_MAP,
    /** Rays through the hardware ray tracing scene. */
    RAYS
}
