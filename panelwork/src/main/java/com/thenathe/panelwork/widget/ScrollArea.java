package com.thenathe.panelwork.widget;

import com.thenathe.panelwork.layout.ScrollMaths;
import com.thenathe.panelwork.theme.Colours;
import com.thenathe.panelwork.theme.Metrics;
import com.thenathe.panelwork.theme.Palette;
import net.minecraft.client.gui.GuiGraphicsExtractor;

/**
 * One scroll position with its bar: the wheel moves it 20 a notch, the 3 pixel bar can be dragged, and pressing
 * the track jumps there. It draws only the bar; whoever owns it clips and draws the content, moved up by
 * {@link #scroll()}. Give it the place and the content's height before each frame with {@link #place}.
 */
public final class ScrollArea {
    private int x;
    private int y;
    private int w;
    private int h;
    private int contentH;
    private int scroll;
    private boolean dragging;

    /** The view's place, the bar included at its right edge, and how tall the content is. */
    public void place(int x, int y, int w, int h, int contentH) {
        this.x = x;
        this.y = y;
        this.w = w;
        this.h = h;
        this.contentH = contentH;
        scroll = ScrollMaths.clamp(scroll, contentH, h);
    }

    public int scroll() {
        return scroll;
    }

    public int maxScroll() {
        return ScrollMaths.maxScroll(contentH, h);
    }

    public void scrollTo(int wanted) {
        scroll = ScrollMaths.clamp(wanted, contentH, h);
    }

    public void scrollByNotches(double notches) {
        scrollTo(scroll - (int) Math.round(notches * Metrics.SCROLL_STEP));
    }

    /** Brings a span of the content into view, with 4 to spare, as when the keyboard focus moves onto it. */
    public void show(int top, int bottom) {
        scroll = ScrollMaths.scrollToShow(top, bottom, scroll, contentH, h, 4);
    }

    public boolean contains(double mouseX, double mouseY) {
        return mouseX >= x && mouseX < x + w && mouseY >= y && mouseY < y + h;
    }

    private int barX() {
        return x + w - Metrics.SCROLLBAR_W;
    }

    private boolean onBar(double mouseX, double mouseY) {
        return maxScroll() > 0 && mouseY >= y && mouseY < y + h && mouseX >= barX() - 3 && mouseX < barX() + Metrics.SCROLLBAR_W + 2;
    }

    public void drawBar(GuiGraphicsExtractor graphics, Palette palette) {
        int max = maxScroll();
        if (max == 0) {
            return;
        }
        int thumbY = y + ScrollMaths.thumbOffset(h, scroll, max);
        boolean hot = dragging || onBar(graphics.mouseX(), graphics.mouseY());
        graphics.fill(barX(), y, barX() + Metrics.SCROLLBAR_W, y + h, palette.scrollTrack);
        graphics.fill(barX(), thumbY, barX() + Metrics.SCROLLBAR_W, thumbY + ScrollMaths.thumbH(h, max),
                hot ? palette.accentHot : Colours.withAlpha(palette.accent, 0xA0));
    }

    /** True when the press was on the bar and the drag began. */
    public boolean mousePressed(double mouseX, double mouseY) {
        if (!onBar(mouseX, mouseY)) {
            return false;
        }
        dragging = true;
        scroll = ScrollMaths.scrollAt(mouseY - y, h, maxScroll());
        return true;
    }

    public boolean mouseDragged(double mouseY) {
        if (dragging) {
            scroll = ScrollMaths.scrollAt(mouseY - y, h, maxScroll());
        }
        return dragging;
    }

    public boolean mouseReleased() {
        boolean was = dragging;
        dragging = false;
        return was;
    }
}
