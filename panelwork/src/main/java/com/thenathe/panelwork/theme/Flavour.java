package com.thenathe.panelwork.theme;

/**
 * Which of the two looks a screen is in. Settings, admin menus and anything else that configures the mod are
 * {@link #PANEL}. What belongs to the game itself (a map, a sign's dialog, a list of places to travel to) is
 * {@link #FIELD}.
 */
public enum Flavour {
    PANEL(Palette.PANEL),
    FIELD(Palette.FIELD);

    private final Palette palette;

    Flavour(Palette palette) {
        this.palette = palette;
    }

    public Palette palette() {
        return palette;
    }
}
