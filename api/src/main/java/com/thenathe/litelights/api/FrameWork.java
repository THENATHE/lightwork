package com.thenathe.litelights.api;

/**
 * What the mod has done that comes in bursts, such as when chunks arrive, counted since the game started. Tests take the
 * difference from one frame to the next to see which work comes all at once. Nothing else reads it. Render thread only.
 */
public final class FrameWork {
    public enum Kind {
        /** Buffers of the ray tracing scene and of the block grid that were made, and what they hold. */
        BUFFERS_MADE,
        BUFFER_BYTES,
        /** Chunk sections that got structures for hardware rays, and how many triangles those have. */
        SECTIONS_BUILT,
        TRIANGLES_BUILT,
        SECTIONS_COMPACTED,
        /** How often the scene around the camera was put together, and of how many structures. */
        SCENES_BUILT,
        SCENE_STRUCTURES,
        FAR_SCENES_BUILT,
        /** Sections that were gone through to find out which are wanted, or which need a mesh. */
        SCENE_SECTIONS_SEEN,
        /** Sections handed to the threads that mesh for hardware rays. */
        MESHES_ASKED_FOR,
        SURFACE_RAYS,
        /** Sections of the block grid that were copied for its threads, and the words that went to the graphics card. */
        GRID_SECTIONS_COPIED,
        GRID_WORDS_SENT,
        /** How often lamps were sorted into their grid, and how many entries its lists have. */
        LAMP_GRIDS_BUILT,
        LAMP_GRID_ENTRIES,
        /** The same for the lights that move. */
        MOVING_GRIDS_BUILT,
        MOVING_GRID_ENTRIES,
        LAMP_WALLS_MEASURED,
        LAMPS_COLLECTED,
        /** Lamps whose rays are sent for every pixel in reach, whatever Shadow refresh says. */
        LAMPS_WITH_ALL_RAYS,
        /** Blocks looked at for the clear room around lamps. */
        CLEARANCE_BLOCKS,
        MOVER_BOXES_PLACED,
        /** Sections copied for the threads that work out bounced light, and tiles of it that went to the graphics card. */
        LIGHT_SNAPSHOTS,
        LIGHT_TILES_SENT
    }

    private static final long[] COUNTS = new long[Kind.values().length];

    private FrameWork() {
    }

    public static void count(Kind kind, long amount) {
        COUNTS[kind.ordinal()] += amount;
        if (FrameLog.isOn()) {
            FrameLog.add("n " + kind, amount);
        }
    }

    public static long total(Kind kind) {
        return COUNTS[kind.ordinal()];
    }
}
