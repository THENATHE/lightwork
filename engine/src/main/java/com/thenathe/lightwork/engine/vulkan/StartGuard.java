package com.thenathe.lightwork.engine.vulkan;

import java.nio.file.Path;
import org.jspecify.annotations.Nullable;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * Keeps features of the graphics card that every start asks for from locking anybody out of the game. A driver that crashes
 * over them takes the game with it, and nothing can catch that. So a note is written before the device is made with them, and
 * removed once the first frames were shown. A start that finds the note knows that the last one didn't get that far:
 *
 * <ol>
 *   <li>It leaves the features out, so the game starts, and the start after it tries once more.</li>
 *   <li>If that one fails too, they stay out until the player asks for them with {@link #tryAgain}, or has another graphics
 *       card or driver. A driver that always crashes costs two starts and no more.</li>
 * </ol>
 *
 * <p>The game can also be closed or stopped by something else in these moments, which can't be told apart. It then costs one
 * start without the features.
 */
public final class StartGuard {
    public enum State {
        /** They were asked for. */
        TRIED,
        /** Left out this time, after a start that didn't get to its first frames. */
        LEFT_OUT_ONCE,
        /** Left out until the player asks for them, after two such starts. */
        GIVEN_UP,
        /** Left out this time, and the next start tries as the player asked for it. */
        ASKED_AGAIN
    }

    private record Note(String device, int failedStarts, boolean isStarting) {
    }

    private static final Logger LOGGER = LoggerFactory.getLogger("Lightwork engine");
    private static final int MOST_FAILED_STARTS = 2;

    private final String user;
    private final NoteFile<Note> file;
    private @Nullable State state;

    /** {@code user} is what needs the features, for the log. */
    public StartGuard(String user, Path file) {
        this.user = user;
        this.file = new NoteFile<>(file, Note.class);
    }

    /**
     * Whether to ask for the features, on a device that has them. Called right before it is made. {@code device} names the
     * graphics card and its driver, as another one is no worse for what this one did.
     */
    public synchronized boolean mayStart(String device) {
        if (state == null) {
            state = decide(device);
        }
        return state == State.TRIED;
    }

    private State decide(String device) {
        Note note = file.read();
        int failedStarts = note != null && device.equals(note.device) ? note.failedStarts : 0;
        boolean hasJustFailed = note != null && device.equals(note.device) && note.isStarting;
        if (hasJustFailed) {
            failedStarts++;
            file.write(new Note(device, failedStarts, false));
        }

        if (failedStarts >= MOST_FAILED_STARTS) {
            LOGGER.warn("Off in this session: {}. Two starts of the game with it ended before the first picture. "
                    + "It stays off until you choose Retry in the settings or change the graphics driver", user);
            return State.GIVEN_UP;
        }
        if (hasJustFailed) {
            LOGGER.warn("Off in this session: {}. The last start of the game with it ended before the first picture. The next start tries again", user);
            return State.LEFT_OUT_ONCE;
        }
        file.write(new Note(device, failedStarts, true));
        return State.TRIED;
    }

    /** Once the first frames were shown. */
    public synchronized void started() {
        if (state == State.TRIED) {
            file.remove();
        }
    }

    /** Has the next start ask for them again, whatever happened before. */
    public synchronized void tryAgain() {
        if (state == State.GIVEN_UP || state == State.LEFT_OUT_ONCE) {
            state = State.ASKED_AGAIN;
            file.remove();
        }
    }

    /** Null as long as nobody asked {@link #mayStart}, which is so where the device doesn't have the features. */
    public synchronized @Nullable State state() {
        return state;
    }
}
