package com.thenathe.lightwork.engine.core;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonPrimitive;
import com.thenathe.lightwork.api.FormerSettings;
import com.thenathe.lightwork.api.SettingsFile;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;
import org.jspecify.annotations.Nullable;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * Reads and writes the engine module's part of {@code config/lightwork.json}, on clients and dedicated servers alike:
 *
 * <pre>
 * "engine": {
 *   "settings": { "client.sign_empty_lines": "off", ... },
 *   "unreadable": { ... values kept because they couldn't be read ... }
 * }
 * </pre>
 *
 * <p>Only values somebody picked are in it, see {@link Setting#isChosen}. Nothing in the file is ever lost: values of
 * settings that are not registered (a server has none of a client's) and keys it doesn't know are written back, a broken
 * file is moved aside, and one that can't be read is left alone, with nothing saved for the session.
 *
 * <p>On a client the rest of the file is core's (ConfigFile), which also deals with a broken one. Up to 2.2.3 this part was
 * a file of its own, {@code config/headroom.json}. What is in that is taken over, and it becomes {@code headroom.json.old}.
 */
public final class SettingsStore {
    private static final Logger LOGGER = LoggerFactory.getLogger("Lightwork engine");
    private static final String FORMER_FILE = "headroom.json";
    private static final String FORMER_PREFIX = "headroom.";
    private static final String PREFIX = SettingsFile.ENGINE + ".";

    private final Path path;
    private final boolean isShared;
    private final Map<String, Setting<?>> settings = new LinkedHashMap<>();
    /** Stored values that no registered setting has asked for. */
    private final Map<String, JsonElement> unclaimed = new TreeMap<>();
    private final Map<String, JsonElement> unreadable = new TreeMap<>();
    /** This part of the file. */
    private JsonObject part = new JsonObject();
    private boolean hasUnsaved;
    private @Nullable String whyNotSaving;

    /** Of a dedicated server, where nothing else writes to the file. */
    public SettingsStore(Path path) {
        this(path, false);
    }

    /**
     * Reads the file. Settings take their values from it as they are registered.
     *
     * @param isShared whether core reads the file too, and moves it aside if it is broken
     */
    public SettingsStore(Path path, boolean isShared) {
        this.path = path;
        this.isShared = isShared;
        load();
        takeOverFormerFile(path.resolveSibling(FORMER_FILE));
    }

    public synchronized <T> Setting<T> register(Setting<T> setting) {
        if (settings.putIfAbsent(setting.id(), setting) != null) {
            throw new IllegalArgumentException("Setting " + setting.id() + " is registered twice");
        }
        JsonElement stored = unclaimed.remove(setting.id());
        if (stored != null) {
            try {
                setting.load(stored);
                unreadable.remove(setting.id());
            } catch (IllegalArgumentException problem) {
                LOGGER.warn("Couldn't read the saved value of {} ({}), using the default and keeping the old value in the file",
                        setting.id(), problem.getMessage());
                unreadable.put(setting.id(), stored);
            }
        }
        setting.whenUnsaved(this::markUnsaved);
        return setting;
    }

    public synchronized @Nullable Setting<?> get(String id) {
        return settings.get(id);
    }

    public synchronized List<Setting<?>> all() {
        return List.copyOf(settings.values());
    }

    /**
     * Takes over the settings of a mod that this one replaces, the first time it is asked to. {@code source} is the name of
     * that mod's file. Has to happen before the settings are registered. Values the player already picked here stay.
     */
    public synchronized void importOnce(String source, Map<String, JsonElement> values) {
        JsonArray done = part.get("imported") instanceof JsonArray list ? list : new JsonArray();
        if (done.contains(new JsonPrimitive(source))) {
            return;
        }
        done.add(source);
        part.add("imported", done);
        values.forEach(unclaimed::putIfAbsent);
        hasUnsaved = true;
        LOGGER.info("Took over the settings in {}: {}", source, values);
    }

    /**
     * What somebody chose for an optimization while it had a row goes to the row it is part of now, the first time only and
     * only if nothing was chosen there: off if this had been switched off, on if it had been switched on. The old value stays.
     */
    synchronized void takeOver(String id, Optimization row) {
        JsonElement stored = unclaimed.get(id);
        JsonArray done = part.get("joined") instanceof JsonArray list ? list : new JsonArray();
        if (stored == null || done.contains(new JsonPrimitive(id))) {
            return;
        }
        done.add(id);
        part.add("joined", done);
        hasUnsaved = true;
        if (row.setting().isChosen() || !(row.setting().defaultValue() instanceof Switch usual)) {
            return;
        }
        Switch other = usual == Switch.OFF ? Switch.ON : Switch.OFF;
        if (stored.equals(new JsonPrimitive(Setting.storedName(other)))) {
            LOGGER.info("{} is part of {} now, which is {} as {} was", id, row.id(), Setting.storedName(other), id);
            row.setting().load(stored);
        }
    }

    private synchronized void markUnsaved() {
        hasUnsaved = true;
    }

    private void load() {
        if (!Files.exists(path)) {
            return;
        }
        try {
            if (SettingsFile.read(path).get(SettingsFile.ENGINE) instanceof JsonObject saved) {
                part = saved;
                copyInto(unreadable, part.get("unreadable"));
                copyInto(unclaimed, part.get("settings"));
            }
        } catch (SettingsFile.BrokenException broken) {
            moveAside(broken);
        } catch (IOException problem) {
            stopSaving("it couldn't be read: " + problem);
        }
    }

    /** Values that were picked here already stay. The file is only renamed when everything in it is saved here. */
    private void takeOverFormerFile(Path former) {
        if (!Files.exists(former)) {
            return;
        }
        try {
            JsonObject saved = SettingsFile.read(former);
            copyRenamed(unreadable, saved.remove("unreadable"));
            copyRenamed(unclaimed, saved.remove("settings"));
            saved.remove("schema");
            saved.entrySet().stream().filter(entry -> !entry.getKey().startsWith("_") && !part.has(entry.getKey()))
                    .forEach(entry -> part.add(entry.getKey(), entry.getValue()));
            hasUnsaved = true;
            save();
            if (!hasUnsaved) {
                Path old = former.resolveSibling(FORMER_FILE + ".old");
                old = Files.exists(old) ? SettingsFile.moveAside(former, "old") : Files.move(former, old);
                LOGGER.info("The settings in {} are in {} now. It was renamed to {}", FORMER_FILE, path.getFileName(), old.getFileName());
            }
        } catch (SettingsFile.BrokenException broken) {
            try {
                LOGGER.error("Couldn't take over the settings in {} ({}). Moved it to {}", former, broken.getMessage(),
                        SettingsFile.moveAside(former, "broken").getFileName());
            } catch (IOException problem) {
                LOGGER.error("Couldn't take over the settings in {} ({}), or move it aside ({})", former, broken.getMessage(), problem.toString());
            }
        } catch (IOException problem) {
            LOGGER.error("Couldn't take over all of {}, which is tried again at the next start: {}", former, problem.toString());
        }
    }

    private static void copyRenamed(Map<String, JsonElement> target, @Nullable JsonElement object) {
        Map<String, JsonElement> values = new TreeMap<>();
        copyInto(values, object);
        values.forEach((id, value) -> {
            String now = FormerSettings.id(FORMER_PREFIX + id);
            target.putIfAbsent(now.startsWith(PREFIX) ? now.substring(PREFIX.length()) : id, value);
        });
    }

    private static void copyInto(Map<String, JsonElement> target, @Nullable JsonElement object) {
        if (object != null && object.isJsonObject()) {
            object.getAsJsonObject().entrySet().forEach(entry -> target.put(entry.getKey(), entry.getValue()));
        }
    }

    private void moveAside(Exception reason) {
        if (isShared) {
            // core does it, which has more to start from the defaults; nothing is saved as long as the file is there
            return;
        }
        try {
            LOGGER.error("Couldn't read {} ({}). Moved it to {} and started from the defaults.", path, reason.getMessage(),
                    SettingsFile.moveAside(path, "broken").getFileName());
        } catch (IOException problem) {
            stopSaving("it is broken (" + reason.getMessage() + ") and couldn't be moved aside (" + problem + ")");
        }
    }

    /** The file still holds somebody's settings, so the defaults must not replace it. */
    private void stopSaving(String why) {
        whyNotSaving = why;
        LOGGER.error("Using default settings and not saving any changes until the next start, to leave {} as it is: {}", path, why);
    }

    /** Why nothing is saved until the game is started again, or null. */
    public synchronized @Nullable String whyNotSaving() {
        return whyNotSaving;
    }

    public synchronized void saveIfChanged() {
        if (hasUnsaved) {
            save();
        }
    }

    /** Only this part of the file changes. */
    public synchronized void save() {
        if (whyNotSaving != null) {
            return;
        }
        JsonObject values = new JsonObject();
        settings.values().stream().filter(Setting::isChosen).forEach(setting -> values.add(setting.id(), setting.stored()));
        unclaimed.forEach(values::add);

        JsonObject kept = new JsonObject();
        unreadable.forEach((id, stored) -> {
            // once the player has picked another value there is nothing left to keep
            Setting<?> setting = settings.get(id);
            if (setting == null || !setting.isChosen()) {
                kept.add(id, stored);
            }
        });

        JsonObject out = part.deepCopy();
        out.add("settings", values);
        if (kept.isEmpty()) {
            out.remove("unreadable");
        } else {
            out.add("unreadable", kept);
        }
        try {
            SettingsFile.update(path, file -> {
                JsonObject content = file;
                if (content == null) {
                    content = new JsonObject();
                    content.addProperty("schema", SettingsFile.SCHEMA);
                }
                content.add(SettingsFile.ENGINE, out);
                return content;
            });
            hasUnsaved = false;
        } catch (IOException problem) {
            LOGGER.error("Couldn't save the engine's settings in {}", path, problem);
        }
    }

    /** Puts an entry into the file that is for people to read, such as the list of rows on a dedicated server. */
    public synchronized void note(String key, JsonElement content) {
        if (!content.equals(part.get(key))) {
            part.add(key, content);
            hasUnsaved = true;
        }
    }
}
