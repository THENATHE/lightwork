package com.thenathe.panelwork.list;

import com.thenathe.panelwork.layout.RowColumns;
import com.thenathe.panelwork.theme.Metrics;
import com.thenathe.panelwork.widget.CycleButton;
import com.thenathe.panelwork.widget.Dropdown;
import com.thenathe.panelwork.widget.KeyBindButton;
import com.thenathe.panelwork.widget.NumberWell;
import com.thenathe.panelwork.widget.PlateButton;
import com.thenathe.panelwork.widget.PopupList;
import com.thenathe.panelwork.widget.Slider;
import com.thenathe.panelwork.widget.Stepper;
import com.thenathe.panelwork.widget.Swatch;
import com.thenathe.panelwork.widget.TextWell;
import com.thenathe.panelwork.widget.Toggle;
import it.unimi.dsi.fastutil.booleans.BooleanConsumer;
import java.util.ArrayList;
import java.util.List;
import java.util.function.BooleanSupplier;
import java.util.function.Consumer;
import java.util.function.IntConsumer;
import java.util.function.IntSupplier;
import java.util.function.Supplier;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.network.chat.Component;

/**
 * Writes a list's entries in the order they are called for. Each method makes the entry with the right control and
 * returns it, so a row can go on to take a description, a reset or a condition:
 *
 * <pre>{@code
 * list.caption(Component.literal("Travel"));
 * list.toggle(Component.literal("Show road lights"), settings::roadLights, settings::setRoadLights)
 *         .reset(() -> !settings.roadLights(), () -> settings.setRoadLights(true))
 *         .description(Component.literal("Lights along charted roads at night."));
 * }</pre>
 */
public final class ListBuilder {
    private final List<ListEntry> entries = new ArrayList<>();
    private final PopupList popup;

    /** @param popup the screen's popup list, which dropdowns open */
    public ListBuilder(PopupList popup) {
        this.popup = popup;
    }

    public List<ListEntry> entries() {
        return entries;
    }

    public <T extends ListEntry> T add(T entry) {
        entries.add(entry);
        return entry;
    }

    public Caption caption(Component caption) {
        return add(new Caption(caption));
    }

    public Subheading subheading(Component caption) {
        return add(new Subheading(caption));
    }

    public Note note(Component text) {
        return add(new Note(text));
    }

    public CardEntry card(Component heading, Component text) {
        return add(new CardEntry(heading, text));
    }

    public SettingRow toggle(Component name, BooleanSupplier value, BooleanConsumer onChange) {
        return add(SettingRow.fixed(name, new Toggle(name, value, onChange)));
    }

    public SettingRow slider(Component name, Slider.Model model) {
        return add(SettingRow.stretched(name, new Slider(0, Metrics.CONTROL_H, model)));
    }

    public SettingRow stepper(Component name, Slider.Model model) {
        return add(SettingRow.stretched(name, new Stepper(0, Metrics.CONTROL_H, name, model)));
    }

    public SettingRow dropdown(Component name, Dropdown.Model model) {
        Font font = Minecraft.getInstance().font;
        int widest = 0;
        for (Component choice : model.choices()) {
            widest = Math.max(widest, Dropdown.widthFor(font, choice));
        }
        return add(SettingRow.stretched(name, new Dropdown(0, Metrics.CONTROL_H, model, popup)).wantedWidth(widest));
    }

    /** A button that goes to the next choice on each press. For two or three choices that need no list. */
    public SettingRow cycle(Component name, Dropdown.Model model) {
        return add(SettingRow.stretched(name, new CycleButton(0, Metrics.CONTROL_H, model)));
    }

    /**
     * Up to three choices as buttons side by side, the chosen one amber. With more choices, or words that don't
     * fit a third of the control column, use {@link #dropdown}.
     */
    public SettingRow segments(Component name, Dropdown.Model model) {
        Font font = Minecraft.getInstance().font;
        List<Component> choices = model.choices();
        int widest = 0;
        for (Component choice : choices) {
            widest = Math.max(widest, font.width(choice) + 10);
        }
        int total = Math.max(choices.size() * widest + 2 * (choices.size() - 1), RowColumns.MIN_CONTROL_W);
        int[] widths = RowColumns.segmentWidths(total, choices.size());
        List<PlateButton> buttons = new ArrayList<>();
        for (int i = 0; i < choices.size(); i++) {
            int index = i;
            PlateButton button = new PlateButton(0, 0, widths[i], Metrics.CONTROL_H, choices.get(i), () -> model.set(index));
            buttons.add(button.chosenWhen(() -> model.value() == index));
        }
        return add(SettingRow.sideBySide(name, buttons));
    }

    public SettingRow text(Component name, Supplier<String> value, Consumer<String> keep) {
        return add(SettingRow.stretched(name, new TextWell(0, Metrics.CONTROL_H, name, value, keep)));
    }

    public SettingRow number(Component name, IntSupplier value, IntConsumer keep) {
        return add(SettingRow.stretched(name, new NumberWell(0, Metrics.CONTROL_H, name, value, keep)));
    }

    /** A row for one of the game's key bindings: press the button, then the key. */
    public SettingRow keyBind(KeyMapping mapping) {
        Component name = Component.translatable(mapping.getName());
        return add(SettingRow.stretched(name, KeyBindButton.of(0, Metrics.CONTROL_H, mapping))
                .reset(() -> !mapping.isDefault(), () -> {
                    mapping.setKey(mapping.getDefaultKey());
                    KeyMapping.resetMapping();
                    Minecraft.getInstance().options.save();
                }));
    }

    /** A row of colours to pick one from. {@code names} and {@code colours} go together. */
    public SettingRow swatches(Component name, List<Component> names, int[] colours, IntSupplier value, IntConsumer pick) {
        List<Swatch> swatches = new ArrayList<>();
        for (int i = 0; i < colours.length; i++) {
            int index = i;
            swatches.add(new Swatch(names.get(i), colours[i], () -> pick.accept(index)).chosenWhen(() -> value.getAsInt() == index));
        }
        return add(SettingRow.sideBySide(name, swatches));
    }

    public ActionRow action(Component label, Component buttonWords, Runnable action) {
        return add(ActionRow.of(label, buttonWords, action));
    }

    /** An action that can't be undone: it takes two clicks. */
    public ActionRow confirm(Component label, Component buttonWords, Runnable action) {
        return add(ActionRow.twoClicks(label, buttonWords, action));
    }

    /** A button as wide as the list, for a narrow column of things to do. */
    public ButtonRow button(Component words, Runnable action) {
        return add(ButtonRow.of(words, action));
    }

    public StatusRow status(Component name, Supplier<Component> value) {
        return add(new StatusRow(name, value));
    }
}
