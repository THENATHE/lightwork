package com.thenathe.lightwork.engine.server.saves;

import com.thenathe.lightwork.engine.core.CheckMode;
import com.thenathe.lightwork.engine.core.Counter;
import com.thenathe.lightwork.engine.server.ServerRows;
import java.io.IOException;
import java.nio.file.Path;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Deque;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.TimeUnit;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerLifecycleEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import org.jspecify.annotations.Nullable;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * Writes what the game wants to save about players on a thread of its own, in the order the game saved it. What keeps the
 * data safe:
 *
 * <ul>
 * <li>A save is a copy of the bytes, made on the server's thread, so nothing can change it later.</li>
 * <li>No file is ever written over. The new contents go to another file, are forced to the disk, and then take its place.</li>
 * <li>There is one save of a file waiting at most. The next one waits for it, as every save does without this.</li>
 * <li>Whoever reads such a file waits for it first ({@link #await}), and so does a server that stops or was told to save
 * everything ({@link #finish}). Should the game end in another way, a shutdown hook does.</li>
 * <li>A save that fails is tried again on the server's thread, and logged.</li>
 * </ul>
 */
public final class PlayerFiles {
    private static final Logger LOGGER = LoggerFactory.getLogger("Lightwork engine");
    private static final Counter WRITTEN = Counter.of("server.player_saves.written");
    private static final Counter UNCHANGED = Counter.of("server.player_saves.unchanged");
    /** Files that someone had to wait for. */
    private static final Counter WAITED_FOR = Counter.of("server.player_saves.waited_for");
    private static final Counter FAILED = Counter.of("server.player_saves.failed");
    private static final long LONGEST_WAIT_AT_EXIT = TimeUnit.SECONDS.toNanos(30);

    static final PlayerFiles INSTANCE = new PlayerFiles();

    /** In the order of the saves. The first one stays here while it is being written. */
    private final Deque<FileSave> waiting = new ArrayDeque<>();
    /** Saves that failed, for the server's thread to try again. */
    private final List<FileSave> failed = new ArrayList<>();
    /** What was written last, to notice a save that changes nothing. Only used by whoever writes, which is one thread at a time. */
    private final Map<Path, FileSave.Written> written = new HashMap<>();
    private @Nullable Thread writer;
    private boolean hasHook;

    PlayerFiles() {
    }

    /** Hands over a save. Waits if the last one of the same file is not written yet. */
    static void save(FileSave save) {
        INSTANCE.add(save);
    }

    /** Until everything that was saved to this file is in it. */
    public static void await(Path file) {
        INSTANCE.awaitFile(key(file));
    }

    /** Until everything is written. */
    public static void finish() {
        INSTANCE.awaitAll();
    }

    public static void register() {
        ServerTickEvents.END_SERVER_TICK.register(server -> INSTANCE.retryFailed());
        ServerLifecycleEvents.SERVER_STOPPED.register(server -> {
            finish();
            INSTANCE.forgetWritten();
        });
    }

    static Path key(Path file) {
        return file.toAbsolutePath().normalize();
    }

    void add(FileSave save) {
        awaitFile(save.file());
        synchronized (this) {
            waiting.addLast(save);
            if (!hasHook) {
                hasHook = true;
                Runtime.getRuntime().addShutdownHook(new Thread(this::awaitAtExit, "Player saves at exit"));
            }
            if (writer == null) {
                writer = new Thread(this::writeAll, "Player saves");
                writer.start();
            }
            notifyAll();
        }
    }

    void awaitFile(Path file) {
        boolean hasFailed;
        synchronized (this) {
            if (waiting.isEmpty() && failed.isEmpty()) {
                return;
            }
            if (isWaiting(file)) {
                WAITED_FOR.add();
                waitWhile(() -> isWaiting(file));
            }
            hasFailed = failed.stream().anyMatch(save -> save.file().equals(file));
        }
        if (hasFailed) {
            retryFailed();
        }
    }

    void awaitAll() {
        synchronized (this) {
            if (!waiting.isEmpty()) {
                WAITED_FOR.add(waiting.size());
                waitWhile(() -> !waiting.isEmpty());
            }
        }
        retryFailed();
    }

    private boolean isWaiting(Path file) {
        for (FileSave save : waiting) {
            if (save.file().equals(file)) {
                return true;
            }
        }
        return false;
    }

    private interface Condition {
        boolean holds();
    }

    /** Never gives up because of an interrupt, as the data matters more. The thread is still interrupted afterwards. */
    private void waitWhile(Condition condition) {
        boolean wasInterrupted = false;
        while (condition.holds()) {
            try {
                wait();
            } catch (InterruptedException interruption) {
                wasInterrupted = true;
            }
        }
        if (wasInterrupted) {
            Thread.currentThread().interrupt();
        }
    }

    /** The writer ends once there is nothing left, so a game that has closed its world has no thread more. */
    private void writeAll() {
        while (true) {
            FileSave save;
            synchronized (this) {
                save = waiting.peekFirst();
                if (save == null) {
                    writer = null;
                    return;
                }
            }
            boolean isWritten = false;
            try {
                write(save);
                isWritten = true;
            } catch (Throwable problem) {
                // also an error such as too little memory, as everybody would wait forever for a writer that is gone
                LOGGER.error("Couldn't save {} in the background, trying again on the server's thread", save.file(), problem);
                FAILED.add();
            } finally {
                synchronized (this) {
                    if (!isWritten) {
                        failed.add(save);
                    }
                    waiting.pollFirst();
                    notifyAll();
                }
            }
        }
    }

    private void write(FileSave save) throws IOException {
        synchronized (written) {
            FileSave.Written last = written.get(save.file());
            if (last != null && save.wouldChangeNothing(last)) {
                UNCHANGED.add();
                return;
            }
            FileSave.Written replaced = last != null && last.isStillIn(save.file()) ? last : null;
            // from here on, nothing is known about the file until it is whole again
            written.remove(save.file());
            save.write();
            WRITTEN.add();
            if (CheckMode.isOn()) {
                compare(save);
            }
            written.put(save.file(), save.describe(replaced));
        }
    }

    /** Reads the file back. One that is different counts as a save that failed. */
    private static void compare(FileSave save) throws IOException {
        byte[] inFile = save.readBack();
        CheckMode.compare(ServerRows.PLAYER_SAVES, "what is in " + save.file().getFileName(), inFile, save::contents, Arrays::equals);
        if (!Arrays.equals(inFile, save.contents())) {
            throw new IOException("the file has something else in it than was saved");
        }
    }

    void retryFailed() {
        List<FileSave> again;
        synchronized (this) {
            if (failed.isEmpty()) {
                return;
            }
            again = List.copyOf(failed);
            failed.clear();
        }
        for (FileSave save : again) {
            try {
                write(save);
                LOGGER.info("Saved {} after all", save.file());
            } catch (IOException | RuntimeException problem) {
                // the game itself also goes on after this, with the file as it was
                LOGGER.error("Couldn't save {}. What it has is from the last save that worked", save.file(), problem);
            }
        }
    }

    private void awaitAtExit() {
        long end = System.nanoTime() + LONGEST_WAIT_AT_EXIT;
        synchronized (this) {
            while (!waiting.isEmpty() && System.nanoTime() < end) {
                try {
                    TimeUnit.NANOSECONDS.timedWait(this, end - System.nanoTime());
                } catch (InterruptedException interruption) {
                    return;
                }
            }
        }
        retryFailed();
    }

    /** For a new world, in which the same file may have been put back from a backup in the meantime. */
    void forgetWritten() {
        synchronized (written) {
            written.clear();
        }
    }
}
