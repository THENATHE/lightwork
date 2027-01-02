package com.thenathe.panelwork.draw;

import com.thenathe.panelwork.theme.Metrics;
import java.util.List;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.network.chat.Component;
import net.minecraft.util.FormattedCharSequence;

/**
 * Tooltips are the game's own, 200 wide. A widget gets one with {@code setTooltip(Tooltip.create(text))}; these
 * are for what is drawn without a widget.
 */
public final class Tooltips {
    private Tooltips() {
    }

    /** Shows a wrapped tooltip at the pointer on the next frame. */
    public static void show(GuiGraphicsExtractor graphics, Font font, Component text) {
        graphics.setTooltipForNextFrame(font.split(text, Metrics.TOOLTIP_W), graphics.mouseX(), graphics.mouseY());
    }

    /**
     * Draws a text cut to its room, and shows all of it as a tooltip while the pointer is over a text that was cut.
     *
     * @return the width the drawn text took
     */
    public static int drawTrimmed(GuiGraphicsExtractor graphics, Font font, Component text, int x, int y, int room, int colour, boolean shadow) {
        String full = text.getString();
        String shown = Ink.trim(font, full, room);
        graphics.text(font, shown, x, y, colour, shadow);
        int w = font.width(shown);
        boolean pointedAt = graphics.mouseX() >= x && graphics.mouseX() < x + w && graphics.mouseY() >= y - 1 && graphics.mouseY() < y + 9;
        if (pointedAt && !shown.equals(full)) {
            show(graphics, font, text);
        }
        return w;
    }

    /**
     * A description as tooltip lines that fit the window: 200 wide, made wider in steps of 40 while it would be
     * taller than the window.
     */
    public static List<FormattedCharSequence> fitting(Font font, Component text, int windowW, int windowH) {
        int widest = Math.max(Metrics.TOOLTIP_W, windowW - 24);
        int w = Metrics.TOOLTIP_W;
        List<FormattedCharSequence> lines = font.split(text, w);
        while (lines.size() * Metrics.LINE + 8 > windowH - 8 && w < widest) {
            w = Math.min(widest, w + 40);
            lines = font.split(text, w);
        }
        return lines;
    }
}
