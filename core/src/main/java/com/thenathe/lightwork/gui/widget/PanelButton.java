package com.thenathe.lightwork.gui.widget;

import com.thenathe.panelwork.draw.Glyph;
import com.thenathe.panelwork.widget.PlateButton;
import java.util.function.BooleanSupplier;
import net.minecraft.network.chat.Component;

/**
 * The button used everywhere: footer, choice segments, actions. A chosen button is filled with
 * the amber accent. It can carry a glyph before its label, or only a glyph.
 *
 * <p>It is Panelwork's {@link PlateButton}; this class keeps the name and hands itself back from the
 * setters, so a chain of them still ends in a PanelButton.
 */
public class PanelButton extends PlateButton {
    public PanelButton(int x, int y, int w, int h, Component label, Runnable action) {
        super(x, y, w, h, label, action);
    }

    @Override
    public PanelButton chosenWhen(BooleanSupplier chosen) {
        super.chosenWhen(chosen);
        return this;
    }

    /** Puts a glyph before the label. */
    @Override
    public PanelButton glyph(Glyph glyph) {
        super.glyph(glyph);
        return this;
    }

    /** Shows only the glyph; the label is still used for narration. */
    @Override
    public PanelButton glyphOnly(Glyph glyph) {
        super.glyphOnly(glyph);
        return this;
    }

    /** A small dim word after the label, such as "Experimental". */
    @Override
    public PanelButton tag(Component tag) {
        super.tag(tag);
        return this;
    }
}
