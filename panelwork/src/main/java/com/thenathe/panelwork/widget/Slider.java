package com.thenathe.panelwork.widget;

import com.thenathe.panelwork.draw.Ink;
import com.thenathe.panelwork.draw.Surfaces;
import com.thenathe.panelwork.layout.Steps;
import com.thenathe.panelwork.theme.Colours;
import com.thenathe.panelwork.theme.Flavour;
import com.thenathe.panelwork.theme.Palette;
import com.thenathe.panelwork.theme.Themed;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.AbstractSliderButton;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.network.chat.Component;

/** A stepped slider: a sunken well filled in amber up to a light handle, with the value in the middle. */
public class Slider extends AbstractSliderButton implements Themed {
    private static final int HANDLE_W = 4;

    /**
     * What a slider moves: a whole number between two limits, in steps. Decimals are whole numbers with a format,
     * such as hundredths shown as "0.25".
     */
    public interface Model {
        int min();

        int max();

        default int step() {
            return 1;
        }

        int value();

        void set(int value);

        /** The words for a value, such as "8 chunks" or "Automatic: 2". */
        default Component format(int value) {
            return Component.literal(Integer.toString(value));
        }

        /** True to set the value only when the handle is let go, for values that are slow to apply. */
        default boolean isSetOnRelease() {
            return false;
        }
    }

    private final Model model;
    protected Palette palette = Palette.PANEL;
    /** While a model that is set on release is dragged: the slider is ahead of its model. */
    private boolean isHeld;

    public Slider(int w, int h, Model model) {
        super(0, 0, w, h, Component.empty(), Steps.share(model.min(), model.max(), model.value()));
        this.model = model;
        updateMessage();
    }

    public Slider flavour(Flavour flavour) {
        usePalette(flavour.palette());
        return this;
    }

    @Override
    public void usePalette(Palette palette) {
        this.palette = palette;
    }

    private int steppedValue() {
        return Steps.valueAt(model.min(), model.max(), model.step(), value);
    }

    @Override
    protected void updateMessage() {
        setMessage(model.format(steppedValue()));
    }

    @Override
    protected void applyValue() {
        if (!isHeld) {
            model.set(steppedValue());
        }
    }

    @Override
    public void onClick(MouseButtonEvent event, boolean doubleClick) {
        isHeld = model.isSetOnRelease();
        super.onClick(event, doubleClick);
    }

    @Override
    public void onRelease(MouseButtonEvent event) {
        super.onRelease(event);
        letGo();
    }

    @Override
    public void setFocused(boolean focused) {
        super.setFocused(focused);
        if (!focused) {
            letGo();
        }
    }

    private void letGo() {
        if (isHeld) {
            isHeld = false;
            applyValue();
        }
    }

    @Override
    public void extractWidgetRenderState(GuiGraphicsExtractor graphics) {
        // A reset or a change from another screen moves the value; follow it so the handle is never stale.
        double current = Steps.share(model.min(), model.max(), model.value());
        if (!isHeld && Math.abs(current - Steps.share(model.min(), model.max(), steppedValue())) > 1.0E-9) {
            value = current;
        }
        if (!isHeld) {
            // what a named step such as "Automatic" comes to may depend on other values
            updateMessage();
        }
        int x = getX();
        int y = getY();
        boolean hot = active && Ink.hot(this);
        Surfaces.well(graphics, palette, x, y, width, height, hot ? palette.accentDeep : palette.wellEdge);
        int handleX = x + Steps.handleOffset(value, width, HANDLE_W);
        int fill = active ? Colours.withAlpha(palette.accentDeep, 0xC8) : Colours.shade(palette.accentDeep, -0.5F);
        if (handleX > x + 2) {
            graphics.fill(x + 2, y + 2, handleX, y + height - 2, fill);
        }
        int handle = active ? (hot ? palette.textStrong : palette.accentHot) : palette.textOff;
        Surfaces.rounded(graphics, handleX, y + 1, HANDLE_W, height - 2, handle);
        Font font = Minecraft.getInstance().font;
        String text = Ink.trim(font, getMessage().getString(), width - 6);
        int colour = active ? palette.textStrong : palette.textOff;
        graphics.text(font, text, x + (width - font.width(text)) / 2, y + (height - 8) / 2 + 1, colour, true);
    }
}
