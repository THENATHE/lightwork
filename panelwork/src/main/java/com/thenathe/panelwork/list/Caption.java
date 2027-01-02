package com.thenathe.panelwork.list;

import com.thenathe.panelwork.draw.Glyph;
import com.thenathe.panelwork.draw.Glyphs;
import com.thenathe.panelwork.draw.Ink;
import com.thenathe.panelwork.widget.FoldStrip;
import java.util.List;
import java.util.Locale;
import java.util.function.BooleanSupplier;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.components.AbstractWidget;
import net.minecraft.network.chat.Component;

/**
 * A section's caption: upper case, with a chevron and a rule. A click, or Enter while it has the focus, folds
 * everything up to the next caption. Closed, it can still show that something inside is changed.
 */
public final class Caption extends ListEntry {
    private static final int H = 22;
    private static final int FIRST_H = 14;

    private final Component caption;
    private final FoldStrip strip;
    private boolean folded;
    private boolean first;
    private BooleanSupplier changedInside = () -> false;

    public Caption(Component caption) {
        this.caption = caption;
        this.strip = new FoldStrip(0, 12, caption, () -> folded = !folded);
    }

    public Caption startFolded() {
        folded = true;
        return this;
    }

    /** Shows the changed mark on the closed caption while this holds. */
    public Caption changedWhen(BooleanSupplier changedInside) {
        this.changedInside = changedInside;
        return this;
    }

    public boolean isFolded() {
        return folded;
    }

    public void setFolded(boolean folded) {
        this.folded = folded;
    }

    /** The list tells the caption whether it is the first entry, which stands closer to the top. */
    void setFirst(boolean first) {
        this.first = first;
    }

    @Override
    public int height(Font font, int listW) {
        return first ? FIRST_H : H;
    }

    @Override
    public void place(Font font, int x, int top, int listW) {
        strip.setX(x);
        strip.setY(top + height(font, listW) - 13);
        strip.setWidth(listW);
    }

    @Override
    public void draw(Frame frame) {
        int x = frame.x();
        int y = frame.top() + frame.h() - 11;
        boolean hot = strip.lit();
        int colour = hot ? frame.palette().accentHot : frame.palette().caption;
        Glyph chevron = folded ? Glyphs.CHEVRON_RIGHT : Glyphs.CHEVRON_DOWN;
        chevron.draw(frame.graphics(), x + (7 - chevron.width()) / 2, y + (8 - chevron.height()) / 2, colour);
        String text = Ink.trim(frame.font(), caption.getString().toUpperCase(Locale.ROOT), frame.w() - 20);
        frame.graphics().text(frame.font(), text, x + 10, y, colour, false);
        int textEnd = x + 10 + frame.font().width(text);
        if (folded && changedInside.getAsBoolean()) {
            frame.graphics().fill(textEnd + 3, y + 2, textEnd + 6, y + 5, frame.palette().changed);
            textEnd += 6;
        }
        if (textEnd + 10 < x + frame.w()) {
            frame.graphics().fill(textEnd + 10, y + 4, x + frame.w(), y + 5, hot ? frame.palette().accentDeep : frame.palette().rule);
        }
    }

    @Override
    public List<AbstractWidget> widgets() {
        return List.of(strip);
    }

    @Override
    public boolean isGrouped() {
        return false;
    }

    @Override
    public Component name() {
        return caption;
    }
}
