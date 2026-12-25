package com.thenathe.litelights.gui;

import com.thenathe.litelights.config.RowOutcome;
import net.minecraft.client.gui.Font;
import net.minecraft.network.chat.Component;

/** How a row's value reads with what it comes to: "Automatic: on", "On: not working". */
public record ShownValue(Component full, Component brief, RowOutcome outcome) {
    private static final String KEY = "litelights.outcome.";

    public static ShownValue of(RowValue row) {
        RowOutcome outcome = row.outcome();
        // the game's own On is in capitals, which is too loud in a sentence
        boolean isSwitchOn = outcome != RowOutcome.AS_SET && row.kind() == RowValue.Kind.TOGGLE && row.value() != 0;
        Component value = isSwitchOn ? Component.translatable(KEY + "on") : row.format(row.value());
        ShownValue shown = of(value, outcome);
        // a choice with names of its own rather says which one it is at, and its colour and the line under it the rest
        boolean isNamed = row.kind() == RowValue.Kind.CHOICE && row instanceof RowValue.OptionValue option && !option.option().hasAutomatic();
        return isNamed ? new ShownValue(shown.full(), value, outcome) : shown;
    }

    public static ShownValue of(Component value, RowOutcome outcome) {
        String words = switch (outcome) {
            case AS_SET -> null;
            case RUNNING -> "running";
            case LEFT_OFF, CANNOT_RUN -> "left_off";
            case NOT_WORKING, FAILED -> "not_working";
            case PARTLY -> "partly";
            case ON_AFTER_RESTART -> "on_after_restart";
            case OFF_AFTER_RESTART -> "off_after_restart";
        };
        return words == null ? new ShownValue(value, value, outcome)
                : new ShownValue(Component.translatable(KEY + words, value), Component.translatable(KEY + words + ".brief"), outcome);
    }

    public Component thatFits(Font font, int room) {
        return font.width(full) <= room ? full : brief;
    }

    public boolean hasTick() {
        return outcome == RowOutcome.RUNNING;
    }

    /** The colour of the words, or {@code usual} where they say nothing that needs one. */
    public int colour(int usual) {
        return switch (outcome) {
            case AS_SET, LEFT_OFF -> usual;
            case RUNNING -> Theme.GOOD;
            case CANNOT_RUN, NOT_WORKING, PARTLY, ON_AFTER_RESTART, OFF_AFTER_RESTART -> Theme.NOTICE;
            case FAILED -> Theme.ERROR;
        };
    }
}
