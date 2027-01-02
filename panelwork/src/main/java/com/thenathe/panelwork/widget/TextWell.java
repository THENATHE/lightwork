package com.thenathe.panelwork.widget;

import com.thenathe.panelwork.draw.Ink;
import com.thenathe.panelwork.draw.Surfaces;
import com.thenathe.panelwork.theme.Flavour;
import com.thenathe.panelwork.theme.Palette;
import com.thenathe.panelwork.theme.Themed;
import java.util.function.Consumer;
import java.util.function.Supplier;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;

/**
 * A line typed into a sunken well, such as a name. It is kept when the player presses Enter or leaves the field,
 * not while typing, and the field follows its value while it isn't edited.
 */
public class TextWell extends EditBox implements Themed {
    private static final int MAX_LENGTH = 1024;

    private final Component name;
    private final Supplier<String> value;
    private final Consumer<String> keep;
    protected Palette palette = Palette.PANEL;

    public TextWell(int w, int h, Component name, Supplier<String> value, Consumer<String> keep) {
        super(Minecraft.getInstance().font, 0, 0, w, h, name);
        this.name = name;
        this.value = value;
        this.keep = keep;
        setBordered(true);
        setMaxLength(MAX_LENGTH);
        setTextColor(palette.textStrong);
        setTextColorUneditable(palette.textOff);
        show();
    }

    public TextWell flavour(Flavour flavour) {
        usePalette(flavour.palette());
        return this;
    }

    @Override
    public void usePalette(Palette palette) {
        this.palette = palette;
    }

    /** The frame is the well drawn in {@link #extractWidgetRenderState}. */
    @Override
    public boolean isBordered() {
        return false;
    }

    private void show() {
        setValue(value.get());
        // a long line shows its start
        moveCursorToStart(false);
    }

    private void keep() {
        keep.accept(getValue());
        show();
    }

    /**
     * A row gives the field its width after it is made. The game's field scrolls its text for the width it has when
     * the text is set, so text set at no width would stay scrolled out of sight.
     */
    @Override
    public void setWidth(int width) {
        boolean resized = width != getWidth();
        super.setWidth(width);
        if (resized && !isFocused()) {
            show();
        }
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
        if (!isFocused() && !getValue().equals(value.get())) {
            show();
        }
        int edge = isFocused() ? palette.accent : active && Ink.hot(this) ? palette.accentDeep : palette.wellEdge;
        Surfaces.well(graphics, palette, getX(), getY(), getWidth(), getHeight(), edge);
        super.extractWidgetRenderState(graphics);
    }

    @Override
    protected MutableComponent createNarrationMessage() {
        return Component.translatable("gui.narrate.editBox", name, getValue());
    }
}
