package com.thenathe.panelwork.widget;

import com.thenathe.panelwork.draw.Ink;
import com.thenathe.panelwork.draw.Surfaces;
import com.thenathe.panelwork.field.PlaceIcon;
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
 * One picture to pick among several: a place icon, a map marker, an item. It stands in a well, the chosen one with
 * an amber edge, and its name is its tooltip and what the narrator reads.
 *
 * <pre>{@code
 * new IconButton(20, Component.literal("Harbour"), PlaceIcon.HARBOUR, () -> icon = PlaceIcon.HARBOUR)
 *         .chosenWhen(() -> icon == PlaceIcon.HARBOUR);
 * new IconButton(20, name, (graphics, x, y, size) -> drawMyPicture(graphics, x, y, size), this::pick);
 * }</pre>
 */
public class IconButton extends AbstractButton implements Themed {
    /** Draws the picture in a square of {@code size} pixels whose top left corner is at (x, y). */
    @FunctionalInterface
    public interface Picture {
        void draw(GuiGraphicsExtractor graphics, int x, int y, int size);
    }

    private final Picture picture;
    private final Runnable pick;
    private BooleanSupplier chosen = () -> false;
    protected Palette palette = Palette.PANEL;

    /** @param size the button's width and height; the picture gets four pixels less */
    public IconButton(int size, Component name, Picture picture, Runnable pick) {
        super(0, 0, size, size, name);
        this.picture = picture;
        this.pick = pick;
        setTooltip(Tooltip.create(name));
    }

    public IconButton(int size, Component name, PlaceIcon icon, Runnable pick) {
        this(size, name, icon::draw, pick);
    }

    public IconButton flavour(Flavour flavour) {
        usePalette(flavour.palette());
        return this;
    }

    @Override
    public void usePalette(Palette palette) {
        this.palette = palette;
    }

    public IconButton chosenWhen(BooleanSupplier chosen) {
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
        if (isChosen) {
            graphics.fill(getX() + 1, getY() + 1, getX() + width - 1, getY() + height - 1, palette.accentWash);
            Surfaces.outline(graphics, getX() + 1, getY() + 1, width - 2, height - 2, edge);
        }
        picture.draw(graphics, getX() + 2, getY() + 2, width - 4);
    }

    @Override
    protected void updateWidgetNarration(NarrationElementOutput output) {
        defaultButtonNarrationText(output);
    }
}
