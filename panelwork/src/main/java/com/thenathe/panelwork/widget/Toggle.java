package com.thenathe.panelwork.widget;

import com.thenathe.panelwork.draw.Ink;
import com.thenathe.panelwork.draw.Surfaces;
import com.thenathe.panelwork.theme.Colours;
import com.thenathe.panelwork.theme.Flavour;
import com.thenathe.panelwork.theme.Palette;
import com.thenathe.panelwork.theme.Themed;
import it.unimi.dsi.fastutil.booleans.BooleanConsumer;
import java.util.function.BooleanSupplier;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.AbstractButton;
import net.minecraft.client.gui.narration.NarrationElementOutput;
import net.minecraft.client.input.InputWithModifiers;
import net.minecraft.network.chat.CommonComponents;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;

/**
 * A 26x14 on/off switch: a rounded track, amber when on, with a light knob at the side it is on. It reads its
 * value every frame, so it follows a reset or a change made elsewhere.
 */
public class Toggle extends AbstractButton implements Themed {
    public static final int WIDTH = 26;
    public static final int HEIGHT = 14;
    private static final int KNOB = 10;

    private final BooleanSupplier value;
    private final BooleanConsumer onChange;
    protected Palette palette = Palette.PANEL;

    /** @param name what is switched, for the narrator: "Fog: ON" */
    public Toggle(Component name, BooleanSupplier value, BooleanConsumer onChange) {
        super(0, 0, WIDTH, HEIGHT, name);
        this.value = value;
        this.onChange = onChange;
    }

    public Toggle flavour(Flavour flavour) {
        usePalette(flavour.palette());
        return this;
    }

    @Override
    public void usePalette(Palette palette) {
        this.palette = palette;
    }

    public boolean isOn() {
        return value.getAsBoolean();
    }

    @Override
    public void onPress(InputWithModifiers input) {
        onChange.accept(!isOn());
    }

    @Override
    protected void extractContents(GuiGraphicsExtractor graphics) {
        boolean hot = active && Ink.hot(this);
        boolean on = isOn();
        int x = getX();
        int y = getY();
        int track;
        if (on) {
            track = active ? (hot ? palette.accentHot : palette.accent) : Colours.shade(palette.accent, -0.55F);
        } else {
            track = palette.well;
        }
        Surfaces.framed(graphics, x, y, WIDTH, HEIGHT, track, hot ? palette.accentDeep : palette.wellEdge);
        int knobX = on ? x + WIDTH - KNOB - 2 : x + 2;
        int knob = active ? (hot ? palette.textStrong : palette.text) : palette.textOff;
        Surfaces.rounded(graphics, knobX, y + 2, KNOB, HEIGHT - 4, knob);
    }

    @Override
    protected MutableComponent createNarrationMessage() {
        return CommonComponents.optionStatus(getMessage(), isOn());
    }

    @Override
    protected void updateWidgetNarration(NarrationElementOutput output) {
        defaultButtonNarrationText(output);
    }
}
