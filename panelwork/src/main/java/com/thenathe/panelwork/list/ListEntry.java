package com.thenathe.panelwork.list;

import com.thenathe.panelwork.theme.Palette;
import java.util.List;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.AbstractWidget;
import net.minecraft.network.chat.Component;

/**
 * One entry of a {@link KitList}: a caption, a note, a setting's row, a place. The list stacks entries without
 * gaps, asks each for its height at the list's width, and draws it at its place. An entry's controls are real
 * widgets; the list puts them where {@link #place} says, and the screen gives them clicks, focus and narration.
 *
 * <p>A mod adds kinds of its own by extending this.
 */
public abstract class ListEntry {
    /** Everything an entry is drawn with. {@code x} and {@code w} are the list's, {@code top} is the entry's. */
    public record Frame(GuiGraphicsExtractor graphics, Font font, Palette palette, int x, int top, int w, int h, boolean hovered) {
    }

    public abstract int height(Font font, int listW);

    /** Moves and sizes this entry's widgets for a frame. */
    public void place(Font font, int x, int top, int listW) {
    }

    public abstract void draw(Frame frame);

    public List<AbstractWidget> widgets() {
        return List.of();
    }

    /** Whether this entry lies on the card shared by the run of rows it is in. Captions and cards don't. */
    public boolean isGrouped() {
        return true;
    }

    /** Whether a rule is drawn under this entry when another grouped entry follows. */
    public boolean hasRuleBelow() {
        return true;
    }

    /** Whether the entry lights up under the pointer. */
    public boolean lightsUp() {
        return false;
    }

    /** The entry's name, which search looks in; null for entries that search passes over. */
    public Component name() {
        return null;
    }

    /** What the description box says about this entry; null for nothing. */
    public Component description() {
        return null;
    }
}
