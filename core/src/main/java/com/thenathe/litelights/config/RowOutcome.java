package com.thenathe.litelights.config;

/**
 * What a setting comes to right now, as against what it is set to: whether Automatic runs it, and whether
 * something that is on works. Only for rows whose owner knows ({@link RowState}).
 */
public enum RowOutcome {
    /** Nothing to add to the value. */
    AS_SET,
    /** Automatic has it on. */
    RUNNING,
    /** Automatic leaves it off, to another mod or because it isn't worth it here. */
    LEFT_OFF,
    /** Automatic has it off because it can't run here. */
    CANNOT_RUN,
    /** Set to be on, but something keeps it from working. */
    NOT_WORKING,
    /** Set to be on, but it went wrong. */
    FAILED,
    PARTLY,
    ON_AFTER_RESTART,
    OFF_AFTER_RESTART;

    enum Wish { AUTOMATIC, ON, OFF }

    /** Whether the player asked for something they don't get. A closed section with such a row is marked. */
    public boolean isTrouble() {
        return this == NOT_WORKING || this == FAILED;
    }

    public static RowOutcome of(Option<?> option) {
        if (!option.built() || !option.active() || !option.shown()) {
            return AS_SET;
        }
        return of(wishOf(option), option.isOutside(), option.state());
    }

    static Wish wishOf(Option<?> option) {
        return switch (option) {
            case BoolOption toggle -> toggle.on() ? Wish.ON : Wish.OFF;
            case EnumOption<?> choice -> switch (choice.get().name()) {
                case "AUTOMATIC" -> Wish.AUTOMATIC;
                case "OFF", "NONE" -> Wish.OFF;
                default -> Wish.ON;
            };
            case IntOption ignored -> Wish.ON;
            case FloatOption ignored -> Wish.ON;
            case TextOption ignored -> Wish.ON;
        };
    }

    /** @param isWatched whether the owner of the setting reports how each of its rows does, and not only of those with Automatic */
    static RowOutcome of(Wish wish, boolean isWatched, RowState state) {
        if (state instanceof RowState.RestartNeeded restart && restart.willBeOn() != null) {
            return restart.willBeOn() ? ON_AFTER_RESTART : OFF_AFTER_RESTART;
        }
        if (wish == Wish.OFF) {
            return AS_SET;
        }
        boolean isAutomatic = wish == Wish.AUTOMATIC;
        return switch (state) {
            case RowState.Failed ignored -> FAILED;
            case RowState.NotWorking ignored -> NOT_WORKING;
            case RowState.Partly ignored -> PARTLY;
            case RowState.HandledBy ignored -> isAutomatic ? LEFT_OFF : AS_SET;
            case RowState.LeftOff ignored -> isAutomatic ? LEFT_OFF : AS_SET;
            case RowState.Unavailable ignored when isAutomatic -> CANNOT_RUN;
            case RowState.Unavailable ignored -> isWatched ? NOT_WORKING : AS_SET;
            case RowState.RestartNeeded ignored -> AS_SET;
            case RowState.RejoinNeeded ignored -> AS_SET;
            case RowState.ReloadsOnClose ignored -> AS_SET;
            case RowState.Forced ignored -> AS_SET;
            case RowState.Ready ignored -> isAutomatic ? RUNNING : AS_SET;
        };
    }
}
