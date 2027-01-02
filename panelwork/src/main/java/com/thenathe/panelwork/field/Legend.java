package com.thenathe.panelwork.field;

import com.thenathe.panelwork.draw.Surfaces;
import com.thenathe.panelwork.theme.Palette;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.network.chat.Component;

/**
 * A map's legend: a slip of paper that says what the lines, pins and icons mean, one to a line in ink.
 *
 * <pre>{@code
 * Legend legend = new Legend()
 *         .line(Component.literal("Your roads"), 0xFFB5651D)
 *         .icon(Component.literal("Village"), PlaceIcon.VILLAGE)
 *         .pin(Component.literal("Your marks"), 0xFFC03030);
 * legend.draw(graphics, font, Palette.FIELD, x, y);
 * }</pre>
 */
public final class Legend {
    private static final int ROW_H = 12;
    private static final int PAD = 5;
    private static final int KEY_W = 14;

    private enum Kind { LINE, PIN, ICON }

    private record Entry(Kind kind, Component name, int colour, PlaceIcon icon) {
    }

    private final List<Entry> entries = new ArrayList<>();

    /** A kind of line on the map, such as a road, in its colour. */
    public Legend line(Component name, int colour) {
        entries.add(new Entry(Kind.LINE, name, colour, null));
        return this;
    }

    public Legend pin(Component name, int colour) {
        entries.add(new Entry(Kind.PIN, name, colour, null));
        return this;
    }

    public Legend icon(Component name, PlaceIcon icon) {
        entries.add(new Entry(Kind.ICON, name, 0, icon));
        return this;
    }

    public int width(Font font) {
        int widest = 0;
        for (Entry entry : entries) {
            widest = Math.max(widest, font.width(entry.name()));
        }
        return PAD + KEY_W + 4 + widest + PAD;
    }

    public int height() {
        return PAD + entries.size() * ROW_H + PAD - 2;
    }

    public void draw(GuiGraphicsExtractor graphics, Font font, Palette palette, int x, int y) {
        Surfaces.paper(graphics, palette, x, y, width(font), height());
        int rowY = y + PAD;
        for (Entry entry : entries) {
            int keyX = x + PAD;
            int middleY = rowY + 4;
            switch (entry.kind()) {
                case LINE -> {
                    graphics.fill(keyX, middleY - 1, keyX + KEY_W, middleY + 2, palette.ink);
                    graphics.fill(keyX + 1, middleY, keyX + KEY_W - 1, middleY + 1, entry.colour());
                }
                case PIN -> Marker.pin(graphics, palette, keyX + KEY_W / 2, middleY + 4, entry.colour(), false);
                case ICON -> entry.icon().draw(graphics, keyX + 2, rowY - 1, 10);
            }
            graphics.text(font, entry.name(), keyX + KEY_W + 4, rowY, palette.ink, false);
            rowY += ROW_H;
        }
    }
}
