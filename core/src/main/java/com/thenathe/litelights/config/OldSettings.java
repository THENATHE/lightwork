package com.thenathe.litelights.config;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParseException;
import com.google.gson.JsonParser;
import com.thenathe.litelights.LiteLightsClient;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import java.util.TreeSet;
import org.jspecify.annotations.Nullable;

/**
 * Takes over the settings of the two mods this one was made from: {@code litelights.json} and
 * {@code vibrancy_vulkanized.json}, which are only ever read. Which old value becomes which setting is
 * in {@link SettingsMerge}.
 *
 * <p>Both are read at every start. The first time everything in them counts; afterwards only what has
 * changed in them since, so a player who edits an old file, or goes back to an old mod for a while,
 * finds it here, and everything else stays as it was set here. For that, {@code modules.imported}
 * keeps a copy of what each file held:
 *
 * <pre>
 * "imported": {
 *   "litelights": { ... the file ... },
 *   "vibrancy": { ... the file ... },
 *   "not_understood": [ "vibrancy:skyLights.brightness", ... ],
 *   "slow_device": false
 * }
 * </pre>
 *
 * <p>Nothing is lost that way either: the value that gave way where the two disagreed, and entries
 * this version doesn't know or can't read, are all in it. Those are tried again at every start.
 */
final class OldSettings {
    static final String LITELIGHTS_FILE = "litelights.json";
    static final String VIBRANCY_FILE = "vibrancy_vulkanized.json";
    /** The module in the settings file that holds the copies. */
    static final String MODULE = "imported";
    private static final String LITELIGHTS = "litelights";
    private static final String VIBRANCY = "vibrancy";
    private static final String NOT_UNDERSTOOD = "not_understood";
    private static final String SLOW_DEVICE = "slow_device";

    private final Path folder;
    private final ConfigMigrations migrations;

    OldSettings(Path folder, ConfigMigrations migrations) {
        this.folder = folder;
        this.migrations = migrations;
    }

    /**
     * Brings the settings file's content up to what the old files say now. Returns whether there was
     * anything to take over.
     *
     * @param root the settings file at the current schema, or an empty object on a first start
     */
    boolean takeOver(JsonObject root) {
        JsonObject kept = kept(root);
        JsonObject seenLiteLights = Json.object(kept, LITELIGHTS);
        JsonObject seenVibrancy = Json.object(kept, VIBRANCY);
        JsonObject liteLights = now(LITELIGHTS_FILE, seenLiteLights);
        JsonObject vibrancy = now(VIBRANCY_FILE, seenVibrancy);
        if (liteLights == null && vibrancy == null) {
            return false;
        }
        boolean slow = Json.isTrue(kept.get(SLOW_DEVICE));
        SettingsMerge.Result before = merge(withoutNotUnderstood(kept, LITELIGHTS, seenLiteLights),
                withoutNotUnderstood(kept, VIBRANCY, seenVibrancy), slow);
        SettingsMerge.Result after = merge(liteLights, vibrancy, slow);
        boolean changed = apply(root, before, after);
        if (!changed && same(liteLights, seenLiteLights) && same(vibrancy, seenVibrancy)) {
            return false;
        }
        after.disagreements().forEach(line -> LiteLightsClient.LOG.info("Both old settings files set {}", line));
        remember(root, liteLights, vibrancy, after);
        if (!after.formerVibrancy().equals(before.formerVibrancy())) {
            Json.put(Json.objectOrNew(root, "modules"), FormerVibrancy.MODULE,
                    after.formerVibrancy().isEmpty() ? null : after.formerVibrancy());
        }
        LiteLightsClient.LOG.info("Took over the settings of {}", describe(liteLights, vibrancy));
        return true;
    }

    /**
     * Once it is known that the graphics device is a slow one, for which some of Vibrancy's defaults
     * were others: moves the options those had a part in. Ones that were changed since stay.
     */
    void deviceIsSlow(JsonObject root, OptionRegistry registry) {
        JsonObject kept = kept(root);
        JsonObject liteLights = Json.object(kept, LITELIGHTS);
        JsonObject vibrancy = Json.object(kept, VIBRANCY);
        if (vibrancy == null || Json.isTrue(kept.get(SLOW_DEVICE))) {
            return;
        }
        kept.addProperty(SLOW_DEVICE, true);
        JsonObject usual = merge(liteLights, vibrancy, false).options();
        JsonObject slow = merge(liteLights, vibrancy, true).options();
        changedKeys(usual, slow).forEach(id -> registry.replaceStored(id, usual.get(id), slow.get(id)));
    }

    /** The ids of the options that Vibrancy's file, as it was last seen, has a say in. */
    Set<String> fromVibrancy(JsonObject root) {
        JsonObject kept = kept(root);
        return merge(null, Json.object(kept, VIBRANCY), Json.isTrue(kept.get(SLOW_DEVICE))).options().keySet();
    }

    private SettingsMerge.Result merge(@Nullable JsonObject liteLights, @Nullable JsonObject vibrancy, boolean slow) {
        return SettingsMerge.merge(liteLights == null ? null : upgraded(liteLights), vibrancy, slow);
    }

    /** A copy of LiteLights' file with the steps LiteLights itself had for older ones. */
    private JsonObject upgraded(JsonObject liteLights) {
        JsonObject copy = liteLights.deepCopy();
        int schema = ConfigFile.readSchema(copy);
        if (schema < ConfigMigrations.LAST_LITELIGHTS_SCHEMA) {
            migrations.migrate(copy, schema, ConfigMigrations.LAST_LITELIGHTS_SCHEMA);
        }
        // The settings file is at the current schema already, so its own steps for these aren't run on what comes from here.
        ConfigMigrations.realtimeUpdates(copy);
        ConfigMigrations.pixelLockSwitches(copy);
        ConfigMigrations.keepShadowDetail(copy);
        ConfigMigrations.gridRays(copy);
        ConfigMigrations.mergedRows(copy);
        return copy;
    }

    /** What the file holds. One that is gone or broken counts as it was seen last. */
    private @Nullable JsonObject now(String name, @Nullable JsonObject seen) {
        Path path = folder.resolve(name);
        if (!Files.isRegularFile(path)) {
            return seen;
        }
        try {
            JsonElement parsed = JsonParser.parseString(Files.readString(path, StandardCharsets.UTF_8));
            if (parsed.isJsonObject()) {
                return parsed.getAsJsonObject();
            }
            throw new JsonParseException("it isn't a JSON object");
        } catch (IOException | JsonParseException broken) {
            LiteLightsClient.LOG.warn("Couldn't take over the settings in {} ({}). The file stays as it is and is tried again at the next start.",
                    path.getFileName(), broken.toString());
            return seen;
        }
    }

    private static boolean apply(JsonObject root, SettingsMerge.Result before, SettingsMerge.Result after) {
        JsonObject options = Json.objectOrNew(root, "options");
        JsonObject notes = Json.objectOrNew(root, ConfigFile.MOD_DEFAULTS);
        Set<String> changedOptions = changedKeys(before.options(), after.options());
        for (String id : changedOptions) {
            Json.put(options, id, after.options().get(id));
            Json.put(notes, id, after.modDefaults().get(id));
        }
        JsonObject modules = Json.objectOrNew(root, "modules");
        Set<String> changedModules = changedKeys(before.modules(), after.modules());
        changedModules.forEach(id -> Json.put(modules, id, after.modules().get(id)));
        after.rest().entrySet().stream().filter(entry -> !root.has(entry.getKey()))
                .forEach(entry -> root.add(entry.getKey(), entry.getValue().deepCopy()));
        return !changedOptions.isEmpty() || !changedModules.isEmpty();
    }

    /** Every key whose value isn't the same in both, or is only in one. */
    private static Set<String> changedKeys(JsonObject before, JsonObject after) {
        Set<String> keys = new TreeSet<>(before.keySet());
        keys.addAll(after.keySet());
        keys.removeIf(key -> same(before.get(key), after.get(key)));
        return keys;
    }

    private static boolean same(@Nullable JsonElement one, @Nullable JsonElement other) {
        return one == null ? other == null : one.equals(other);
    }

    private static void remember(JsonObject root, @Nullable JsonObject liteLights, @Nullable JsonObject vibrancy,
                                 SettingsMerge.Result result) {
        JsonObject kept = Json.objectOrNew(Json.objectOrNew(root, "modules"), MODULE);
        Json.put(kept, LITELIGHTS, liteLights);
        Json.put(kept, VIBRANCY, vibrancy);
        JsonArray notUnderstood = new JsonArray();
        result.notUnderstoodLiteLights().forEach(id -> notUnderstood.add(LITELIGHTS + ":" + id));
        result.notUnderstoodVibrancy().forEach(id -> notUnderstood.add(VIBRANCY + ":" + id));
        kept.add(NOT_UNDERSTOOD, notUnderstood);
    }

    /** The copy as an earlier version understood it, so that what this one understands since counts as new. */
    private static @Nullable JsonObject withoutNotUnderstood(JsonObject kept, String origin, @Nullable JsonObject seen) {
        if (seen == null || !kept.has(NOT_UNDERSTOOD) || !kept.get(NOT_UNDERSTOOD).isJsonArray()) {
            return seen;
        }
        JsonObject copy = seen.deepCopy();
        JsonObject values = origin.equals(LITELIGHTS) ? Json.objectOrNew(copy, "options") : copy;
        for (JsonElement entry : kept.getAsJsonArray(NOT_UNDERSTOOD)) {
            String name = entry.getAsString();
            if (name.startsWith(origin + ":")) {
                values.remove(name.substring(origin.length() + 1));
            }
        }
        return copy;
    }

    /** The copies of earlier starts, empty before there were any. */
    private static JsonObject kept(JsonObject root) {
        JsonObject modules = Json.object(root, "modules");
        JsonObject kept = modules == null ? null : Json.object(modules, MODULE);
        return kept == null ? new JsonObject() : kept;
    }

    private static String describe(@Nullable JsonObject liteLights, @Nullable JsonObject vibrancy) {
        List<String> names = new ArrayList<>();
        if (liteLights != null) {
            names.add(LITELIGHTS_FILE);
        }
        if (vibrancy != null) {
            names.add(VIBRANCY_FILE);
        }
        return String.join(" and ", names);
    }

    /** Whether the settings have come from Vibrancy and never from LiteLights. */
    static boolean onlyFromVibrancy(JsonObject copies) {
        return copies.has(VIBRANCY) && !copies.has(LITELIGHTS);
    }

    /** Whether a LiteLights file lies in the folder, readable or not. */
    boolean hasLiteLightsFile() {
        return Files.exists(folder.resolve(LITELIGHTS_FILE));
    }

    /** Small helpers for objects in objects. */
    static final class Json {
        private Json() {
        }

        static @Nullable JsonObject object(JsonObject parent, String key) {
            JsonElement element = parent.get(key);
            return element != null && element.isJsonObject() ? element.getAsJsonObject() : null;
        }

        static JsonObject objectOrNew(JsonObject parent, String key) {
            JsonObject object = object(parent, key);
            if (object == null) {
                object = new JsonObject();
                parent.add(key, object);
            }
            return object;
        }

        /** Null takes the key out. */
        static void put(JsonObject object, String key, @Nullable JsonElement value) {
            if (value == null) {
                object.remove(key);
            } else {
                object.add(key, value.deepCopy());
            }
        }

        static boolean isTrue(@Nullable JsonElement element) {
            return element != null && element.isJsonPrimitive() && element.getAsJsonPrimitive().isBoolean() && element.getAsBoolean();
        }
    }
}
