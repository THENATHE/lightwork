package com.thenathe.headroom.meshterrain;

/**
 * Sodium's draws of one region and terrain pass. It makes them again whenever other sections or sides of them are visible, or
 * a section was built, which is also when ours have to be made again.
 */
public interface CountedBatch {
    /** Another number after every change, never 0. */
    int headroom$version();
}
