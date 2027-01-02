package com.thenathe.lightwork.engine.vulkan;

import java.nio.file.Path;
import java.util.List;
import org.jspecify.annotations.Nullable;

/**
 * Notes how far a start of the game got, for the next one. The note is written before the graphics device is made, says from
 * the first frames on that the game is loading, and is removed once it has loaded. A start that finds the note knows that the
 * last one died on the way, and is a safe one: without what Lightwork asks of the graphics card.
 *
 * <p>Safe starts go on until the player asks for a normal one, or Lightwork is updated. Without that, a driver that always
 * crashes would cost every second start.
 *
 * <p>A start that died before its first frames with features that have a {@link StartGuard} of their own is left to that one,
 * which leaves out only them.
 */
public final class StartWatch {
    /** Where a start was when it was last heard of. */
    public enum Stage {
        /** From the making of the graphics device to the first frames. */
        DEVICE,
        /** To the title screen, with the building of most shaders. */
        LOADING
    }

    enum Plan {
        NORMAL,
        /** Safe, and the player hasn't said yet what should happen after it. */
        SAFE,
        /** Safe, as the player wants it. */
        STAY_SAFE
    }

    /**
     * What the file holds. {@code plan} is what this start is while {@code isStarting}, and what the next one should be after
     * that. {@code asked} are the features the device was made with, and {@code isGuarded} says that one of them has a guard.
     */
    private record Note(String version, Plan plan, int failedStarts, boolean isStarting, @Nullable Stage stage, @Nullable String device,
                        List<String> asked, boolean isGuarded) {
    }

    private final NoteFile<Note> file;
    private final String version;
    private final Plan plan;
    private final int failedStarts;
    private final @Nullable Stage failedStage;
    private final @Nullable String failedDevice;
    private final boolean hasJustFailed;

    /** The note of this start while it is on its way. */
    private @Nullable Note current;
    private Plan next;

    /** Reads the note of the last start and decides what this one is. {@code version} is that of Lightwork. */
    public StartWatch(Path path, String version) {
        this.file = new NoteFile<>(path, Note.class);
        this.version = version;
        Note last = file.read();
        if (last == null || last.plan == null || !version.equals(last.version)) {
            // an update may have mended it
            plan = Plan.NORMAL;
            failedStarts = 0;
            failedStage = null;
            failedDevice = null;
            hasJustFailed = false;
        } else {
            hasJustFailed = last.isStarting;
            failedStarts = last.failedStarts + (hasJustFailed ? 1 : 0);
            failedStage = last.stage;
            failedDevice = last.device;
            boolean isForGuard = last.isGuarded && last.stage == Stage.DEVICE;
            plan = hasJustFailed && last.plan == Plan.NORMAL && !isForGuard ? Plan.SAFE : last.plan;
        }
        next = plan;
    }

    public boolean isSafe() {
        return plan != Plan.NORMAL;
    }

    /** Whether to ask what the next start should be. */
    public synchronized boolean isUndecided() {
        return next == Plan.SAFE;
    }

    /** Whether the last start died, rather than one before it. */
    public boolean hasJustFailed() {
        return hasJustFailed;
    }

    /** How many starts have died since the last that went well. */
    public int failedStarts() {
        return failedStarts;
    }

    /** How far the last one that died got, or null if none did. */
    public @Nullable Stage failedStage() {
        return failedStage;
    }

    /** The graphics card and driver of the last one that died, or null if none did. */
    public @Nullable String failedDevice() {
        return failedDevice;
    }

    /** Right before the graphics device is made. */
    public synchronized void deviceStarting(String device, List<String> asked, boolean isGuarded) {
        current = new Note(version, plan, failedStarts, true, Stage.DEVICE, device, List.copyOf(asked), isGuarded);
        file.write(current);
    }

    /** Once the first frames were shown. */
    public synchronized void firstFramesShown() {
        if (current != null) {
            current = new Note(version, plan, failedStarts, true, Stage.LOADING, current.device, current.asked, current.isGuarded);
            file.write(current);
        }
    }

    /** Once the game has loaded. */
    public synchronized void loaded() {
        if (current == null) {
            return;
        }
        current = null;
        if (next == Plan.NORMAL) {
            file.remove();
        } else {
            writeNext();
        }
    }

    /**
     * The game was closed in the usual way, or doesn't use the device after all. If that was on the way, this start says
     * nothing about the next one.
     */
    public synchronized void gaveUp() {
        if (current == null) {
            return;
        }
        current = null;
        if (next == Plan.NORMAL && failedStarts == 0) {
            file.remove();
        } else {
            writeNext();
        }
    }

    /** The next start is a normal one. If it dies, the one after it is safe again. */
    public synchronized void startNormallyNext() {
        next = Plan.NORMAL;
        writeNext();
    }

    /** The next starts are safe too, without asking again. */
    public synchronized void staySafe() {
        next = Plan.STAY_SAFE;
        writeNext();
    }

    /** Whether the player has asked for a normal start in this safe one. */
    public synchronized boolean startsNormallyNext() {
        return next == Plan.NORMAL;
    }

    private void writeNext() {
        file.write(new Note(version, next, failedStarts, false, failedStage, failedDevice, List.of(), false));
    }
}
