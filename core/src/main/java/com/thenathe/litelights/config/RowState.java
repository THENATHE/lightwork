package com.thenathe.litelights.config;

import org.jspecify.annotations.Nullable;

/**
 * What a feature's rows show besides their value. Feature owners set it through {@link Feature};
 * the settings screen reads it every frame, so a change shows at once.
 *
 * <p>Reasons are plain text or translation keys: the screen shows the translation when one
 * exists, otherwise the text as written.
 */
public sealed interface RowState {
    /** The feature works; the row is a normal setting. */
    record Ready() implements RowState {
    }

    /**
     * Turned off for a reason the player can't change from here, such as another mod doing the
     * same job ("Big Water is installed") or a graphics API that can't run it.
     */
    record Unavailable(String reason) implements RowState {
    }

    /**
     * Another mod draws this, so LiteLights steps aside. The row is greyed out with
     * "Handled by {@code modName}".
     */
    record HandledBy(String modName) implements RowState {
    }

    /**
     * The feature hit an error. The row shows the reason and a Retry button that runs {@code retry}, or
     * keeps its control where there is nothing to try again before the next start.
     */
    record Failed(String reason, @Nullable Runnable retry) implements RowState {
    }

    /** On, but some of it is done the usual way. */
    record Partly(String reason) implements RowState {
    }

    /** What the row is set to has no effect until the player changes something else, which the reason names. */
    record NotWorking(String reason) implements RowState {
    }

    /** Automatic keeps it off here, such as while no gain has been measured. */
    record LeftOff(String reason) implements RowState {
    }

    /**
     * Another setting decides the value (Torch shadows, always on with Ray Traced). The control shows
     * {@link Option#effective()} and can't be moved; {@code tagKey} says why.
     */
    record Forced(String tagKey) implements RowState {
    }

    /**
     * The setting only counts from the next start of the game. {@code willBeOn} says what it comes to then,
     * for a row that shows that in place of its value; otherwise {@code text} is on the line under it.
     */
    record RestartNeeded(String text, @Nullable Boolean willBeOn) implements RowState {
        public RestartNeeded(String text) {
            this(text, null);
        }
    }

    /** The setting only counts once the player has left the world or server and joined again. */
    record RejoinNeeded(String text) implements RowState {
        public RejoinNeeded() {
            this("litelights.state.rejoin");
        }
    }

    /** What the setting changes is loaded again as soon as the settings are closed. */
    record ReloadsOnClose(String text) implements RowState {
        public ReloadsOnClose() {
            this("litelights.state.reload");
        }
    }

    RowState READY = new Ready();
    /** Registered ahead of its feature. */
    RowState NOT_BUILT = new Unavailable("litelights.unavailable.not_built");

    /** Whether the row's control can be used. */
    default boolean editable() {
        return !(this instanceof Unavailable || this instanceof HandledBy || this instanceof Forced);
    }
}
