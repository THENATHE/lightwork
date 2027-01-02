package com.thenathe.lightwork.engine.network;

/** Those who see a mob. */
public interface FarViewers {
    /** In blocks. From here on a mob is a few pixels high. */
    double FAR = 64;

    boolean lightwork$areAllFar();
}
