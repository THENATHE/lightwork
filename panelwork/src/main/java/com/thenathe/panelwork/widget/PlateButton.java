package com.thenathe.panelwork.widget;

import com.thenathe.panelwork.draw.Glyph;
import com.thenathe.panelwork.draw.Ink;
import com.thenathe.panelwork.draw.Surfaces;
import com.thenathe.panelwork.theme.Colours;
import com.thenathe.panelwork.theme.Flavour;
import com.thenathe.panelwork.theme.Metrics;
import com.thenathe.panelwork.theme.Palette;
import com.thenathe.panelwork.theme.Themed;
import java.util.function.BooleanSupplier;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.AbstractButton;
import net.minecraft.client.gui.narration.NarrationElementOutput;
import net.minecraft.client.input.InputWithModifiers;
import net.minecraft.network.chat.Component;
import net.minecraft.util.Util;

/**
 * The button used everywhere: footers, choice segments, actions. A chosen button is filled with the amber accent.
 * It can carry a glyph before its label, or only a glyph, and a dim tag word after it. With
 * {@link #twoClicks} the first click only arms it, for actions that can't be undone.
 */
public class PlateButton extends AbstractButton implements Themed {
    private final Runnable action;
    private final Component idleLabel;
    protected Palette palette = Palette.PANEL;
    private BooleanSupplier chosen = () -> false;
    private Glyph glyph;
    private boolean glyphOnly;
    private Component tag;
    private Component armedLabel;
    private long armedUntil;

    public PlateButton(int x, int y, int w, int h, Component label, Runnable action) {
        super(x, y, w, h, label);
        this.action = action;
        this.idleLabel = label;
    }

    public PlateButton flavour(Flavour flavour) {
        usePalette(flavour.palette());
        return this;
    }

    @Override
    public void usePalette(Palette palette) {
        this.palette = palette;
    }

    public PlateButton chosenWhen(BooleanSupplier chosen) {
        this.chosen = chosen;
        return this;
    }

    /** Puts a glyph before the label. */
    public PlateButton glyph(Glyph glyph) {
        this.glyph = glyph;
        return this;
    }

    /** Shows only the glyph; the label is still used for narration. */
    public PlateButton glyphOnly(Glyph glyph) {
        this.glyph = glyph;
        this.glyphOnly = true;
        return this;
    }

    /** A small dim word after the label, such as "Experimental". */
    public PlateButton tag(Component tag) {
        this.tag = tag;
        return this;
    }

    /**
     * Makes the first click arm the button and only a second one within four seconds act. While it is armed the
     * button shows these words, such as "Click again to confirm", so it has to be wide enough for them.
     */
    public PlateButton twoClicks(Component armedLabel) {
        this.armedLabel = armedLabel;
        return this;
    }

    protected boolean isChosen() {
        return chosen.getAsBoolean();
    }

    /** Whether the first of two clicks was made and the second is still awaited. */
    public boolean isArmed() {
        return armedLabel != null && Util.getMillis() < armedUntil;
    }

    @Override
    public void onPress(InputWithModifiers input) {
        if (armedLabel == null) {
            action.run();
        } else if (isArmed()) {
            armedUntil = 0;
            action.run();
        } else {
            armedUntil = Util.getMillis() + Metrics.ARMED_MS;
        }
    }

    protected boolean lit() {
        return active && Ink.hot(this);
    }

    protected int face(boolean hot, boolean isChosen) {
        if (!active && !isChosen) {
            return Colours.shade(palette.raised, -0.3F);
        }
        if (isChosen) {
            return hot ? palette.accentHot : palette.accent;
        }
        return hot ? palette.raisedHot : palette.raised;
    }

    protected int textColour(boolean hot, boolean isChosen) {
        if (isChosen) {
            return palette.accentText;
        }
        if (!active) {
            return palette.textOff;
        }
        return hot ? palette.textStrong : palette.text;
    }

    @Override
    protected void extractContents(GuiGraphicsExtractor graphics) {
        if (armedLabel != null) {
            boolean armed = isArmed();
            setMessage(armed ? armedLabel : idleLabel);
            if (armed) {
                int plate = lit() ? Colours.shade(palette.errorPlate, 0.15F) : palette.errorPlate;
                Surfaces.plate(graphics, getX(), getY(), width, height, plate);
                drawLabel(graphics, palette.textStrong, 0);
                return;
            }
        }
        boolean hot = lit();
        boolean isChosen = isChosen();
        Surfaces.plate(graphics, getX(), getY(), width, height, face(hot, isChosen));
        if (hot && !isChosen) {
            Surfaces.outline(graphics, getX(), getY(), width, height, palette.accentDeep);
        }
        drawLabel(graphics, textColour(hot, isChosen), 0);
    }

    /** Centres the glyph and label, leaving {@code reserved} pixels free at the right. */
    protected void drawLabel(GuiGraphicsExtractor graphics, int colour, int reserved) {
        Font font = Minecraft.getInstance().font;
        int room = width - 8 - reserved;
        if (glyphOnly) {
            glyph.drawCentred(graphics, getX(), getY(), width - reserved, height, colour);
            return;
        }
        int glyphW = glyph == null ? 0 : glyph.width() + 4;
        String text = Ink.trim(font, getMessage().getString(), room - glyphW);
        String tagText = tag == null ? "" : Ink.trim(font, tag.getString(), Math.max(0, room - glyphW - font.width(text) - 4));
        int tagW = tagText.isEmpty() ? 0 : font.width(tagText) + 4;
        int contentW = glyphW + font.width(text) + tagW;
        int x = getX() + (width - reserved - contentW) / 2;
        int textY = getY() + (height - 8) / 2;
        if (glyph != null) {
            glyph.draw(graphics, x, getY() + (height - glyph.height()) / 2, colour);
            x += glyphW;
        }
        boolean shadow = colour != palette.accentText;
        graphics.text(font, text, x, textY, colour, shadow);
        if (!tagText.isEmpty()) {
            graphics.text(font, tagText, x + font.width(text) + 4, textY, isChosen() ? palette.accentText : palette.textDim, false);
        }
    }

    @Override
    protected void updateWidgetNarration(NarrationElementOutput output) {
        defaultButtonNarrationText(output);
    }
}
