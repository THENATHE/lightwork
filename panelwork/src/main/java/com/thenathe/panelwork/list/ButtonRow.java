package com.thenathe.panelwork.list;

import com.thenathe.panelwork.theme.Metrics;
import com.thenathe.panelwork.widget.PlateButton;
import java.util.List;
import java.util.function.BooleanSupplier;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.components.AbstractWidget;
import net.minecraft.network.chat.Component;

/**
 * A button as wide as the list, for a column too narrow for a label beside it: the things a screen can do, one
 * under the other. Its words say what happens.
 *
 * <pre>{@code
 * list.button(Component.literal("Chart a new road"), this::start)
 *         .enabledWhen(() -> !charting)
 *         .description(Component.literal("Walk the road once and it is yours."));
 * }</pre>
 */
public final class ButtonRow extends ListEntry {
    private static final int H = Metrics.CONTROL_H + 4;

    private final PlateButton button;
    private BooleanSupplier enabled = () -> true;
    private Component description;

    public ButtonRow(PlateButton button) {
        this.button = button;
    }

    public static ButtonRow of(Component words, Runnable action) {
        return new ButtonRow(new PlateButton(0, 0, 0, Metrics.CONTROL_H, words, action));
    }

    /** The button itself, to give it a glyph or make it take two clicks. */
    public PlateButton button() {
        return button;
    }

    /** Amber while this holds: the choice that is in force. */
    public ButtonRow chosenWhen(BooleanSupplier chosen) {
        button.chosenWhen(chosen);
        return this;
    }

    /** Greyed and not clickable while this doesn't hold. The description should say why. */
    public ButtonRow enabledWhen(BooleanSupplier enabled) {
        this.enabled = enabled;
        return this;
    }

    public ButtonRow description(Component description) {
        this.description = description;
        return this;
    }

    @Override
    public int height(Font font, int listW) {
        return H;
    }

    @Override
    public void place(Font font, int x, int top, int listW) {
        button.setX(x);
        button.setY(top + 2);
        button.setWidth(listW);
        button.active = enabled.getAsBoolean();
    }

    @Override
    public void draw(Frame frame) {
    }

    @Override
    public List<AbstractWidget> widgets() {
        return List.of(button);
    }

    @Override
    public boolean isGrouped() {
        return false;
    }

    @Override
    public Component name() {
        return button.getMessage();
    }

    @Override
    public Component description() {
        return description;
    }
}
