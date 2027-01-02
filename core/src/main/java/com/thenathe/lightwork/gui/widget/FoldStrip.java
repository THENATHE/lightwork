package com.thenathe.lightwork.gui.widget;

import net.minecraft.network.chat.Component;

/**
 * The clickable strip over a section caption: Panelwork's, under the name the screens were written with. It
 * draws nothing; the screen paints the caption and its chevron.
 */
public final class FoldStrip extends com.thenathe.panelwork.widget.FoldStrip {
    public FoldStrip(int w, int h, Component caption, Runnable flip) {
        super(w, h, caption, flip);
    }
}
