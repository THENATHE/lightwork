package com.thenathe.lightwork.engine.world.structure;

/** The game's store of structure pieces, which can let go of those that weren't used for a while. */
public interface IdleTemplates {
    int MINUTES_KEPT = 10;

    void lightwork$dropIdle();
}
