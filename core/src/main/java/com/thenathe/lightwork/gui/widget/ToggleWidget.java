package com.thenathe.lightwork.gui.widget;

import com.thenathe.lightwork.gui.RowValue;
import com.thenathe.panelwork.widget.Toggle;

/** A 26x14 on/off switch for a row: Panelwork's {@link Toggle}, reading and setting the row's value. */
public final class ToggleWidget extends Toggle {
    public ToggleWidget(RowValue row) {
        super(row.label(), () -> row.value() != 0, on -> row.set(on ? 1 : 0));
    }
}
