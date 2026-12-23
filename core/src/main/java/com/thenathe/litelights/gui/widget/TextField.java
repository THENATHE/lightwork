package com.thenathe.litelights.gui.widget;

import com.thenathe.litelights.gui.RowValue;
import com.thenathe.litelights.gui.Surfaces;
import com.thenathe.litelights.gui.Theme;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;

/**
 * A line typed into a sunken well, such as a list of mobs. As in a {@link NumberField}, it is kept when
 * the player presses Enter or leaves the field, and the field follows the row while it isn't edited.
 */
public final class TextField extends EditBox {
    private static final int MAX_LENGTH = 1024;

    private final RowValue row;

    public TextField(int w, int h, RowValue row) {
        super(Minecraft.getInstance().font, 0, 0, w, h, row.label());
        this.row = row;
        setBordered(true);
        setMaxLength(MAX_LENGTH);
        setTextColor(Theme.TEXT_STRONG);
        setTextColorUneditable(Theme.TEXT_OFF);
        show();
    }

    /** The frame is the well drawn in {@link #extractWidgetRenderState}. */
    @Override
    public boolean isBordered() {
        return false;
    }

    private void show() {
        setValue(row.text());
        // a long line shows its start
        moveCursorToStart(false);
    }

    private void keep() {
        row.setText(getValue());
        show();
    }

    @Override
    public void setFocused(boolean focused) {
        boolean leaving = isFocused() && !focused;
        super.setFocused(focused);
        if (leaving) {
            keep();
        }
    }

    @Override
    public boolean keyPressed(KeyEvent event) {
        if (isFocused() && event.isConfirmation()) {
            keep();
            return true;
        }
        return super.keyPressed(event);
    }

    @Override
    public void extractWidgetRenderState(GuiGraphicsExtractor graphics) {
        setEditable(active);
        if (!isFocused() && !getValue().equals(row.text())) {
            show();
        }
        int edge = isFocused() ? Theme.ACCENT : active && Ink.hot(this) ? Theme.ACCENT_DEEP : Theme.WELL_EDGE;
        Surfaces.well(graphics, getX(), getY(), getWidth(), getHeight(), edge);
        super.extractWidgetRenderState(graphics);
    }

    @Override
    protected MutableComponent createNarrationMessage() {
        return Component.translatable("gui.narrate.editBox", row.label(), getValue());
    }
}
