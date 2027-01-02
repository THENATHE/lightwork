package com.thenathe.litelights.render.pipeline;

import com.thenathe.litelights.LiteLightsClient;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.CompletableFuture;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import net.minecraft.util.Util;

/**
 * The pipelines ({@link PipelineRecipe} lines) that worlds were drawn with, kept from session to session in the order they
 * were first needed. One that no world has needed for {@link #FORGET_AFTER} sessions is left out, such as those of a
 * feature that was switched off.
 *
 * <p>Each has a hash of what its shaders said ({@link ShaderTexts}), and is only of use while they still say the same: what
 * is compiled is then what worked before, and not an old description with a new shader. So the list outlives updates. The
 * first line of the file says which mods it is for, as what only others needed is soon forgotten. A line that can't be read
 * counts as none.
 */
final class EarlyPipelineList {
    static final int FORGET_AFTER = 8;
    /** How many sessions the pipelines of other mods get to prove that they are needed with these. */
    static final int SESSIONS_WITH_OTHERS = 2;
    /** Far more than the game has. */
    private static final int MOST = 1000;
    private static final Pattern LINE = Pattern.compile("(\\d{1,6}) ([0-9a-f]+) (\\{.*)");

    private final Path file;
    private final String madeFor;
    private final Map<String, Entry> entries = new LinkedHashMap<>();
    private boolean changed;
    /** The last write, which the next one comes after. */
    private CompletableFuture<Void> writing = CompletableFuture.completedFuture(null);

    /**
     * @param sessionsAgo when it was needed, 0 for this session
     * @param shaders the hash of what its shaders said then
     */
    record Entry(int sessionsAgo, String shaders) {
    }

    EarlyPipelineList(Path file, String madeFor) {
        this.file = file;
        this.madeFor = madeFor;
        try {
            List<String> lines = Files.exists(file) ? Files.readAllLines(file) : List.of();
            if (!lines.isEmpty()) {
                boolean isOfOthers = !lines.getFirst().equals(madeFor);
                lines.stream().skip(1).limit(MOST).forEach(line -> readLine(line, isOfOthers));
            }
        } catch (IOException | UncheckedIOException problem) {
            LiteLightsClient.LOG.warn("Couldn't read which pipelines earlier worlds were drawn with", problem);
        }
    }

    private void readLine(String line, boolean isOfOthers) {
        Matcher parts = LINE.matcher(line);
        // Left out if it is damaged: it is noted again when it is needed.
        if (parts.matches()) {
            int sessionsAgo = Integer.parseInt(parts.group(1)) + 1;
            int leastAge = isOfOthers ? FORGET_AFTER - SESSIONS_WITH_OTHERS + 1 : 0;
            entries.put(parts.group(3), new Entry(Math.max(sessionsAgo, leastAge), parts.group(2)));
        }
    }

    /** By the line of the pipeline. */
    Map<String, Entry> entries() {
        return Collections.unmodifiableMap(entries);
    }

    void needed(String line, String shaders) {
        Entry before = entries.put(line, new Entry(0, shaders));
        changed |= before == null || before.sessionsAgo > 0 || !before.shaders.equals(shaders);
    }

    /** What was needed so far, written before this returns. */
    void save() {
        saveMeanwhile();
        writing.join();
    }

    /** The same while a world is still there, as not every session ends well. No frame waits for the disk then. */
    void saveMeanwhile() {
        if (!changed) {
            return;
        }
        changed = false;
        List<String> lines = new ArrayList<>(List.of(madeFor));
        entries.forEach((line, entry) -> {
            if (entry.sessionsAgo < FORGET_AFTER && lines.size() <= MOST) {
                lines.add(entry.sessionsAgo + " " + entry.shaders + " " + line);
            }
        });
        writing = writing.thenRunAsync(() -> write(lines), Util.ioPool());
    }

    private void write(List<String> lines) {
        try {
            Files.createDirectories(file.getParent());
            Path unfinished = file.resolveSibling(file.getFileName() + ".new");
            Files.write(unfinished, lines);
            Files.move(unfinished, file, StandardCopyOption.REPLACE_EXISTING, StandardCopyOption.ATOMIC_MOVE);
        } catch (IOException problem) {
            LiteLightsClient.LOG.warn("Couldn't write down which pipelines the world was drawn with", problem);
        }
    }
}
