package com.thenathe.litelights.render.pipeline;

import com.thenathe.litelights.LiteLightsClient;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * The pipelines ({@link PipelineRecipe} lines) that worlds were drawn with, kept from session to session in the order they
 * were first needed. One that no world has needed for {@link #FORGET_AFTER} sessions is left out, such as those of a
 * feature that was switched off.
 *
 * <p>The first line of the file says which mods it is for. With others, or a file that can't be read, it starts empty.
 */
final class EarlyPipelineList {
    static final int FORGET_AFTER = 8;
    /** Far more than the game has. */
    private static final int MOST = 1000;

    private final Path file;
    private final String madeFor;
    /** To how many sessions ago each was needed, 0 for this one. */
    private final Map<String, Integer> sessionsAgo = new LinkedHashMap<>();
    private boolean changed;

    EarlyPipelineList(Path file, String madeFor) {
        this.file = file;
        this.madeFor = madeFor;
        try {
            List<String> lines = Files.exists(file) ? Files.readAllLines(file) : List.of();
            if (!lines.isEmpty() && lines.getFirst().equals(madeFor)) {
                lines.stream().skip(1).limit(MOST).forEach(this::readLine);
            }
        } catch (IOException | UncheckedIOException problem) {
            LiteLightsClient.LOG.warn("Couldn't read which pipelines earlier worlds were drawn with", problem);
        }
    }

    private void readLine(String line) {
        int space = line.indexOf(' ');
        try {
            sessionsAgo.put(line.substring(space + 1), Integer.parseInt(line.substring(0, Math.max(space, 0))) + 1);
        } catch (NumberFormatException damaged) {
            // Left out: it is noted again when it is needed.
        }
    }

    List<String> lines() {
        return List.copyOf(sessionsAgo.keySet());
    }

    void needed(String line) {
        Integer before = sessionsAgo.put(line, 0);
        changed |= before == null || before > 0;
    }

    /** After a session in a world. */
    void save() {
        if (!changed) {
            return;
        }
        changed = false;
        List<String> lines = new ArrayList<>(List.of(madeFor));
        sessionsAgo.forEach((line, sessions) -> {
            if (sessions < FORGET_AFTER && lines.size() <= MOST) {
                lines.add(sessions + " " + line);
            }
        });
        try {
            Files.createDirectories(file.getParent());
            Files.write(file, lines);
        } catch (IOException problem) {
            LiteLightsClient.LOG.warn("Couldn't write down which pipelines the world was drawn with", problem);
        }
    }
}
