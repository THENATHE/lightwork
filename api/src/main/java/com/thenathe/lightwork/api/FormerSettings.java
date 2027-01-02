package com.thenathe.lightwork.api;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonPrimitive;
import java.io.IOException;
import java.io.InputStream;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * What settings, choices and parts of the settings files were called up to 2.2.3. The table, {@code former-settings.tsv},
 * is made by {@code tools/rename} from the same rules that renamed the code.
 */
public final class FormerSettings {
    private static final String SETTING = "setting";
    private static final String CHOICE_OF = "choice of ";
    private static final String MODULE = "module";
    /** Former name to present one, by what it is the name of. */
    private static final Map<String, Map<String, String>> NAMES = read();

    private FormerSettings() {
    }

    private static Map<String, Map<String, String>> read() {
        Map<String, Map<String, String>> names = new HashMap<>();
        try (InputStream table = FormerSettings.class.getResourceAsStream("/former-settings.tsv")) {
            if (table == null) {
                throw new IllegalStateException("former-settings.tsv is missing from the mod");
            }
            for (String line : new String(table.readAllBytes(), StandardCharsets.UTF_8).lines().filter(line -> !line.startsWith("#")).toList()) {
                String[] columns = line.split("\t");
                names.computeIfAbsent(columns[0], what -> new HashMap<>()).put(columns[1], columns[2]);
            }
        } catch (IOException failure) {
            throw new UncheckedIOException(failure);
        }
        return names;
    }

    /** The present id of a setting, which most have always had. */
    public static String id(String id) {
        return NAMES.getOrDefault(SETTING, Map.of()).getOrDefault(id, id);
    }

    /**
     * Gives everything in a settings file its present name. Something saved under that one already stays, and the
     * former one beside it.
     */
    public static void rename(JsonObject file) {
        for (String part : List.of("options", "unreadable", "installed_mod_defaults")) {
            if (file.get(part) instanceof JsonObject values) {
                renameKeys(values, NAMES.getOrDefault(SETTING, Map.of()));
                renameChoices(values);
            }
        }
        if (file.get("modules") instanceof JsonObject modules) {
            renameKeys(modules, NAMES.getOrDefault(MODULE, Map.of()));
        }
    }

    private static void renameKeys(JsonObject object, Map<String, String> names) {
        for (String key : List.copyOf(object.keySet())) {
            String name = names.get(key);
            if (name != null && !object.has(name)) {
                object.add(name, object.remove(key));
            }
        }
    }

    private static void renameChoices(JsonObject values) {
        for (Map.Entry<String, JsonElement> value : values.entrySet()) {
            Map<String, String> choices = NAMES.get(CHOICE_OF + value.getKey());
            if (choices != null && value.getValue() instanceof JsonPrimitive saved && saved.isString()) {
                value.setValue(new JsonPrimitive(choices.getOrDefault(saved.getAsString(), saved.getAsString())));
            }
        }
    }
}
