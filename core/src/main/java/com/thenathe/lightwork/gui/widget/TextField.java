package com.thenathe.lightwork.gui.widget;

import com.thenathe.lightwork.gui.RowValue;
import com.thenathe.panelwork.widget.TextWell;

/**
 * A line typed into a sunken well, such as a list of mobs: Panelwork's {@link TextWell} for a row. As in a
 * {@link NumberField}, it is kept when the player presses Enter or leaves the field, and the field follows
 * the row while it isn't edited.
 */
public final class TextField extends TextWell {
    public TextField(int w, int h, RowValue row) {
        super(w, h, row.label(), row::text, row::setText);
    }
}
