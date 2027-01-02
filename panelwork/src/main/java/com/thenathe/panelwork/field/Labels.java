package com.thenathe.panelwork.field;

import com.thenathe.panelwork.layout.LabelSlots;
import com.thenathe.panelwork.theme.Palette;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.network.chat.Component;

/**
 * The names on a map, for one frame: each on a slip of paper under its marker, moved over it where another marker
 * or name is in the way, and left out where there is no room at all. Tell it every marker first, then write the
 * names, the most important first.
 *
 * <pre>{@code
 * Labels labels = new Labels(font, palette, 0, paperWidth);
 * places.forEach(place -> labels.marker(x(place), y(place), 16));
 * labels.write(graphics, chosenName, x, y, 8, true);      // always written, on yellow
 * places.forEach(place -> labels.write(graphics, name(place), x(place), y(place), 8, false));
 * }</pre>
 */
public final class Labels {
    private final Font font;
    private final Palette palette;
    private final LabelSlots slots;

    /** @param left the left edge of the map in the coordinates drawn in, and {@code right} its right edge */
    public Labels(Font font, Palette palette, int left, int right) {
        this.font = font;
        this.palette = palette;
        this.slots = new LabelSlots(left, right);
    }

    /** A marker names must keep off: {@code size} wide and high around its point. */
    public void marker(int x, int y, int size) {
        slots.marker(x, y, size);
    }

    /**
     * Writes a name at a marker if there is room.
     *
     * @param reach  half the marker's height
     * @param chosen writes it in any case, on the yellow of the chosen place
     * @return whether it was written
     */
    public boolean write(GuiGraphicsExtractor graphics, Component name, int x, int y, int reach, boolean chosen) {
        LabelSlots.Slot slot = slots.name(x, y, reach, font.width(name) + 4, chosen);
        if (slot == null) {
            return false;
        }
        graphics.fill(slot.x(), slot.y(), slot.x() + slot.w(), slot.y() + slot.h(), chosen ? palette.paperChosen : palette.paperLabel);
        graphics.text(font, name, slot.x() + 2, slot.y() + 1, palette.ink, false);
        return true;
    }
}
