package com.thenathe.panelwork.list;

import com.thenathe.panelwork.draw.Glyph;
import com.thenathe.panelwork.draw.Ink;
import net.minecraft.client.gui.Font;
import net.minecraft.network.chat.Component;

/** A smaller heading inside a section, in mixed case so it reads as part of the section above. */
public final class Subheading extends ListEntry {
    private static final int H = 16;

    private final Component caption;
    private Glyph icon;

    public Subheading(Component caption) {
        this.caption = caption;
    }

    public Subheading icon(Glyph icon) {
        this.icon = icon;
        return this;
    }

    @Override
    public int height(Font font, int listW) {
        return H;
    }

    @Override
    public void draw(Frame frame) {
        int x = frame.x();
        int textY = frame.top() + H - 10;
        if (icon != null) {
            icon.draw(frame.graphics(), x, textY + (8 - icon.height()) / 2, frame.palette().caption);
            x += icon.width() + 4;
        }
        String text = Ink.trim(frame.font(), caption.getString(), frame.x() + frame.w() - x);
        frame.graphics().text(frame.font(), text, x, textY, frame.palette().caption, false);
    }

    @Override
    public boolean hasRuleBelow() {
        return false;
    }

    @Override
    public Component name() {
        return caption;
    }
}
