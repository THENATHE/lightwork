package com.thenathe.panelwork.list;

import com.thenathe.panelwork.draw.Surfaces;
import com.thenathe.panelwork.theme.Palette;
import com.thenathe.panelwork.theme.Themed;
import com.thenathe.panelwork.widget.ScrollArea;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.AbstractWidget;

/**
 * A scrolling stack of {@link ListEntry entries}: captions that fold, notes, rows with their controls, places.
 * Runs of rows between two captions lie on one card with a rule between them, and the row under the pointer lights
 * up.
 *
 * <p>The list draws itself and its entries' widgets, clipped to its view. Those widgets still belong to the
 * screen, which adds each of {@link #widgets} as a child (not as a renderable) so they take clicks, keyboard
 * focus and narration; {@link com.thenathe.panelwork.screen.KitScreen} does all of that.
 */
public final class KitList {
    /** What the card behind a run of rows reaches past the list on each side. */
    public static final int CARD_OVERHANG = 5;
    private static final int END_ROOM = 4;

    private final ScrollArea scrollArea = new ScrollArea();
    private final List<ListEntry> entries = new ArrayList<>();
    private final List<Placed> placed = new ArrayList<>();
    private Palette palette = Palette.PANEL;
    private int x;
    private int y;
    private int w;
    private int h;
    private int barRight;
    private int shortestH;
    private ListEntry hovered;

    /** An entry that is shown (not folded away), with its place from the content's top. */
    private record Placed(ListEntry entry, int top, int h) {
    }

    public void setPalette(Palette palette) {
        this.palette = palette;
    }

    public void setEntries(List<? extends ListEntry> newEntries) {
        entries.clear();
        entries.addAll(newEntries);
        // Whatever was pointed at belongs to the list that was.
        hovered = null;
        for (int i = 0; i < entries.size(); i++) {
            if (entries.get(i) instanceof Caption caption) {
                caption.setFirst(i == 0);
            }
        }
    }

    public List<ListEntry> entries() {
        return entries;
    }

    /** Every control of every entry, in order, for the screen to add as children. */
    public List<AbstractWidget> widgets() {
        List<AbstractWidget> all = new ArrayList<>();
        for (ListEntry entry : entries) {
            all.addAll(entry.widgets());
        }
        return all;
    }

    /**
     * The view's place. The scrollbar stands at {@code barRight - 3}, outside the rows.
     *
     * @param shortestH the least height the view can have, as when a box under it grows; the list scrolls against
     *                  it, so its last row can always be brought into view
     */
    public void place(int x, int y, int w, int h, int barRight, int shortestH) {
        this.x = x;
        this.y = y;
        this.w = w;
        this.h = h;
        this.barRight = barRight;
        this.shortestH = shortestH;
    }

    public void place(int x, int y, int w, int h) {
        place(x, y, w, h, x + w + CARD_OVERHANG + 3, h);
    }

    private void layOut(Font font) {
        placed.clear();
        int top = 0;
        boolean folded = false;
        for (ListEntry entry : entries) {
            if (entry instanceof Caption caption) {
                folded = false;
                int height = caption.height(font, w);
                placed.add(new Placed(caption, top, height));
                top += height;
                folded = caption.isFolded();
                show(caption, true);
                continue;
            }
            show(entry, !folded);
            if (!folded) {
                int height = entry.height(font, w);
                placed.add(new Placed(entry, top, height));
                top += height;
            }
        }
        scrollArea.place(x - CARD_OVERHANG, y, barRight - (x - CARD_OVERHANG), h, top + END_ROOM + (h - Math.min(h, shortestH)));
    }

    private static void show(ListEntry entry, boolean shown) {
        for (AbstractWidget widget : entry.widgets()) {
            widget.setVisible(shown);
        }
    }

    /** Whether the pointer is over the list's view, the card's overhang and the scrollbar included. */
    public boolean contains(double mouseX, double mouseY) {
        return mouseY >= y && mouseY < y + h && mouseX >= x - CARD_OVERHANG - 1 && mouseX < barRight + 2;
    }

    /** The entry under the pointer, or null. Known after {@link #extract}. */
    public ListEntry hovered() {
        return hovered;
    }

    /** The entry this widget belongs to, or null. */
    public ListEntry entryOf(Object widget) {
        for (ListEntry entry : entries) {
            if (entry.widgets().contains(widget)) {
                return entry;
            }
        }
        return null;
    }

    public void extract(GuiGraphicsExtractor graphics, Font font) {
        layOut(font);
        int scroll = scrollArea.scroll();
        int mouseX = graphics.mouseX();
        int mouseY = graphics.mouseY();
        boolean pointerInside = contains(mouseX, mouseY) && mouseX < x + w + CARD_OVERHANG;
        hovered = null;

        graphics.enableScissor(x - CARD_OVERHANG - 1, y, barRight + 2, y + h);
        drawGroupCards(graphics, scroll);
        for (int i = 0; i < placed.size(); i++) {
            Placed row = placed.get(i);
            ListEntry entry = row.entry();
            int top = y + row.top() - scroll;
            entry.place(font, x, top, w);
            if (top + row.h() <= y || top >= y + h) {
                continue;
            }
            boolean isHovered = pointerInside && mouseY >= top && mouseY < top + row.h();
            if (isHovered) {
                hovered = entry;
                if (entry.lightsUp() && entry.isGrouped()) {
                    graphics.fill(x - 3, top, x + w + 3, top + row.h() - 1, palette.hover);
                }
            }
            entry.draw(new ListEntry.Frame(graphics, font, palette, x, top, w, row.h(), isHovered));
            boolean nextInGroup = i + 1 < placed.size() && placed.get(i + 1).entry().isGrouped();
            if (entry.isGrouped() && entry.hasRuleBelow() && nextInGroup) {
                graphics.fill(x, top + row.h() - 1, x + w, top + row.h(), palette.rule);
            }
            for (AbstractWidget widget : entry.widgets()) {
                if (widget instanceof Themed themed) {
                    themed.usePalette(palette);
                }
                widget.extractRenderState(graphics);
            }
        }
        graphics.disableScissor();
        scrollArea.drawBar(graphics, palette);
    }

    /** One card behind each run of rows under a caption. */
    private void drawGroupCards(GuiGraphicsExtractor graphics, int scroll) {
        int start = -1;
        int end = -1;
        for (Placed row : placed) {
            if (row.entry().isGrouped()) {
                if (start < 0) {
                    start = row.top();
                }
                end = row.top() + row.h();
            } else if (start >= 0) {
                drawGroupCard(graphics, start - scroll, end - scroll);
                start = -1;
            }
        }
        if (start >= 0) {
            drawGroupCard(graphics, start - scroll, end - scroll);
        }
    }

    private void drawGroupCard(GuiGraphicsExtractor graphics, int startY, int endY) {
        Surfaces.card(graphics, palette, x - CARD_OVERHANG, y + startY - 1, w + 2 * CARD_OVERHANG, endY - startY + 2);
    }

    /** True when the press was on the scrollbar. */
    public boolean mousePressed(double mouseX, double mouseY) {
        return scrollArea.mousePressed(mouseX, mouseY);
    }

    public boolean mouseDragged(double mouseY) {
        return scrollArea.mouseDragged(mouseY);
    }

    public boolean mouseReleased() {
        return scrollArea.mouseReleased();
    }

    public void mouseScrolled(double notches) {
        scrollArea.scrollByNotches(notches);
    }

    public void scrollToTop() {
        scrollArea.scrollTo(0);
    }

    /** Scrolls a widget that got the keyboard focus into view. */
    public void reveal(AbstractWidget widget) {
        int top = widget.getY() - y + scrollArea.scroll();
        scrollArea.show(top, top + widget.getHeight());
    }
}
