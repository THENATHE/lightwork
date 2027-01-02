package com.thenathe.lightwork.lighting.dynamic;

import com.mojang.logging.LogUtils;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.attribute.FileTime;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import net.fabricmc.loader.api.FabricLoader;
import org.jspecify.annotations.Nullable;
import org.slf4j.Logger;

/**
 * What the player chose in LambDynamicLights, from its file in the config folder. It is only read, never written. Its API
 * doesn't tell whether its lights are switched on, nor which of them the player wants, and with its lights off that can't be
 * seen in the world either. Whatever the file doesn't have is as that mod starts out.
 */
final class LambSettings {
    private static final Logger LOGGER = LogUtils.getLogger();
    private static final String FILE = "lambdynlights.toml";

    /** For things with a fuse. */
    enum Fuse { OFF, SIMPLE, FANCY }

    private static LambSettings current = new LambSettings(List.of());
    private static @Nullable FileTime lastChanged;

    private final Map<String, String> values = new HashMap<>();

    /** Tables, strings and switches are all of TOML that is in there. */
    LambSettings(List<String> lines) {
        String table = "";

        for (String line : lines) {
            String text = line.strip();
            int equals = text.indexOf('=');

            if (text.startsWith("[") && text.endsWith("]")) {
                table = text.substring(1, text.length() - 1).strip() + ".";
            } else if (!text.startsWith("#") && equals > 0) {
                values.put(table + unquoted(text.substring(0, equals)), unquoted(text.substring(equals + 1)));
            }
        }
    }

    private static String unquoted(String text) {
        String stripped = text.strip();
        boolean isQuoted = stripped.length() > 1 && stripped.startsWith("\"") && stripped.endsWith("\"");
        return isQuoted ? stripped.substring(1, stripped.length() - 1) : stripped;
    }

    /** Reads the file again if it was written since the last time, as that mod does when the player changes something. */
    static LambSettings read() {
        Path file = FabricLoader.getInstance().getConfigDir().resolve(FILE);

        try {
            FileTime changed = Files.exists(file) ? Files.getLastModifiedTime(file) : null;

            if (changed != null && !changed.equals(lastChanged)) {
                lastChanged = changed;
                current = new LambSettings(Files.readAllLines(file));
            }
        } catch (IOException problem) {
            LOGGER.warn("(Lightwork lighting) The settings of LambDynamicLights can't be read", problem);
        }

        return current;
    }

    /** As it was when it was last {@link #read}, for what asks often. */
    static LambSettings lastRead() {
        return current;
    }

    /** Whether it says that mod draws no light at all. */
    boolean isSwitchedOff() {
        return values.getOrDefault("mode", "").equalsIgnoreCase("off");
    }

    /** Whether the player's own light is wanted. */
    boolean hasSelf() {
        return isOn("light_sources.self");
    }

    boolean hasEntities() {
        return isOn("light_sources.entities");
    }

    boolean hasGlowing() {
        return isOn("light_sources.glowing_effect");
    }

    /** Whether some things go out under water. */
    boolean areItemsWaterSensitive() {
        return isOn("light_sources.water_sensitive_check");
    }

    Fuse creeper() {
        return fuse("creeper", Fuse.SIMPLE);
    }

    Fuse tnt() {
        return fuse("tnt", Fuse.OFF);
    }

    /** Single kinds of entities can be switched off as well. */
    boolean hasKind(String namespace, String path) {
        return isOn("light_sources.settings.entities." + namespace + "." + path);
    }

    private boolean isOn(String key) {
        return !values.getOrDefault(key, "true").equals("false");
    }

    private Fuse fuse(String key, Fuse usual) {
        String value = values.getOrDefault("light_sources." + key, "");

        for (Fuse fuse : Fuse.values()) {
            if (fuse.name().equalsIgnoreCase(value)) {
                return fuse;
            }
        }

        return usual;
    }
}
