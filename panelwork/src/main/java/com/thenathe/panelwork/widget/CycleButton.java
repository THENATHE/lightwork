package com.thenathe.panelwork.widget;

import java.util.List;
import net.minecraft.client.input.InputWithModifiers;
import net.minecraft.network.chat.Component;

/**
 * A button that shows one of a few choices and goes to the next on each press, and after the last back to the
 * first. For two or three choices that need no list; with Shift held it goes backwards.
 */
public class CycleButton extends PlateButton {
    private final Dropdown.Model model;

    public CycleButton(int w, int h, Dropdown.Model model) {
        super(0, 0, w, h, Component.empty(), () -> { });
        this.model = model;
    }

    @Override
    public void onPress(InputWithModifiers input) {
        model.set(next(model.value(), model.choices().size(), input.hasShiftDown() ? -1 : 1));
    }

    /** The choice after (or before) this one, going round at the ends. */
    public static int next(int value, int choices, int by) {
        return choices == 0 ? 0 : Math.floorMod(value + by, choices);
    }

    @Override
    public Component getMessage() {
        List<Component> choices = model.choices();
        int value = model.value();
        return value >= 0 && value < choices.size() ? choices.get(value) : Component.empty();
    }
}
