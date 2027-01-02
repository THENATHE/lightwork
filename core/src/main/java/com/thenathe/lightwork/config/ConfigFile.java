package com.thenathe.lightwork.config;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.thenathe.lightwork.LightworkClient;
import com.thenathe.lightwork.api.SettingsFile;
import com.thenathe.lightwork.api.VulkanOnly;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Set;
import org.jspecify.annotations.Nullable;

/**
 * Reads and writes lightwork.json:
 *
 * <pre>
 * {
 *   "schema": 16,
 *   "options": { "shadows.reach": 256, "sky.palette": "vanilla_colours", ... },
 *   "unreadable": { ... values kept because they couldn't be read ... },
 *   "installed_mod_defaults": { ... values saved at a default the installed mods decide ... },
 *   "modules": { "overlays": { ... a module's own data ... } },
 *   "engine": { ... the engine module's settings, which only its SettingsStore reads and writes ... }
 * }
 * </pre>
 *
 * Top-level keys it doesn't know are written back unchanged. A file that isn't valid JSON is
 * renamed aside (never deleted) and Lightwork starts from the defaults. Before a migration, the
 * original file is copied aside as {@code lightwork.json.schema<N>.bak}.
 *
 * <p>With {@link OldSettings} it also takes over what the files of the two mods before this one say, at
 * the first start and whenever they changed since.
 *
 * <p>A file that exists but can't be read for another reason (locked by a virus scanner or a sync
 * tool, no permission), or a broken file that can't be renamed aside, is still the player's
 * settings. Lightwork then runs on the defaults without saving for the rest of the session, so
 * the defaults never replace it, and says so in the log.
 *
 * <p>While Lightwork is switched off for the session ({@link VulkanOnly}) nothing is written: the
 * file is exactly as it was when the game runs on Vulkan again.
 */
public final class ConfigFile {
    /** Options saved at a default the installed mods decide (OptionRegistry.storedAtModDefault). */
    static final String MOD_DEFAULTS = "installed_mod_defaults";

    private final Path path;
    private final OptionRegistry registry;
    private final ConfigMigrations migrations;
    private final @Nullable OldSettings oldSettings;
    private JsonObject root = new JsonObject();
    /** Whether the last load found no file, or one with nothing but the engine's settings: a fresh install (FirstSetup). */
    private boolean startedWithoutFile;
    /** Why this session doesn't save, or {@code null} while it does. */
    private String notSaving;
    private boolean toldNotSaving;
    /** Whether the last load took something over from the old files that isn't saved yet. */
    private boolean tookOver;

    public ConfigFile(Path path, OptionRegistry registry, ConfigMigrations migrations) {
        this(path, registry, migrations, null);
    }

    ConfigFile(Path path, OptionRegistry registry, ConfigMigrations migrations, @Nullable OldSettings oldSettings) {
        this.path = path;
        this.registry = registry;
        this.migrations = migrations;
        this.oldSettings = oldSettings;
    }

    public Path path() {
        return path;
    }

    public synchronized void load() {
        root = new JsonObject();
        notSaving = null;
        toldNotSaving = false;
        startedWithoutFile = !Files.exists(path);
        if (Files.isRegularFile(path)) {
            read();
            startedWithoutFile = root.has(SettingsFile.ENGINE) && Set.of("schema", SettingsFile.ENGINE).containsAll(root.keySet());
        }
        tookOver = oldSettings != null && oldSettings.takeOver(root);
        registry.acceptStored(objectOrNull(root, "options"), objectOrNull(root, "unreadable"), objectOrNull(root, MOD_DEFAULTS));
    }

    /** Reads the file into {@link #root}, which stays empty if it can't be. */
    private void read() {
        try {
            root = SettingsFile.read(path);
        } catch (SettingsFile.BrokenException broken) {
            setAside(broken.getMessage());
            return;
        } catch (IOException unreadable) {
            stopSaving("it couldn't be read (" + unreadable + ")");
            return;
        }

        int schema = readSchema(root);
        if (schema < migrations.currentSchema()) {
            backUpBeforeMigrating(schema);
            schema = migrations.migrate(root, schema);
            LightworkClient.LOG.info("Upgraded {} to settings schema {}", path.getFileName(), schema);
        }
        root.addProperty("schema", Math.max(schema, migrations.currentSchema()));
        // Once more for a file that is at this schema already: Realtime can still be set directly and saved, and is read as
        // Grid with the sun's own light. It only fills in rows the file doesn't have.
        ConfigMigrations.gridRays(root);
        ConfigMigrations.dropNeverReleased(root);
    }

    /**
     * Once the graphics device is known: the options take their defaults for it, and what was taken over
     * from the old files is saved.
     */
    synchronized void deviceKnown(boolean slow) {
        if (slow && tookOver) {
            oldSettings.deviceIsSlow(root, registry);
        }
        registry.followDevice(slow);
        if (tookOver) {
            tookOver = false;
            if (startedWithoutFile && onlyFromLighting()) {
                FirstSetup.keepAsking(this);
            }
            save();
        }
    }

    /** Whether the player has only used the lighting module before. */
    synchronized boolean onlyFromLighting() {
        return hasModule(OldSettings.MODULE) && OldSettings.onlyFromLighting(module(OldSettings.MODULE));
    }

    /** The ids of the options whose values came from the lighting module, for a player who has only used that. */
    synchronized Set<String> broughtFromLighting() {
        return oldSettings != null && onlyFromLighting() ? oldSettings.fromLighting(root) : Set.of();
    }

    /** Whether there is a settings file of Lightwork, even one that can't be read. */
    boolean besideFormerLightworkFile() {
        return oldSettings != null && oldSettings.hasFormerLightworkFile();
    }

    static int readSchema(JsonObject root) {
        JsonElement schema = root.get("schema");
        if (schema != null && schema.isJsonPrimitive() && schema.getAsJsonPrimitive().isNumber()) {
            return schema.getAsInt();
        }
        return 1;
    }

    private void backUpBeforeMigrating(int schema) {
        Path backup = path.resolveSibling(path.getFileName() + ".schema" + schema + ".bak");
        try {
            if (!Files.exists(backup)) {
                Files.copy(path, backup);
            }
        } catch (IOException failure) {
            LightworkClient.LOG.warn("Couldn't back up {} before upgrading it: {}", path, failure.toString());
        }
    }

    private void setAside(String reason) {
        try {
            LightworkClient.LOG.error("Couldn't read {} ({}). Moved it to {} and started from the defaults.", path, reason,
                SettingsFile.moveAside(path, "broken").getFileName());
        } catch (IOException failure) {
            stopSaving("it isn't valid settings (" + reason + ") and it couldn't be moved aside (" + failure + ")");
        }
    }

    /** Runs on the defaults without ever writing the file this session, since it still holds the player's settings. */
    private void stopSaving(String why) {
        notSaving = why;
        LightworkClient.LOG.error("Lightwork is using its default settings and WON'T SAVE any changes this session, "
            + "so your settings file isn't replaced: {} {}. Close the game, fix or free the file, and start again.", path, why);
    }

    /** Why this session doesn't save its settings, or {@code null} while it does. */
    public synchronized String notSavingReason() {
        return notSaving;
    }

    private static JsonObject objectOrNull(JsonObject parent, String key) {
        JsonElement element = parent.get(key);
        return element != null && element.isJsonObject() ? element.getAsJsonObject() : null;
    }

    /**
     * A named object under "modules" that a module reads and writes itself. It is created empty
     * on first use and saved with the rest of the file.
     */
    public synchronized JsonObject module(String id) {
        JsonObject modules = objectOrNull(root, "modules");
        if (modules == null) {
            modules = new JsonObject();
            root.add("modules", modules);
        }
        JsonObject module = objectOrNull(modules, id);
        if (module == null) {
            module = new JsonObject();
            modules.add(id, module);
        }
        return module;
    }

    /**
     * Whether there was no settings file when it was loaded, as on a fresh install. A file that
     * couldn't be read and was moved aside doesn't count: its player has been here before.
     */
    public synchronized boolean startedWithoutFile() {
        return startedWithoutFile;
    }

    synchronized void removeModule(String id) {
        JsonObject modules = objectOrNull(root, "modules");
        if (modules != null) {
            modules.remove(id);
        }
    }

    /** Whether the file has data for this module, for one-time imports from older mods. */
    public synchronized boolean hasModule(String id) {
        JsonObject modules = objectOrNull(root, "modules");
        JsonObject module = modules == null ? null : objectOrNull(modules, id);
        return module != null && !module.isEmpty();
    }

    /** Writes the file, all but the engine's part. */
    public synchronized void save() {
        if (VulkanOnly.switchedOff()) {
            return;
        }
        if (notSaving != null) {
            if (!toldNotSaving) {
                toldNotSaving = true;
                LightworkClient.LOG.error("Not saving Lightwork's settings this session, so {} isn't replaced by the defaults: {}",
                    path, notSaving);
            }
            return;
        }
        JsonObject out = root.deepCopy();
        out.addProperty("schema", Math.max(readSchema(root), migrations.currentSchema()));
        out.add("options", registry.storedOptions());
        JsonObject unreadable = registry.storedUnreadable();
        if (unreadable.isEmpty()) {
            out.remove("unreadable");
        } else {
            out.add("unreadable", unreadable);
        }
        JsonObject atModDefault = registry.storedAtModDefault();
        if (atModDefault.isEmpty()) {
            out.remove(MOD_DEFAULTS);
        } else {
            out.add(MOD_DEFAULTS, atModDefault);
        }
        JsonElement engine = out.remove(SettingsFile.ENGINE);
        try {
            try {
                // the engine may have saved its part since this was read
                SettingsFile.update(path, file -> with(out, file == null ? engine : file.get(SettingsFile.ENGINE)));
            } catch (SettingsFile.BrokenException edited) {
                SettingsFile.write(path, with(out, engine));
            }
            registry.markSaved();
        } catch (IOException failure) {
            LightworkClient.LOG.error("Couldn't save {}: {}", path, failure.toString());
        }
    }

    private static JsonObject with(JsonObject content, @Nullable JsonElement engine) {
        if (engine != null) {
            content.add(SettingsFile.ENGINE, engine);
        }
        return content;
    }
}
