package com.thenathe.lightwork.engine.core;

import com.google.gson.JsonObject;
import com.thenathe.lightwork.api.SettingsFile;
import java.nio.file.Path;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import net.fabricmc.api.EnvType;
import net.fabricmc.loader.api.FabricLoader;
import org.jspecify.annotations.Nullable;

/**
 * Every row with its setting. The game has one of these, {@link #get}, made while mixins are being
 * prepared and so before the entrypoints.
 */
public final class EngineCore {
    /**
     * Turns optimizations off for one start, to find the one behind a crash without a menu, also those without a row:
     * {@code -Dlightwork.engine.off=client.sign_empty_lines,network.*}
     */
    static final String OFF_PROPERTY = "lightwork.engine.off";

    private static @Nullable EngineCore instance;

    private final InstalledMods mods;
    private final boolean isClient;
    private final Set<String> offByCommand;
    private final SettingsStore store;
    private final Map<String, Optimization> rows = new LinkedHashMap<>();
    private final Map<String, Optimization> rowsByMixin = new LinkedHashMap<>();

    EngineCore(InstalledMods mods, boolean isClient, Set<String> offByCommand) {
        this.mods = mods;
        this.isClient = isClient;
        this.offByCommand = offByCommand;
        this.store = new SettingsStore(mods.configFolder().resolve(SettingsFile.NAME), isClient);
    }

    public static synchronized EngineCore get() {
        if (instance == null) {
            boolean isClient = FabricLoader.getInstance().getEnvironmentType() == EnvType.CLIENT;
            EngineCore core = new EngineCore(new LoaderMods(), isClient, SystemLists.read(OFF_PROPERTY));
            Rows.registerAll(core);
            instance = core;
        }
        return instance;
    }

    /** Leaves out rows that have nothing to do on this side. Their saved values stay in the file. */
    public void register(Optimization... optimizations) {
        for (Optimization row : optimizations) {
            if (!row.side().isOn(isClient)) {
                continue;
            }
            if (row.hasRow()) {
                store.register(row.setting());
                row.details().forEach(store::register);
            } else if (row.row() != null) {
                store.takeOver(row.id(), row.row());
            }
            row.start(mods, isClient, SystemLists.names(offByCommand, row.id()));
            rows.put(row.id(), row);
            for (String mixin : row.mixins()) {
                if (rowsByMixin.put(mixin, row) != null) {
                    throw new IllegalArgumentException("The mixin " + mixin + " belongs to two rows");
                }
            }
        }
    }

    public boolean isClient() {
        return isClient;
    }

    public InstalledMods mods() {
        return mods;
    }

    public SettingsStore store() {
        return store;
    }

    /** Every optimization of this side, those without a row of their own as well ({@link Optimization#hasRow}). */
    public List<Optimization> rows() {
        return List.copyOf(rows.values());
    }

    public @Nullable Optimization row(String id) {
        return rows.get(id);
    }

    /** {@code mixin} is a class name below {@code com.thenathe.lightwork.engine.mixin}. */
    @Nullable Optimization rowOfMixin(String mixin) {
        return rowsByMixin.get(mixin);
    }

    /** Once all mixin configs were read, which the entrypoints are late enough for. */
    public void checkPatches() {
        rows.values().forEach(Optimization::checkPatches);
    }

    /** A dedicated server has no settings screen, so its file lists what can be set. */
    public void listRowsInFile() {
        JsonObject list = new JsonObject();
        JsonObject alwaysOn = new JsonObject();
        for (Optimization row : rows.values()) {
            if (row.isAlwaysOn()) {
                alwaysOn.addProperty(row.id(), row.status().describe());
            } else if (row.hasRow()) {
                Setting<?> setting = row.setting();
                String options = setting.type() instanceof Setting.Choice<?> choice
                        ? String.join(", ", choice.options().stream().map(Setting::storedName).toList()) : "";
                String parts = row.parts().isEmpty() ? "" : ", for " + String.join(", ", row.parts().stream().map(Optimization::id).toList()) + " too";
                list.addProperty(row.id(), options + parts + " (now " + row.statusOfRow().describe() + ")");
            }
        }
        store.note("_rows for settings", list);
        store.note("_always on, but for -D" + OFF_PROPERTY + "=<name>", alwaysOn);
        store.saveIfChanged();
    }
}
