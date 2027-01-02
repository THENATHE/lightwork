package com.thenathe.lightwork.engine.network.client;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;
import org.jspecify.annotations.Nullable;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * Which downloaded resource packs were read through and found to be what their server asked for. A pack counts as checked
 * for as long as its size and the time of its last change are the same, and is read through again otherwise.
 *
 * <p>The list is a file with a line for each pack: size, time and hash, and then the path.
 */
public final class PackChecks {
    /** A file as it was when it was checked. */
    private record Check(long size, long changedAt, String hash) {
        static Check of(Path file, String hash) throws IOException {
            return new Check(Files.size(file), Files.getLastModifiedTime(file).toMillis(), hash);
        }
    }

    private static final Logger LOGGER = LoggerFactory.getLogger("Lightwork engine");

    private final Path list;
    private final Map<String, String> checkedNow = new HashMap<>();
    private @Nullable Map<String, Check> checks;

    public PackChecks(Path list) {
        this.list = list;
    }

    public synchronized boolean isUnchanged(Path file, String hash) {
        Check known = load().get(key(file));
        try {
            return known != null && Files.exists(file) && known.equals(Check.of(file, hash));
        } catch (IOException unreadable) {
            return false;
        }
    }

    /** After a pack was read through. The game then sets the time of its last change, so only {@link #noteTime} writes it down. */
    public synchronized void noteChecked(Path file, String hash) {
        checkedNow.put(key(file), hash);
    }

    public synchronized void noteTime(Path file) {
        String key = key(file);
        Check before = load().get(key);
        String hash = checkedNow.containsKey(key) ? checkedNow.remove(key) : before != null ? before.hash() : null;
        if (hash == null) {
            return;
        }
        try {
            checks.put(key, Check.of(file, hash));
            checks.keySet().removeIf(path -> !Files.exists(Path.of(path)));
            Files.createDirectories(list.getParent());
            Files.write(list, checks.entrySet().stream()
                    .map(entry -> entry.getValue().size() + " " + entry.getValue().changedAt() + " " + entry.getValue().hash() + " " + entry.getKey()).toList());
        } catch (IOException problem) {
            LOGGER.warn("Couldn't write down that a resource pack was checked", problem);
        }
    }

    private Map<String, Check> load() {
        if (checks == null) {
            checks = new TreeMap<>();
            try {
                for (String line : Files.exists(list) ? Files.readAllLines(list) : List.<String>of()) {
                    String[] parts = line.split(" ", 4);
                    checks.put(parts[3], new Check(Long.parseLong(parts[0]), Long.parseLong(parts[1]), parts[2]));
                }
            } catch (IOException | RuntimeException broken) {
                LOGGER.warn("Couldn't read which resource packs were checked, so they are checked again", broken);
                checks.clear();
            }
        }
        return checks;
    }

    private static String key(Path file) {
        return file.toAbsolutePath().normalize().toString();
    }
}
