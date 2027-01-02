package com.thenathe.lightwork.api;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.google.gson.JsonObject;
import com.google.gson.JsonParseException;
import com.google.gson.JsonParser;
import java.io.IOException;
import java.nio.charset.CharacterCodingException;
import java.nio.charset.StandardCharsets;
import java.nio.file.AtomicMoveNotSupportedException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.List;
import java.util.function.UnaryOperator;

/**
 * {@code config/lightwork.json}, the one settings file. Two parts of the mod write to it: the engine module its
 * {@link #ENGINE} part, on clients and dedicated servers alike and from before the game is there, and core's ConfigFile
 * all the rest, on clients only. Each changes its part of what is in the file at that moment.
 *
 * <p>It uses nothing of the game, as the first reading is while mixins are prepared.
 */
public final class SettingsFile {
    public static final String NAME = "lightwork.json";
    /** The layout of the whole file. Core upgrades older ones (ConfigMigrations). */
    public static final int SCHEMA = 16;
    public static final String ENGINE = "engine";

    private static final Gson GSON = new GsonBuilder().setPrettyPrinting().disableHtmlEscaping().create();
    private static final DateTimeFormatter STAMP = DateTimeFormatter.ofPattern("yyyyMMdd-HHmmss");
    private static final List<String> ORDER = List.of("schema", "options", "unreadable", "installed_mod_defaults", "modules", ENGINE);

    private SettingsFile() {
    }

    /** It can be read, but isn't a file of settings. */
    public static final class BrokenException extends IOException {
        private static final long serialVersionUID = 1L;

        private BrokenException(Exception reason) {
            super(reason.toString(), reason);
        }
    }

    public static JsonObject read(Path file) throws IOException {
        try {
            return JsonParser.parseString(Files.readString(file, StandardCharsets.UTF_8)).getAsJsonObject();
        } catch (CharacterCodingException | JsonParseException | IllegalStateException broken) {
            throw new BrokenException(broken);
        }
    }

    /**
     * Writes what {@code change} makes of the file's present content, which is null if there is no file.
     *
     * @throws BrokenException if there is one that isn't settings; it is left as it is
     */
    public static synchronized void update(Path file, UnaryOperator<JsonObject> change) throws IOException {
        write(file, change.apply(Files.exists(file) ? read(file) : null));
    }

    /** Through a temporary file, so that a crash never leaves half a file. */
    public static synchronized void write(Path file, JsonObject content) throws IOException {
        Files.createDirectories(file.toAbsolutePath().getParent());
        Path temporary = file.resolveSibling(file.getFileName() + ".tmp");
        Files.writeString(temporary, GSON.toJson(inOrder(content)) + "\n", StandardCharsets.UTF_8);
        try {
            Files.move(temporary, file, StandardCopyOption.REPLACE_EXISTING, StandardCopyOption.ATOMIC_MOVE);
        } catch (AtomicMoveNotSupportedException notAtomic) {
            Files.move(temporary, file, StandardCopyOption.REPLACE_EXISTING);
        }
    }

    private static JsonObject inOrder(JsonObject content) {
        JsonObject ordered = new JsonObject();
        ORDER.stream().filter(content::has).forEach(key -> ordered.add(key, content.get(key)));
        content.entrySet().stream().filter(entry -> !ordered.has(entry.getKey())).forEach(entry -> ordered.add(entry.getKey(), entry.getValue()));
        return ordered;
    }

    /** Renames a file that isn't read any more, as no settings are ever deleted. Returns where it is now. */
    public static Path moveAside(Path file, String why) throws IOException {
        return Files.move(file, file.resolveSibling(file.getFileName() + "." + why + "-" + LocalDateTime.now().format(STAMP)));
    }
}
