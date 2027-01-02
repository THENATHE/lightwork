package com.thenathe.panelwork.widget;

import com.thenathe.panelwork.draw.Ink;
import com.thenathe.panelwork.draw.Surfaces;
import com.thenathe.panelwork.theme.Flavour;
import com.thenathe.panelwork.theme.Palette;
import com.thenathe.panelwork.theme.Themed;
import java.util.function.IntConsumer;
import java.util.function.IntSupplier;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;

/**
 * A whole number typed into a sunken well, for values where a slider would be too coarse or too long. Only digits
 * go in. The number is handed over when the player presses Enter or leaves the field; whoever takes it may round
 * it, and the field then shows what was kept. While the field isn't being edited it follows its value, so a reset
 * shows at once.
 */
public class NumberWell extends EditBox implements Themed {
    private static final int MAX_DIGITS = 6;

    private final Component name;
    private final IntSupplier value;
    private final IntConsumer keep;
    protected Palette palette = Palette.PANEL;

    public NumberWell(int w, int h, Component name, IntSupplier value, IntConsumer keep) {
        super(Minecraft.getInstance().font, 0, 0, w, h, name);
        this.name = name;
        this.value = value;
        this.keep = keep;
        // Bordered for the text's place (inset and centred on the line); the frame itself is the well drawn below.
        setBordered(true);
        setCentered(true);
        setMaxLength(MAX_DIGITS);
        setTextColor(palette.textStrong);
        setTextColorUneditable(palette.textOff);
        setValue(Integer.toString(value.getAsInt()));
    }

    public NumberWell flavour(Flavour flavour) {
        usePalette(flavour.palette());
        return this;
    }

    @Override
    public void usePalette(Palette palette) {
        this.palette = palette;
    }

    /** Vanilla's sprite frame is left out; {@link #extractWidgetRenderState} draws the well instead. */
    @Override
    public boolean isBordered() {
        return false;
    }

    /** Typing and pasting both come through here; anything but digits is dropped. */
    @Override
    public void insertText(String text) {
        StringBuilder digits = new StringBuilder(text.length());
        text.chars().filter(Character::isDigit).forEach(digit -> digits.append((char) digit));
        super.insertText(digits.toString());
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
            setValue(Integer.toString(value.getAsInt()));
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

    /** Hands over the typed number and shows what came of it. An empty field goes back to the old number. */
    private void keep() {
        String typed = getValue();
        if (!typed.isEmpty()) {
            keep.accept(Integer.parseInt(typed));
        }
        setValue(Integer.toString(value.getAsInt()));
    }

    @Override
    public void extractWidgetRenderState(GuiGraphicsExtractor graphics) {
        setEditable(active);
        String shown = Integer.toString(value.getAsInt());
        if (!isFocused() && !getValue().equals(shown)) {
            setValue(shown);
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
