package com.thenathe.panelwork.widget;

import com.thenathe.panelwork.draw.Glyphs;
import com.thenathe.panelwork.draw.Ink;
import com.thenathe.panelwork.draw.Surfaces;
import com.thenathe.panelwork.theme.Colours;
import com.thenathe.panelwork.theme.Flavour;
import com.thenathe.panelwork.theme.Palette;
import com.thenathe.panelwork.theme.Themed;
import java.util.function.BooleanSupplier;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.AbstractButton;
import net.minecraft.client.gui.components.Tooltip;
import net.minecraft.client.gui.narration.NarrationElementOutput;
import net.minecraft.client.input.InputWithModifiers;
import net.minecraft.network.chat.Component;

/** The small reset at the end of a row; it only works while the row's value can be reset. */
public class ResetButton extends AbstractButton implements Themed {
    public static final int SIZE = 16;

    private final BooleanSupplier canReset;
    private final Runnable reset;
    protected Palette palette = Palette.PANEL;

    /** A reset with the kit's own words: "Reset", and "Back to the default" as its tooltip. */
    public ResetButton(BooleanSupplier canReset, Runnable reset) {
        this(Component.translatable("panelwork.reset"), Component.translatable("panelwork.reset.tooltip"), canReset, reset);
    }

    /**
     * @param canReset whether the value differs from its default and may be changed
     */
    public ResetButton(Component label, Component tooltip, BooleanSupplier canReset, Runnable reset) {
        super(0, 0, SIZE, SIZE, label);
        this.canReset = canReset;
        this.reset = reset;
        setTooltip(Tooltip.create(tooltip));
    }

    public ResetButton flavour(Flavour flavour) {
        usePalette(flavour.palette());
        return this;
    }

    @Override
    public void usePalette(Palette palette) {
        this.palette = palette;
    }

    @Override
    public void onPress(InputWithModifiers input) {
        reset.run();
    }

    @Override
    protected void extractContents(GuiGraphicsExtractor graphics) {
        active = canReset.getAsBoolean();
        if (!active) {
            Glyphs.UNDO.drawCentred(graphics, getX(), getY(), width, height, Colours.withAlpha(palette.textOff, 0x70));
            return;
        }
        boolean hot = Ink.hot(this);
        Surfaces.plate(graphics, getX(), getY(), width, height, hot ? palette.raisedHot : palette.raised);
        Glyphs.UNDO.drawCentred(graphics, getX(), getY(), width, height, hot ? palette.accentHot : palette.changed);
    }

    @Override
    protected void updateWidgetNarration(NarrationElementOutput output) {
        defaultButtonNarrationText(output);
    }
}
