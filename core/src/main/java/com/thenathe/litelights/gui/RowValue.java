package com.thenathe.litelights.gui;

import com.thenathe.litelights.api.ModuleSettings;
import com.thenathe.litelights.config.BoolOption;
import com.thenathe.litelights.config.Cost;
import com.thenathe.litelights.config.CustomRow;
import com.thenathe.litelights.config.EnumOption;
import com.thenathe.litelights.config.FloatOption;
import com.thenathe.litelights.config.IntOption;
import com.thenathe.litelights.config.Option;
import com.thenathe.litelights.config.Pages;
import com.thenathe.litelights.config.RowNote;
import com.thenathe.litelights.config.RowOutcome;
import com.thenathe.litelights.config.RowState;
import com.thenathe.litelights.config.SettingsLayout;
import com.thenathe.litelights.config.TextOption;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.locale.Language;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.ComponentUtils;
import org.jspecify.annotations.Nullable;

/**
 * One settings row seen as an int, whatever is behind it: a registered option or a module's
 * custom row. A switch is 0 or 1, a choice an index, a slider a step count or a whole number.
 * Widgets only talk to this, so every kind of row gets the same controls, reset and marks.
 */
public interface RowValue {
    /**
     * {@code NUMBER} rows take a typed whole number ({@link #roundTyped} says what it becomes);
     * {@code TEXT} rows a line ({@link #text}); {@code NOTICE} rows have no control, only a status
     * where the control would be.
     */
    enum Kind { TOGGLE, CHOICE, SLIDER, NUMBER, TEXT, NOTICE }

    /**
     * A small tag after a row's name, such as "Experimental", what it says when pointed at, if more
     * than that, and what stands for it where there is no room for the word.
     */
    record Tag(Component text, @Nullable Component tooltip, Glyphs picture) {
        /** The tooltip is the translation at {@code <key>.tooltip}, where there is one. */
        static Tag of(String key, Glyphs picture) {
            return new Tag(Component.translatable(key),
                    Language.getInstance().has(key + ".tooltip") ? Component.translatable(key + ".tooltip") : null, picture);
        }
    }

    Kind kind();

    Component label();

    Component description();

    /** The credit the heart beside the row's name shows, or null. */
    Component credit();

    /** A line under the row that says what its status stands for right now, or null (module notices). */
    default Component detail() {
        return null;
    }

    /** A picture of progress under a notice, in place of its detail line (module notices), or null. */
    default ModuleSettings.Readout readout() {
        return null;
    }

    /** Whether a notice's status is good news: a tick, in the good colour. */
    default boolean noticeGood() {
        return state() instanceof RowState.Ready;
    }

    int value();

    void set(int value);

    /** Whether dragging the slider changes nothing until it is let go. */
    default boolean isSetOnRelease() {
        return false;
    }

    /** What a {@code TEXT} row holds. */
    default String text() {
        return "";
    }

    default void setText(String text) {
    }

    /** A typed number as the row will keep it (rounded, held in range); only for {@code NUMBER} rows. */
    default int roundTyped(int typed) {
        return Math.clamp(typed, min(), max());
    }

    int min();

    int max();

    /** The step between neighbouring int values (1 for everything but whole-number sliders). */
    int step();

    List<Component> choices();

    Component format(int value);

    boolean changed();

    void reset();

    /** False for view controls that have no default to go back to. */
    boolean tracked();

    Cost cost();

    /** The tags after the row's name. */
    default List<Tag> tags() {
        return List.of();
    }

    /** Whether the row is a mirror of one whose home is another page. */
    default boolean isMirror() {
        return false;
    }

    /** The other pages that list the same setting. */
    default List<String> otherPages() {
        return List.of();
    }

    /**
     * Why a row is locked by another setting (such as "Layered clouds only", or "Needs Sunbeams"
     * when its main switch is off), or null. A locked row is left off its page (PageModel.onPage);
     * search shows it with this reason.
     */
    default Component lockedTag() {
        return null;
    }

    /** Whether {@link #lockedTag} is given, without making it: asked for every row as the list is checked each frame. */
    default boolean locked() {
        return lockedTag() != null;
    }

    /** Whether the row is left off its page because the mod it is for isn't installed; search finds it. */
    default boolean needsMissingMod() {
        return false;
    }

    RowState state();

    /** Whether the row's control can be used, as far as {@link #state} goes. */
    default boolean editable() {
        return state().editable();
    }

    /** The state of the choice that is picked, where it can be another than the row's. */
    default RowState choiceState() {
        return RowState.READY;
    }

    /** What the row's value comes to right now, where that is known. */
    default RowOutcome outcome() {
        return RowOutcome.AS_SET;
    }

    /**
     * Whether the row says why it is in its state and has the Retry button. Where another row
     * above already does so for the whole feature, it only greys out.
     */
    boolean explainsState();

    /** Whether the row matters right now; greyed out otherwise. */
    boolean active();

    boolean shown();

    /** Whether a choice can be picked (a choice with a feature of its own can be unavailable alone). */
    default boolean choiceEnabled(int index) {
        return true;
    }

    /** A small tag after a choice's name, such as "Experimental", or null. */
    default Component choiceTag(int index) {
        return null;
    }

    /** What the row stands for, so search and tests can find it. */
    String id();

    static RowValue of(Option<?> option) {
        return of(option, SettingsLayout.homeOf(option));
    }

    /** The option as this page lists it. */
    static RowValue of(Option<?> option, String page) {
        return new OptionValue(option, page);
    }

    static RowValue of(CustomRow row) {
        return new CustomValue(row);
    }

    /** A registered option. */
    final class OptionValue implements RowValue {
        private final Option<?> option;
        private final String page;

        OptionValue(Option<?> option, String page) {
            this.option = option;
            this.page = page;
        }

        public Option<?> option() {
            return option;
        }

        @Override
        public String id() {
            return option.id();
        }

        @Override
        public Kind kind() {
            if (!option.built()) {
                return Kind.NOTICE;
            }
            return switch (option) {
                case BoolOption ignored -> Kind.TOGGLE;
                case EnumOption<?> ignored -> Kind.CHOICE;
                case IntOption whole when whole.typed() -> Kind.NUMBER;
                case IntOption whole -> whole.valueCount() <= 3 ? Kind.CHOICE : Kind.SLIDER;
                case FloatOption ignored -> Kind.SLIDER;
                case TextOption ignored -> Kind.TEXT;
            };
        }

        @Override
        public int roundTyped(int typed) {
            return option instanceof IntOption whole ? whole.roundTyped(typed) : RowValue.super.roundTyped(typed);
        }

        @Override
        public Component detail() {
            return option.active() && option.built() ? option.detail() : null;
        }

        @Override
        public boolean isSetOnRelease() {
            return option.isSetOnRelease();
        }

        @Override
        public String text() {
            return option instanceof TextOption text ? text.get() : "";
        }

        @Override
        public void setText(String line) {
            if (option instanceof TextOption text) {
                text.set(line);
            }
        }

        @Override
        public Component label() {
            return Component.translatable(option.labelKey());
        }

        @Override
        public Component description() {
            Component description = Component.translatable(option.descriptionKey());
            List<String> others = otherPages();
            if (others.isEmpty()) {
                return description;
            }
            List<Component> names = new ArrayList<>();
            for (String other : others) {
                Pages.PageInfo info = Pages.find(other);
                names.add(Component.translatable(info == null ? other : info.labelKey()));
            }
            return description.copy().append("\n").append(
                    Component.translatable("litelights.also_on", ComponentUtils.formatList(names, Component.literal(", "))));
        }

        @Override
        public boolean isMirror() {
            return !SettingsLayout.homeOf(option).equals(page);
        }

        @Override
        public List<String> otherPages() {
            return SettingsLayout.pagesOf(option).stream().filter(other -> !other.equals(page)).toList();
        }

        @Override
        public Component credit() {
            return option.creditKey() == null ? null : Component.translatable(option.creditKey());
        }

        @Override
        public int value() {
            return switch (option) {
                case BoolOption toggle -> toggle.effective() ? 1 : 0;
                case EnumOption<?> choice -> choice.listedChoices().indexOf(choice.get());
                case IntOption whole -> whole.valueCount() <= 3 ? (whole.effective() - whole.min()) / whole.step() : whole.effective();
                case FloatOption decimal -> decimal.stepIndex(decimal.value());
                case TextOption ignored -> 0;
            };
        }

        @Override
        public void set(int value) {
            switch (option) {
                case BoolOption toggle -> toggle.set(value != 0);
                case EnumOption<?> choice -> setChoice(choice, value);
                case IntOption whole -> whole.set(whole.valueCount() <= 3 ? whole.min() + value * whole.step() : value);
                case FloatOption decimal -> decimal.set(decimal.valueAtStep(value));
                case TextOption ignored -> {
                }
            }
        }

        private static <E extends Enum<E>> void setChoice(EnumOption<E> option, int index) {
            List<E> listed = option.listedChoices();
            option.set(listed.get(Math.clamp(index, 0, listed.size() - 1)));
        }

        @Override
        public int min() {
            return option instanceof IntOption whole && whole.valueCount() > 3 ? whole.min() : 0;
        }

        @Override
        public int max() {
            return switch (option) {
                case BoolOption ignored -> 1;
                case EnumOption<?> choice -> choice.listedChoices().size() - 1;
                case IntOption whole -> whole.valueCount() <= 3 ? whole.valueCount() - 1 : whole.max();
                case FloatOption decimal -> decimal.stepCount();
                case TextOption ignored -> 0;
            };
        }

        @Override
        public int step() {
            return option instanceof IntOption whole && whole.valueCount() > 3 ? whole.step() : 1;
        }

        @Override
        public List<Component> choices() {
            List<Component> names = new ArrayList<>();
            if (option instanceof EnumOption<?> choice) {
                addChoiceNames(choice, names);
            } else if (option instanceof IntOption whole && whole.valueCount() <= 3) {
                for (int i = 0; i < whole.valueCount(); i++) {
                    names.add(ValueFormats.format(whole.format(), whole.min() + i * whole.step()));
                }
            }
            return names;
        }

        private static <E extends Enum<E>> void addChoiceNames(EnumOption<E> option, List<Component> names) {
            for (E choice : option.listedChoices()) {
                names.add(option.choiceLabel(choice));
            }
        }

        @Override
        public Component format(int value) {
            if (!option.built()) {
                return Component.translatable("litelights.not_built");
            }
            return switch (option) {
                case BoolOption ignored -> Component.translatable(value != 0 ? "options.on" : "options.off");
                case EnumOption<?> ignored -> choices().get(Math.clamp(value, 0, max()));
                case IntOption whole when whole.isNamed(value) -> whole.lowestLabel();
                case IntOption whole -> ValueFormats.format(whole.format(),
                        whole.valueCount() <= 3 ? whole.min() + value * whole.step() : value);
                case FloatOption decimal when value == 0 && decimal.lowestStep() != null ->
                        Component.translatable(decimal.lowestStep().labelKey());
                case FloatOption decimal -> ValueFormats.format(decimal.format(), decimal.valueAtStep(value));
                case TextOption text -> Component.literal(text.get());
            };
        }

        @Override
        public boolean changed() {
            return option.isChanged();
        }

        @Override
        public void reset() {
            option.reset();
        }

        @Override
        public boolean tracked() {
            return true;
        }

        @Override
        public Cost cost() {
            return option instanceof EnumOption<?> choice ? choice.currentCost() : option.cost();
        }

        @Override
        public List<Tag> tags() {
            List<Tag> tags = new ArrayList<>();
            if (option.tagKey() != null) {
                tags.add(Tag.of(option.tagKey(), Glyphs.FLASK));
            }
            for (RowNote note : RowNote.values()) {
                if (option.notes().contains(note)) {
                    tags.add(Tag.of(note.tagKey(), pictureOf(note)));
                }
            }
            return tags;
        }

        private static Glyphs pictureOf(RowNote note) {
            return switch (note) {
                case CHANGES_LOOK -> Glyphs.EYE;
                case CHANGES_SOUND, CHANGES_GAMEPLAY -> Glyphs.EXCLAMATION;
                case WAITS_FOR_TIMING -> Glyphs.CLOCK;
            };
        }

        /**
         * A row that does nothing because of another setting is locked off its page: one with a
         * locked tag of its own, as before, and since 1.3.7 any other whose condition reads other
         * settings (a main switch that is off, a choice it isn't for). The owner: "i would rather
         * them disappear". Its value is kept; search names what to change.
         */
        @Override
        public boolean locked() {
            return !option.active() && (option.lockedTagKey() != null || !option.dependencies().isEmpty());
        }

        @Override
        public Component lockedTag() {
            if (!locked()) {
                return null;
            }
            if (option.lockedTagKey() != null) {
                return Component.translatable(option.lockedTagKey());
            }
            // Up the row's chain of main switches, the highest that is off (or whose own condition
            // fails) is the one to change first; with none, the row's own condition.
            Component reason = null;
            for (BoolOption up = option.needs(); up != null; up = up.needs()) {
                if (!up.on()) {
                    reason = Component.translatable("litelights.tag.needs", Component.translatable(up.labelKey()));
                } else if (!up.conditionHolds()) {
                    reason = dependsOn(up);
                }
            }
            return reason != null ? reason : dependsOn(option);
        }

        private static Component dependsOn(Option<?> option) {
            List<Component> names = new ArrayList<>();
            for (Option<?> read : option.conditionReads()) {
                names.add(Component.translatable(read.labelKey()));
            }
            return Component.translatable("litelights.tag.depends", ComponentUtils.formatList(names, Component.literal(", ")));
        }

        @Override
        public boolean needsMissingMod() {
            return option.hiddenWithoutItsMod();
        }

        @Override
        public RowState state() {
            return option.state();
        }

        @Override
        public boolean editable() {
            return option.editable();
        }

        @Override
        public RowOutcome outcome() {
            return RowOutcome.of(option);
        }

        @Override
        public RowState choiceState() {
            return option instanceof EnumOption<?> choice ? pickedState(choice) : RowState.READY;
        }

        private static <E extends Enum<E>> RowState pickedState(EnumOption<E> option) {
            return option.choiceState(option.get());
        }

        @Override
        public boolean explainsState() {
            if (!option.built()) {
                return false;
            }
            if (option.feature().isLead(option) || !option.state().equals(option.feature().state())) {
                return true;
            }
            Option<?> lead = option.feature().options().getFirst();
            return !lead.built() || !lead.active() || !SettingsLayout.pagesOf(lead).contains(page);
        }

        @Override
        public boolean active() {
            return option.active();
        }

        @Override
        public boolean shown() {
            return option.shown();
        }

        @Override
        public boolean choiceEnabled(int index) {
            return !(option instanceof EnumOption<?> choice) || choiceReady(choice, index);
        }

        private static <E extends Enum<E>> boolean choiceReady(EnumOption<E> option, int index) {
            return option.choiceState(option.listedChoices().get(index)).editable();
        }

        @Override
        public Component choiceTag(int index) {
            if (option instanceof EnumOption<?> choice) {
                return tagFor(choice, index);
            }
            return null;
        }

        private static <E extends Enum<E>> Component tagFor(EnumOption<E> option, int index) {
            E choice = option.listedChoices().get(index);
            RowState state = option.choiceState(choice);
            if (state instanceof RowState.HandledBy handled) {
                return Component.translatable("litelights.state.handled_by", handled.modName());
            }
            if (state instanceof RowState.Unavailable unavailable) {
                return Component.translatableWithFallback(unavailable.reason(), unavailable.reason());
            }
            String key = option.tagKey(choice);
            return key == null ? null : Component.translatable(key);
        }
    }

    /** A module's custom row. */
    final class CustomValue implements RowValue {
        private final CustomRow row;

        CustomValue(CustomRow row) {
            this.row = row;
        }

        @Override
        public String id() {
            return "custom:" + row.label().getString();
        }

        @Override
        public Kind kind() {
            return switch (row.kind()) {
                case TOGGLE -> Kind.TOGGLE;
                case CHOICE -> Kind.CHOICE;
                case SLIDER -> Kind.SLIDER;
                case NOTICE -> Kind.NOTICE;
            };
        }

        @Override
        public Component label() {
            return row.label();
        }

        @Override
        public Component description() {
            return row.description();
        }

        @Override
        public Component credit() {
            return null;
        }

        @Override
        public Component detail() {
            return row.detail();
        }

        @Override
        public ModuleSettings.Readout readout() {
            return row.readout();
        }

        @Override
        public boolean noticeGood() {
            return row.state() instanceof RowState.Ready && row.good();
        }

        @Override
        public int value() {
            return row.value();
        }

        @Override
        public void set(int value) {
            row.set(value);
        }

        @Override
        public int min() {
            return row.min();
        }

        @Override
        public int max() {
            return row.max();
        }

        @Override
        public int step() {
            return row.step();
        }

        @Override
        public List<Component> choices() {
            return row.choices();
        }

        @Override
        public Component format(int value) {
            return row.format(value);
        }

        @Override
        public boolean changed() {
            return row.isChanged();
        }

        @Override
        public void reset() {
            row.reset();
        }

        @Override
        public boolean tracked() {
            return row.tracked();
        }

        @Override
        public Cost cost() {
            return row.cost();
        }

        @Override
        public List<Tag> tags() {
            return row.tagKey() == null ? List.of() : List.of(Tag.of(row.tagKey(), Glyphs.FLASK));
        }

        @Override
        public Component lockedTag() {
            return !active() && row.lockedTagKey() != null ? Component.translatable(row.lockedTagKey()) : null;
        }

        @Override
        public RowState state() {
            return row.state();
        }

        @Override
        public boolean explainsState() {
            return true;
        }

        @Override
        public boolean active() {
            return row.active();
        }

        @Override
        public boolean shown() {
            return row.shown();
        }
    }
}
