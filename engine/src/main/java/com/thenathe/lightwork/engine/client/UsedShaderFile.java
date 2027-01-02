package com.thenathe.lightwork.engine.client;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Set;
import java.util.stream.Stream;
import org.jspecify.annotations.Nullable;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/** The list {@link UsedShaders} keeps between sessions. The first line is the version of the game, then comes a shader on each. */
final class UsedShaderFile {
    private static final Logger LOGGER = LoggerFactory.getLogger("Lightwork engine");

    private UsedShaderFile() {
    }

    /** Null if there is no list for this version. */
    static @Nullable Set<String> read(Path file, String version) {
        try {
            List<String> lines = Files.exists(file) ? Files.readAllLines(file) : List.of();
            return lines.isEmpty() || !lines.getFirst().equals(version) ? null : Set.copyOf(lines.subList(1, lines.size()));
        } catch (IOException problem) {
            LOGGER.warn("Couldn't read which shaders were used", problem);
            return null;
        }
    }

    static void write(Path file, String version, Set<String> pipelines) {
        try {
            Files.createDirectories(file.getParent());
            Files.write(file, Stream.concat(Stream.of(version), pipelines.stream().sorted()).toList());
        } catch (IOException problem) {
            LOGGER.warn("Couldn't write down which shaders were used", problem);
        }
    }
}
