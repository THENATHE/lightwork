package com.thenathe.panelwork.list;

import com.thenathe.panelwork.draw.Ink;
import com.thenathe.panelwork.layout.RowColumns;
import com.thenathe.panelwork.theme.Metrics;
import com.thenathe.panelwork.widget.PlateButton;
import java.util.List;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.components.AbstractWidget;
import net.minecraft.network.chat.Component;

/**
 * A label with a button that does something at once or opens another screen. The button's words differ from the
 * label: the label says what it is about, the button what happens.
 */
public final class ActionRow extends ListEntry {
    private final Component label;
    private final PlateButton button;
    private final boolean twoClicks;
    private Component description;

    public ActionRow(Component label, PlateButton button) {
        this(label, button, false);
    }

    private ActionRow(Component label, PlateButton button, boolean twoClicks) {
        this.label = label;
        this.button = button;
        this.twoClicks = twoClicks;
    }

    public static ActionRow of(Component label, Component buttonWords, Runnable action) {
        return new ActionRow(label, new PlateButton(0, 0, 0, Metrics.CONTROL_H, buttonWords, action));
    }

    /** An action that can't be undone: the first click turns the button into "Click again to confirm". */
    public static ActionRow twoClicks(Component label, Component buttonWords, Runnable action) {
        PlateButton button = new PlateButton(0, 0, 0, Metrics.CONTROL_H, buttonWords, action)
                .twoClicks(Component.translatable("panelwork.confirm"));
        return new ActionRow(label, button, true);
    }

    public ActionRow description(Component description) {
        this.description = description;
        return this;
    }

    @Override
    public int height(Font font, int listW) {
        return Metrics.ROW_H;
    }

    /** The button starts further right when its own words are short and the label is long; a two-click one never does, as its words change. */
    private int buttonDx(Font font, int listW) {
        int usual = new RowColumns(listW).actionDx();
        if (twoClicks) {
            return usual;
        }
        int needed = font.width(label) + RowColumns.NAME_GAP;
        int latest = listW - (font.width(button.getMessage()) + 10);
        return Math.max(usual, Math.min(needed, latest));
    }

    @Override
    public void place(Font font, int x, int top, int listW) {
        int dx = buttonDx(font, listW);
        button.setX(x + dx);
        button.setY(top + (Metrics.ROW_H - Metrics.CONTROL_H) / 2);
        button.setWidth(listW - dx);
    }

    @Override
    public void draw(Frame frame) {
        String text = Ink.trim(frame.font(), label.getString(), RowColumns.nameRoom(button.getX() - frame.x()));
        frame.graphics().text(frame.font(), text, frame.x(), frame.top() + (Metrics.ROW_H - 8) / 2, frame.palette().text, true);
    }

    @Override
    public List<AbstractWidget> widgets() {
        return List.of(button);
    }

    @Override
    public boolean lightsUp() {
        return true;
    }

    @Override
    public Component name() {
        return label;
    }

    @Override
    public Component description() {
        return description;
    }
}
