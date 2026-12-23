package com.thenathe.headroom.culling;

/** What is left out of the inside of trees. {@link LeafRules} has the rules. */
public enum LeafMode {
    /** Every leaf block is drawn whole, as the game does with Fancy leaves. */
    NONE,
    /** Faces with leaves two blocks deep behind them are left out. */
    HOLLOW,
    /** Leaves closed in on all six sides are drawn without their holes, and the faces against them are left out. */
    SOLID,
    /** As {@link #SOLID}, asking only for the four sides, so the top and bottom of a crown count as well. */
    SOLID_AGGRESSIVE
}
