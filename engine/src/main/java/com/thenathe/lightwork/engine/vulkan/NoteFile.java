package com.thenathe.lightwork.engine.vulkan;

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

/** A small file one start of the game leaves for the next. Without it everything goes on as if there had been no start before. */
final class NoteFile<T> {
    private static final Logger LOGGER = LoggerFactory.getLogger("Lightwork engine");

    private final Path file;
    private final Class<T> type;

    NoteFile(Path file, Class<T> type) {
        this.file = file;
        this.type = type;
    }

    @Nullable T read() {
        try {
            return Files.exists(file) ? new Gson().fromJson(Files.readString(file), type) : null;
        } catch (IOException | JsonParseException problem) {
            LOGGER.warn("Could not read {}, going on without it", file, problem);
            return null;
        }
    }

    /** On the disk when this returns, as the whole computer can go down with the graphics driver. */
    void write(T note) {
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

    void remove() {
        try {
            Files.deleteIfExists(file);
        } catch (IOException problem) {
            LOGGER.warn("Could not remove {}, so the next start may think that this one failed", file, problem);
        }
    }
}
