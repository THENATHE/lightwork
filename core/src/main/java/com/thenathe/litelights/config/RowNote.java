package com.thenathe.litelights.config;

import java.util.Locale;

/** What a row says about itself in a tag, whatever its value. */
public enum RowNote {
    CHANGES_LOOK,
    CHANGES_SOUND,
    CHANGES_GAMEPLAY,
    /** Built but off by default until the final timing round shows a gain. */
    WAITS_FOR_TIMING;

    public String tagKey() {
        return "litelights.tag." + name().toLowerCase(Locale.ROOT);
    }
}
