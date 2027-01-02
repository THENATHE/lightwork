package com.thenathe.panelwork.theme;

/**
 * Something drawn from a palette. Every control of the kit is; a {@link com.thenathe.panelwork.screen.KitScreen}
 * and a {@link com.thenathe.panelwork.list.KitList} hand their own palette to the controls they hold, so a screen
 * sets its flavour in one place.
 */
public interface Themed {
    void usePalette(Palette palette);
}
