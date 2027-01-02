package com.thenathe.lightwork.engine.culling;

/** What is left out of the inside of trees. {@link LeafRules} has the rules. */
public enum LeafMode {
    /** Nothing: trees look as the game's Fancy leaves do. */
    NONE,
    /** A face, if the next two blocks in the direction it looks are leaves as well. Holes stay holes. */
    HOLLOW,
    /** A leaf block with no gap around it loses its holes. Its neighbours lose the face they turn to it, which can't be seen any more. */
    SOLID,
    /** {@link #SOLID}, but a gap above or below doesn't count. */
    SOLID_AGGRESSIVE
}
