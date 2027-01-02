package com.thenathe.panelwork.list;

import com.thenathe.panelwork.theme.Metrics;
import net.minecraft.client.gui.Font;
import net.minecraft.network.chat.Component;
import net.minecraft.util.FormattedCharSequence;

/** A wrapped paragraph between rows. Long help belongs on a card or behind a button, not in a run of these. */
public final class Note extends ListEntry {
    private final Component text;

    public Note(Component text) {
        this.text = text;
    }

    @Override
    public int height(Font font, int listW) {
        return font.split(text, listW - 4).size() * Metrics.LINE + 8;
    }

    @Override
    public void draw(Frame frame) {
        int y = frame.top() + 4;
        for (FormattedCharSequence line : frame.font().split(text, frame.w() - 4)) {
            frame.graphics().text(frame.font(), line, frame.x() + 2, y, frame.palette().text, true);
            y += Metrics.LINE;
        }
    }
}
