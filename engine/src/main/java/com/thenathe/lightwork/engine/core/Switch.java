package com.thenathe.lightwork.engine.core;

/** What the player asked of an optimization. Rows no other mod overlaps only offer {@link #ON} and {@link #OFF}. */
public enum Switch {
    /** On, unless an installed mod already does the job. */
    AUTOMATIC,
    /** On, and ahead of an installed mod that does the same where the two can run together. */
    ON,
    OFF
}
