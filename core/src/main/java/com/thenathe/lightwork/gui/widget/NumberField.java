package com.thenathe.lightwork.gui.widget;

import com.thenathe.lightwork.gui.RowValue;
import com.thenathe.panelwork.widget.NumberWell;

/**
 * A whole number typed into a sunken well, for rows where a slider would be too coarse or too long
 * (the custom shadow size): Panelwork's {@link NumberWell} for a row. The number is kept when the player
 * presses Enter or leaves the field; the row rounds it ({@link RowValue#roundTyped}) and the field then
 * shows what was kept.
 */
public final class NumberField extends NumberWell {
    public NumberField(int w, int h, RowValue row) {
        super(w, h, row.label(), row::value, typed -> row.set(row.roundTyped(typed)));
    }
}
