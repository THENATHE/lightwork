package com.thenathe.panelwork.list;

import com.thenathe.panelwork.draw.Glyph;
import com.thenathe.panelwork.draw.Glyphs;
import com.thenathe.panelwork.layout.RowColumns;
import com.thenathe.panelwork.layout.TextItems;
import com.thenathe.panelwork.theme.Metrics;
import com.thenathe.panelwork.theme.Palette;
import com.thenathe.panelwork.widget.PlateButton;
import com.thenathe.panelwork.widget.TextWell;
import java.util.ArrayList;
import java.util.List;
import java.util.function.BooleanSupplier;
import java.util.function.Consumer;
import java.util.function.Function;
import java.util.function.Supplier;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.components.AbstractWidget;
import net.minecraft.client.gui.components.Tooltip;
import net.minecraft.network.chat.Component;
import net.minecraft.util.FormattedCharSequence;

/**
 * One line of a list of texts that the player edits, such as ids or names: the text in a field across the whole
 * row, where a long id can be read, and a button in the reset's column that takes the line out. The row a new
 * text is typed into looks the same, with a hint in its empty field and a plus for its button.
 *
 * <p>{@link #addAll} writes a whole list this way. What is typed is kept on Enter or on leaving the field. Text
 * that is refused stays out of the list, and the row says why in a line under itself.
 */
public final class ItemRow extends ListEntry {
    private final Component name;
    private final TextWell field;
    private final PlateButton button;
    private final boolean adds;
    private Function<String, Component> refusal = text -> null;
    private Consumer<String> keep = text -> { };
    private BooleanSupplier enabled = () -> true;
    private Component description;
    private Runnable press = () -> { };
    private Component hint;
    private Palette hintPalette;
    private Component refused;
    private String draft = "";
    private boolean draftJustKept;

    private ItemRow(Component name, Supplier<String> value, Glyph glyph, Component buttonWords, boolean adds) {
        this.name = name;
        this.adds = adds;
        this.field = new TextWell(0, Metrics.CONTROL_H, name, adds ? () -> draft : value, this::typed);
        this.button = new PlateButton(0, 0, RowColumns.RESET, Metrics.CONTROL_H, buttonWords, () -> press.run()).glyphOnly(glyph);
        this.button.setTooltip(Tooltip.create(buttonWords));
    }

    /**
     * A line that is in the list.
     *
     * @param name   what the line is, for search, narration and the description box; it is not drawn
     * @param keep   takes the text typed over the line
     * @param remove takes the line out
     */
    public static ItemRow item(Component name, Supplier<String> value, Consumer<String> keep, Runnable remove) {
        ItemRow row = new ItemRow(name, value, Glyphs.CROSS, Component.translatable("panelwork.item.remove"), false);
        row.keep = keep;
        row.press = remove;
        return row;
    }

    /**
     * The line a new text is typed into. It is handed over on Enter, on leaving the field, or with the plus.
     *
     * @param hint shown in the empty field, such as "Add a structure"
     */
    public static ItemRow adder(Component name, Component hint, Consumer<String> add) {
        ItemRow row = new ItemRow(name, () -> "", Glyphs.PLUS, Component.translatable("panelwork.item.add"), true);
        row.keep = add;
        row.hint = hint;
        // The plus has nothing of its own to do: pressing it takes the keyboard focus from the field, which hands its text over.
        return row;
    }

    /**
     * Writes a list of texts as rows: one for each entry and one to add to it. No entry is blank or there twice.
     *
     * @param name    the list's name, as for {@link #item}
     * @param hint    shown in the empty field of the last row
     * @param items   the list as it is now
     * @param refusal why a text cannot go into the list, or null when it can
     * @param keep    takes the list after every change; it should store it and write the screen's list again
     * @return the rows, for a description or a condition on each
     */
    public static List<ItemRow> addAll(ListBuilder list, Component name, Component hint, List<String> items,
                                       Function<String, Component> refusal, Consumer<List<String>> keep) {
        List<ItemRow> rows = new ArrayList<>();
        for (int i = 0; i < items.size(); i++) {
            int index = i;
            rows.add(list.add(item(name, () -> items.get(index),
                    typed -> keepIfChanged(items, TextItems.replaced(items, index, typed), keep),
                    () -> keep.accept(TextItems.removed(items, index))).refusal(refusal)));
        }
        rows.add(list.add(adder(name, hint, typed -> keepIfChanged(items, TextItems.added(items, typed), keep)).refusal(refusal)));
        return rows;
    }

    private static void keepIfChanged(List<String> before, List<String> after, Consumer<List<String>> keep) {
        if (after != before) {
            keep.accept(after);
        }
    }

    /** Whether this is the row a new text is typed into. */
    public boolean isAdder() {
        return adds;
    }

    /** The row's field, for a screen that gives it the keyboard focus. */
    public TextWell field() {
        return field;
    }

    /** Says why a text is refused, or null when it is fine. Blank text is never asked about. */
    public ItemRow refusal(Function<String, Component> refusal) {
        this.refusal = refusal;
        return this;
    }

    public ItemRow description(Component description) {
        this.description = description;
        return this;
    }

    /** Greys the row while this doesn't hold. */
    public ItemRow enabledWhen(BooleanSupplier enabled) {
        this.enabled = enabled;
        return this;
    }

    private void typed(String text) {
        String stripped = text.strip();
        refused = stripped.isEmpty() ? null : refusal.apply(stripped);
        if (refused != null) {
            // An adder keeps what was typed so it can be put right; a line goes back to what it said.
            draft = adds ? text : "";
            draftJustKept = adds;
            return;
        }
        draft = "";
        keep.accept(stripped);
    }

    private List<FormattedCharSequence> refusedLines(Font font, int listW) {
        return refused == null ? List.of() : font.split(refused, listW - 4);
    }

    @Override
    public int height(Font font, int listW) {
        int lines = refusedLines(font, listW).size();
        return Metrics.ROW_H + lines * Metrics.LINE + (lines > 0 ? 2 : 0);
    }

    @Override
    public void place(Font font, int x, int top, int listW) {
        boolean usable = enabled.getAsBoolean();
        field.setX(x);
        field.setY(top + (Metrics.ROW_H - Metrics.CONTROL_H) / 2);
        field.setWidth(TextItems.fieldW(listW));
        field.active = usable;
        button.setX(x + new RowColumns(listW).resetDx());
        button.setY(field.getY());
        button.active = usable;
    }

    @Override
    public void draw(Frame frame) {
        if (hint != null && hintPalette != frame.palette()) {
            hintPalette = frame.palette();
            field.setHint(hint.copy().withColor(hintPalette.textOff));
        }
        if (draftJustKept) {
            // the field has put the kept text back with its cursor at the start; typing goes on at the end
            draftJustKept = false;
            field.moveCursorToEnd(false);
        }
        int lineY = frame.top() + Metrics.ROW_H - 1;
        for (FormattedCharSequence line : refusedLines(frame.font(), frame.w())) {
            frame.graphics().text(frame.font(), line, frame.x() + 2, lineY, frame.palette().error, false);
            lineY += Metrics.LINE;
        }
    }

    @Override
    public List<AbstractWidget> widgets() {
        return List.of(field, button);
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
