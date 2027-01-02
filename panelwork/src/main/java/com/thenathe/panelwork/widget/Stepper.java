package com.thenathe.panelwork.widget;

import com.thenathe.panelwork.draw.Glyphs;
import com.thenathe.panelwork.draw.Ink;
import com.thenathe.panelwork.draw.Surfaces;
import com.thenathe.panelwork.layout.Steps;
import com.thenathe.panelwork.theme.Colours;
import com.thenathe.panelwork.theme.Flavour;
import com.thenathe.panelwork.theme.Palette;
import com.thenathe.panelwork.theme.Themed;
import com.mojang.blaze3d.platform.InputConstants;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.AbstractWidget;
import net.minecraft.client.gui.narration.NarratedElementType;
import net.minecraft.client.gui.narration.NarrationElementOutput;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.network.chat.Component;

/**
 * A number between a minus and a plus button, for small counts where each step matters: the value in a well, and a
 * plate at each end. Left and Right (or minus and plus on the keyboard) step it while it has the focus; holding
 * Shift steps by ten.
 */
public class Stepper extends AbstractWidget implements Themed {
    private static final int BUTTON_W = 14;

    private final Slider.Model model;
    protected Palette palette = Palette.PANEL;

    public Stepper(int w, int h, Component name, Slider.Model model) {
        super(0, 0, w, h, name);
        this.model = model;
    }

    public Stepper flavour(Flavour flavour) {
        usePalette(flavour.palette());
        return this;
    }

    @Override
    public void usePalette(Palette palette) {
        this.palette = palette;
    }

    private void step(int by) {
        int next = Steps.moved(model.min(), model.max(), model.step(), model.value(), by);
        if (next != model.value()) {
            model.set(next);
        }
    }

    @Override
    public void onClick(MouseButtonEvent event, boolean doubleClick) {
        int many = event.hasShiftDown() ? 10 : 1;
        if (event.x() < getX() + BUTTON_W) {
            step(-many);
        } else if (event.x() >= getRight() - BUTTON_W) {
            step(many);
        }
    }

    @Override
    public boolean keyPressed(KeyEvent event) {
        if (!active || !isFocused()) {
            return false;
        }
        int many = event.hasShiftDown() ? 10 : 1;
        switch (event.key()) {
            case InputConstants.KEY_LEFT, InputConstants.KEY_MINUS -> step(-many);
            case InputConstants.KEY_RIGHT, InputConstants.KEY_EQUALS -> step(many);
            default -> {
                return false;
            }
        }
        playDownSound(Minecraft.getInstance().getSoundManager());
        return true;
    }

    @Override
    protected void extractWidgetRenderState(GuiGraphicsExtractor graphics) {
        Font font = Minecraft.getInstance().font;
        int x = getX();
        int y = getY();
        boolean hot = active && Ink.hot(this);
        int mouseX = graphics.mouseX();
        Surfaces.well(graphics, palette, x, y, width, height, hot ? palette.accentDeep : palette.wellEdge);
        drawEnd(graphics, x, model.value() > model.min(), hot && isHovered && mouseX < x + BUTTON_W, true);
        drawEnd(graphics, x + width - BUTTON_W, model.value() < model.max(), hot && isHovered && mouseX >= x + width - BUTTON_W, false);
        String text = Ink.trim(font, model.format(model.value()).getString(), width - 2 * BUTTON_W - 4);
        int colour = active ? palette.textStrong : palette.textOff;
        graphics.text(font, text, x + (width - font.width(text)) / 2, y + (height - 8) / 2 + 1, colour, true);
    }

    private void drawEnd(GuiGraphicsExtractor graphics, int x, boolean canStep, boolean hot, boolean minus) {
        boolean usable = active && canStep;
        int face = !usable ? Colours.shade(palette.raised, -0.3F) : hot ? palette.raisedHot : palette.raised;
        Surfaces.plate(graphics, x, getY(), BUTTON_W, height, face);
        int colour = !usable ? palette.textOff : hot ? palette.textStrong : palette.text;
        (minus ? Glyphs.MINUS : Glyphs.PLUS).drawCentred(graphics, x, getY(), BUTTON_W, height, colour);
    }

    @Override
    protected void updateWidgetNarration(NarrationElementOutput output) {
        output.add(NarratedElementType.TITLE, Component.translatable("panelwork.narrate.value", getMessage(), model.format(model.value())));
        output.add(NarratedElementType.USAGE, Component.translatable("panelwork.narrate.stepper"));
    }
}
