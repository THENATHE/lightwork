package com.thenathe.headroom.vulkan;

import com.google.gson.Gson;
import com.google.gson.JsonParseException;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.nio.file.StandardOpenOption;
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

    private static final Logger LOGGER = LoggerFactory.getLogger("Headroom");
    private static final int MOST_FAILED_STARTS = 2;

    private final String user;
    private final Path file;
    private @Nullable State state;

    /** {@code user} is what needs the features, for the log. */
    public StartGuard(String user, Path file) {
        this.user = user;
        this.file = file;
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
        Note note = read();
        int failedStarts = note != null && device.equals(note.device) ? note.failedStarts : 0;
        boolean hasJustFailed = note != null && device.equals(note.device) && note.isStarting;
        if (hasJustFailed) {
            failedStarts++;
            write(new Note(device, failedStarts, false));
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
        write(new Note(device, failedStarts, true));
        return State.TRIED;
    }

    /** Once the first frames were shown. */
    public synchronized void started() {
        if (state == State.TRIED) {
            remove();
        }
    }

    /** Has the next start ask for them again, whatever happened before. */
    public synchronized void tryAgain() {
        if (state == State.GIVEN_UP || state == State.LEFT_OUT_ONCE) {
            state = State.ASKED_AGAIN;
            remove();
        }
    }

    /** Null as long as nobody asked {@link #mayStart}, which is so where the device doesn't have the features. */
    public synchronized @Nullable State state() {
        return state;
    }

    private @Nullable Note read() {
        try {
            Note note = Files.exists(file) ? new Gson().fromJson(Files.readString(file), Note.class) : null;
            return note == null || note.device == null ? null : note;
        } catch (IOException | JsonParseException problem) {
            LOGGER.warn("Could not read {}, going on without it", file, problem);
            return null;
        }
    }

    /** On the disk when this returns, as the whole computer can go down with the driver. */
    private void write(Note note) {
        Path fresh = file.resolveSibling(file.getFileName() + ".tmp");
        try {
            Files.createDirectories(file.getParent());
            Files.writeString(fresh, new Gson().toJson(note), StandardOpenOption.CREATE, StandardOpenOption.TRUNCATE_EXISTING,
                    StandardOpenOption.WRITE, StandardOpenOption.SYNC);
            Files.move(fresh, file, StandardCopyOption.REPLACE_EXISTING, StandardCopyOption.ATOMIC_MOVE);
        } catch (IOException problem) {
            // with a folder that can't be written to there is no protection, but everything else works
            LOGGER.warn("Could not write {}", file, problem);
        }
    }

    private void remove() {
        try {
            Files.deleteIfExists(file);
        } catch (IOException problem) {
            LOGGER.warn("Could not remove {}, so the next start may leave out {}", file, user, problem);
        }
    }
}
