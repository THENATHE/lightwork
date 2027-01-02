package com.thenathe.panelwork.list;

import com.thenathe.panelwork.draw.Ink;
import com.thenathe.panelwork.layout.RowColumns;
import com.thenathe.panelwork.theme.Metrics;
import com.thenathe.panelwork.theme.Palette;
import com.thenathe.panelwork.widget.ResetButton;
import java.util.ArrayList;
import java.util.List;
import java.util.function.BooleanSupplier;
import java.util.function.Supplier;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.components.AbstractWidget;
import net.minecraft.network.chat.Component;
import net.minecraft.util.FormattedCharSequence;

/**
 * A setting: its name at the left, its control at the right and, when it has a default, a reset after that.
 * A row says in words under itself why it is greyed or what it waits for ({@link #detail}), and its description
 * shows in the box under the list.
 *
 * <p>One control that is stretched takes the usual control width, less for a long name and more for long choices.
 * Several controls (segments, swatches) keep their own widths and stand side by side.
 */
public final class SettingRow extends ListEntry {
    /** A line under a row: its words and its colour, such as the palette's notice colour for a reason. */
    public record Detail(Component text, int colour) {
    }

    private final Component name;
    private final List<AbstractWidget> controls;
    private final boolean stretch;
    private final List<AbstractWidget> widgets = new ArrayList<>();
    private int wantedW;
    private ResetButton reset;
    private Component description;
    private BooleanSupplier enabled = () -> true;
    private BooleanSupplier changed = () -> false;
    private Supplier<Detail> detail = () -> null;

    private SettingRow(Component name, List<AbstractWidget> controls, boolean stretch) {
        this.name = name;
        this.controls = controls;
        this.stretch = stretch;
        widgets.addAll(controls);
    }

    /** A row whose control keeps its own size, such as a toggle. */
    public static SettingRow fixed(Component name, AbstractWidget control) {
        return new SettingRow(name, List.of(control), false);
    }

    /** A row whose control takes the control column: a slider, a dropdown, a field. */
    public static SettingRow stretched(Component name, AbstractWidget control) {
        return new SettingRow(name, List.of(control), true);
    }

    /** A row of several controls side by side, two apart, each as wide as it is. */
    public static SettingRow sideBySide(Component name, List<? extends AbstractWidget> controls) {
        return new SettingRow(name, List.copyOf(controls), false);
    }

    /** The width the control would like, such as its widest choice; it gets it when the name leaves room. */
    public SettingRow wantedWidth(int wantedW) {
        this.wantedW = wantedW;
        return this;
    }

    /** Adds the reset. It is active while {@code canReset} holds, and the row then shows its changed mark. */
    public SettingRow reset(BooleanSupplier canReset, Runnable reset) {
        this.reset = new ResetButton(canReset, reset);
        this.changed = canReset;
        widgets.add(this.reset);
        return this;
    }

    public SettingRow description(Component description) {
        this.description = description;
        return this;
    }

    /** Greys the row and its controls while this doesn't hold. Say why with {@link #detail}. */
    public SettingRow enabledWhen(BooleanSupplier enabled) {
        this.enabled = enabled;
        return this;
    }

    /** A line under the row, asked for every frame; null for none. */
    public SettingRow detail(Supplier<Detail> detail) {
        this.detail = detail;
        return this;
    }

    private List<FormattedCharSequence> detailLines(Font font, int listW) {
        Detail line = detail.get();
        return line == null ? List.of() : font.split(line.text(), listW - 4);
    }

    @Override
    public int height(Font font, int listW) {
        int lines = detailLines(font, listW).size();
        return Metrics.ROW_H + lines * Metrics.LINE + (lines > 0 ? 2 : 0);
    }

    private int controlsW() {
        int total = 0;
        for (AbstractWidget control : controls) {
            total += control.getWidth() + Metrics.BUTTON_GAP;
        }
        return total - Metrics.BUTTON_GAP;
    }

    private int nameW(Font font) {
        return font.width(name) + RowColumns.CHANGED_ROOM;
    }

    @Override
    public void place(Font font, int x, int top, int listW) {
        RowColumns columns = new RowColumns(listW);
        boolean usable = enabled.getAsBoolean();
        if (stretch) {
            controls.getFirst().setWidth(columns.controlWFor(nameW(font), wantedW));
        }
        int controlX = x + columns.controlEndDx() - controlsW();
        for (AbstractWidget control : controls) {
            control.setX(controlX);
            control.setY(top + (Metrics.ROW_H - control.getHeight()) / 2);
            control.active = usable;
            controlX += control.getWidth() + Metrics.BUTTON_GAP;
        }
        if (reset != null) {
            reset.setX(x + columns.resetDx());
            reset.setY(top + (Metrics.ROW_H - ResetButton.SIZE) / 2);
        }
    }

    @Override
    public void draw(Frame frame) {
        Font font = frame.font();
        Palette palette = frame.palette();
        boolean usable = enabled.getAsBoolean();
        boolean isChanged = changed.getAsBoolean();
        int room = RowColumns.nameRoom(controls.getFirst().getX() - frame.x()) - (isChanged ? RowColumns.CHANGED_ROOM : 0);
        String label = Ink.trim(font, name.getString(), room);
        int labelY = frame.top() + (Metrics.ROW_H - 8) / 2;
        frame.graphics().text(font, label, frame.x(), labelY, usable ? palette.text : palette.textOff, usable);
        if (isChanged) {
            int markX = frame.x() + font.width(label) + 3;
            frame.graphics().fill(markX, labelY + 2, markX + 3, labelY + 5, palette.changed);
        }
        Detail line = detail.get();
        int lineY = frame.top() + Metrics.ROW_H - 1;
        for (FormattedCharSequence text : detailLines(font, frame.w())) {
            frame.graphics().text(font, text, frame.x() + 2, lineY, line.colour(), false);
            lineY += Metrics.LINE;
        }
    }

    @Override
    public List<AbstractWidget> widgets() {
        return widgets;
    }

    @Override
    public boolean lightsUp() {
        return true;
    }

    @Override
    public Component name() {
        return name;
    }

    @Override
    public Component description() {
        return description;
    }
}
