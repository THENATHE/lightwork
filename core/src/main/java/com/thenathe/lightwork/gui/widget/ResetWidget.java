package com.thenathe.lightwork.gui.widget;

import com.thenathe.lightwork.gui.RowValue;
import com.thenathe.panelwork.widget.ResetButton;
import net.minecraft.network.chat.Component;

/** The small reset at the end of a row: Panelwork's {@link ResetButton}; it only works while the row differs from its default. */
public final class ResetWidget extends ResetButton {
    public ResetWidget(RowValue row, Runnable afterReset) {
        super(Component.translatable("lightwork.reset"), Component.translatable("lightwork.reset.tooltip"),
                () -> row.changed() && row.editable(), () -> {
                    row.reset();
                    afterReset.run();
                });
    }
}
