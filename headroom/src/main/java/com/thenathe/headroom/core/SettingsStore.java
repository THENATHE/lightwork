package com.thenathe.headroom.core;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParseException;
import com.google.gson.JsonParser;
import com.google.gson.JsonPrimitive;
import java.io.IOException;
import java.nio.charset.CharacterCodingException;
import java.nio.charset.StandardCharsets;
import java.nio.file.AtomicMoveNotSupportedException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;
import org.jspecify.annotations.Nullable;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * Reads and writes {@code config/headroom.json}, on clients and dedicated servers alike:
 *
 * <pre>
 * {
 *   "schema": 1,
 *   "settings": { "client.sign_empty_lines": "off", ... },
 *   "unreadable": { ... values kept because they couldn't be read ... }
 * }
 * </pre>
 *
 * <p>Only values somebody picked are in it, see {@link Setting#isChosen}. Nothing in the file is ever lost: values of
 * settings that are not registered (a server has none of a client's) and keys it doesn't know are written back, a broken
 * file is moved aside, and one that can't be read is left alone, with nothing saved for the session.
 */
public final class SettingsStore {
    private static final Logger LOGGER = LoggerFactory.getLogger("Headroom");
    private static final int SCHEMA = 1;
    private static final Gson GSON = new GsonBuilder().setPrettyPrinting().disableHtmlEscaping().create();
    private static final DateTimeFormatter STAMP = DateTimeFormatter.ofPattern("yyyyMMdd-HHmmss");

    private final Path path;
    private final Map<String, Setting<?>> settings = new LinkedHashMap<>();
    /** Stored values that no registered setting has asked for. */
    private final Map<String, JsonElement> unclaimed = new TreeMap<>();
    private final Map<String, JsonElement> unreadable = new TreeMap<>();
    private JsonObject root = new JsonObject();
    private boolean hasUnsaved;
    private @Nullable String whyNotSaving;

    /** Reads the file. Settings take their values from it as they are registered. */
    public SettingsStore(Path path) {
        this.path = path;
        load();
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
        JsonArray done = root.get("imported") instanceof JsonArray list ? list : new JsonArray();
        if (done.contains(new JsonPrimitive(source))) {
            return;
        }
        done.add(source);
        root.add("imported", done);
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
        JsonArray done = root.get("joined") instanceof JsonArray list ? list : new JsonArray();
        if (stored == null || done.contains(new JsonPrimitive(id))) {
            return;
        }
        done.add(id);
        root.add("joined", done);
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
        String text;
        try {
            text = Files.readString(path, StandardCharsets.UTF_8);
        } catch (CharacterCodingException notText) {
            moveAside(notText);
            return;
        } catch (IOException problem) {
            stopSaving("it couldn't be read: " + problem);
            return;
        }
        try {
            root = JsonParser.parseString(text).getAsJsonObject();
        } catch (JsonParseException | IllegalStateException broken) {
            moveAside(broken);
            return;
        }
        copyInto(unreadable, root.get("unreadable"));
        copyInto(unclaimed, root.get("settings"));
    }

    private static void copyInto(Map<String, JsonElement> target, @Nullable JsonElement object) {
        if (object != null && object.isJsonObject()) {
            object.getAsJsonObject().entrySet().forEach(entry -> target.put(entry.getKey(), entry.getValue()));
        }
    }

    private void moveAside(Exception reason) {
        Path aside = path.resolveSibling(path.getFileName() + ".broken-" + LocalDateTime.now().format(STAMP));
        try {
            Files.move(path, aside);
            LOGGER.error("Couldn't read {} ({}). Moved it to {} and started from the defaults.", path, reason.toString(), aside.getFileName());
        } catch (IOException problem) {
            stopSaving("it is broken (" + reason + ") and couldn't be moved aside (" + problem + ")");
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

    /** Writes a temporary file first, so that a crash never leaves half a file. */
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

        JsonObject out = root.deepCopy();
        JsonElement schema = root.get("schema");
        out.addProperty("schema", schema != null && schema.isJsonPrimitive() && schema.getAsJsonPrimitive().isNumber()
                ? Math.max(schema.getAsInt(), SCHEMA) : SCHEMA);
        out.add("settings", values);
        if (kept.isEmpty()) {
            out.remove("unreadable");
        } else {
            out.add("unreadable", kept);
        }
        try {
            write(GSON.toJson(out) + "\n");
            hasUnsaved = false;
        } catch (IOException problem) {
            LOGGER.error("Couldn't save {}", path, problem);
        }
    }

    private void write(String text) throws IOException {
        Files.createDirectories(path.toAbsolutePath().getParent());
        Path temporary = path.resolveSibling(path.getFileName() + ".tmp");
        Files.writeString(temporary, text, StandardCharsets.UTF_8);
        try {
            Files.move(temporary, path, StandardCopyOption.REPLACE_EXISTING, StandardCopyOption.ATOMIC_MOVE);
        } catch (AtomicMoveNotSupportedException notAtomic) {
            Files.move(temporary, path, StandardCopyOption.REPLACE_EXISTING);
        }
    }

    /** Puts an entry into the file that is for people to read, such as the list of rows on a dedicated server. */
    public synchronized void note(String key, JsonElement content) {
        if (!content.equals(root.get(key))) {
            root.add(key, content);
            hasUnsaved = true;
        }
    }
}
