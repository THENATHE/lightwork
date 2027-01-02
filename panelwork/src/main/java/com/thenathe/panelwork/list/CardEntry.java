package com.thenathe.panelwork.list;

import com.thenathe.panelwork.draw.Surfaces;
import com.thenathe.panelwork.theme.Metrics;
import com.thenathe.panelwork.widget.PlateButton;
import java.util.List;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.components.AbstractWidget;
import net.minecraft.network.chat.Component;
import net.minecraft.util.FormattedCharSequence;

/** A framed box of its own: a heading, a text, and an optional button at its right. */
public final class CardEntry extends ListEntry {
    private static final int TOP = 6;

    private final Component heading;
    private final Component text;
    private PlateButton button;

    public CardEntry(Component heading, Component text) {
        this.heading = heading;
        this.text = text;
    }

    public CardEntry button(Component words, Runnable action) {
        button = new PlateButton(0, 0, 0, Metrics.CONTROL_H, words, action);
        return this;
    }

    private int textW(Font font, int listW) {
        return button == null ? listW - 4 : listW - buttonW(font) - 12;
    }

    private int buttonW(Font font) {
        return font.width(button.getMessage()) + 16;
    }

    @Override
    public int height(Font font, int listW) {
        int lines = font.split(heading, textW(font, listW)).size() + font.split(text, textW(font, listW)).size();
        return Math.max(TOP + lines * Metrics.LINE + 2 + 5, 28) + 4;
    }

    @Override
    public void place(Font font, int x, int top, int listW) {
        if (button != null) {
            button.setWidth(buttonW(font));
            button.setX(x + listW - 4 - button.getWidth());
            button.setY(top + TOP);
        }
    }

    @Override
    public void draw(Frame frame) {
        Font font = frame.font();
        Surfaces.card(frame.graphics(), frame.palette(), frame.x() - 5, frame.top(), frame.w() + 10, frame.h() - 4);
        int y = frame.top() + TOP;
        for (FormattedCharSequence line : font.split(heading, textW(font, frame.w()))) {
            frame.graphics().text(font, line, frame.x(), y, frame.palette().textStrong, true);
            y += Metrics.LINE;
        }
        y += 2;
        for (FormattedCharSequence line : font.split(text, textW(font, frame.w()))) {
            frame.graphics().text(font, line, frame.x(), y, frame.palette().text, false);
            y += Metrics.LINE;
        }
    }

    @Override
    public List<AbstractWidget> widgets() {
        return button == null ? List.of() : List.of(button);
    }

    @Override
    public boolean isGrouped() {
        return false;
    }

    @Override
    public Component name() {
        return heading;
    }
}
