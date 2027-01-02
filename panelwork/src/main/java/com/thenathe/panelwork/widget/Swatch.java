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

/**
 * One colour to pick: a small square of it in a well. The chosen one has an amber edge and a tick. The kit has no
 * free colour picker; a colour setting is a row of these, one per colour on offer.
 */
public class Swatch extends AbstractButton implements Themed {
    public static final int SIZE = 16;

    private final int colour;
    private final Runnable pick;
    private BooleanSupplier chosen = () -> false;
    protected Palette palette = Palette.PANEL;

    /** @param name the colour's name, for the narrator and the tooltip */
    public Swatch(Component name, int colour, Runnable pick) {
        super(0, 0, SIZE, SIZE, name);
        this.colour = Colours.withAlpha(colour, 0xFF);
        this.pick = pick;
        setTooltip(Tooltip.create(name));
    }

    public Swatch flavour(Flavour flavour) {
        usePalette(flavour.palette());
        return this;
    }

    @Override
    public void usePalette(Palette palette) {
        this.palette = palette;
    }

    public Swatch chosenWhen(BooleanSupplier chosen) {
        this.chosen = chosen;
        return this;
    }

    @Override
    public void onPress(InputWithModifiers input) {
        pick.run();
    }

    @Override
    protected void extractContents(GuiGraphicsExtractor graphics) {
        boolean isChosen = chosen.getAsBoolean();
        boolean hot = active && Ink.hot(this);
        int edge = isChosen ? (hot ? palette.accentHot : palette.accent) : hot ? palette.accentDeep : palette.wellEdge;
        Surfaces.well(graphics, palette, getX(), getY(), width, height, edge);
        Surfaces.rounded(graphics, getX() + 2, getY() + 2, width - 4, height - 4, active ? colour : Colours.shade(colour, -0.5F));
        if (isChosen) {
            int tick = Colours.isLight(colour) ? palette.accentText : palette.textStrong;
            Glyphs.CHECK.drawCentred(graphics, getX(), getY(), width, height, tick);
        }
    }

    @Override
    protected void updateWidgetNarration(NarrationElementOutput output) {
        defaultButtonNarrationText(output);
    }
}
