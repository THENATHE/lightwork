package com.thenathe.lightwork.engine.core;

import com.google.gson.JsonObject;
import com.google.gson.JsonParseException;
import com.google.gson.JsonParser;
import java.io.IOException;
import java.io.Reader;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Properties;
import org.objectweb.asm.tree.ClassNode;

/** A look at what an installed mod really does, for a {@link StandDown} that the mod being there doesn't decide alone. */
@FunctionalInterface
public interface Probe {
    boolean holds(InstalledMods mods) throws IOException;

    static Probe hasClass(String name) {
        return mods -> mods.readClass(name) != null;
    }

    static Probe hasMethod(String className, String method) {
        return mods -> {
            ClassNode node = mods.readClass(className);
            return node != null && node.methods.stream().anyMatch(candidate -> candidate.name.equals(method));
        };
    }

    /**
     * Whether a mod's {@code .properties} file has this value. {@code standard} is what the mod does without the file or
     * the key. Config files are read once, when the game starts.
     */
    static Probe hasProperty(String file, String key, String value, String standard) {
        return mods -> {
            Path path = mods.configFolder().resolve(file);
            Properties properties = new Properties();
            if (Files.isRegularFile(path)) {
                try (Reader reader = Files.newBufferedReader(path)) {
                    properties.load(reader);
                }
            }
            return properties.getProperty(key, standard).trim().equalsIgnoreCase(value);
        };
    }

    /** The same for a key at the top of a mod's {@code .json} file. */
    static Probe hasJsonValue(String file, String key, String value, String standard) {
        return mods -> {
            Path path = mods.configFolder().resolve(file);
            if (!Files.isRegularFile(path)) {
                return standard.equalsIgnoreCase(value);
            }
            try {
                JsonObject values = JsonParser.parseString(Files.readString(path)).getAsJsonObject();
                return (values.has(key) ? values.get(key).getAsString() : standard).equalsIgnoreCase(value);
            } catch (JsonParseException | IllegalStateException | UnsupportedOperationException problem) {
                throw new IOException(file + " can't be read", problem);
            }
        };
    }

    /** The same for a key above the first table of a mod's {@code .toml} file, if its value is a word, a number or a switch. */
    static Probe hasTomlValue(String file, String key, String value, String standard) {
        return mods -> {
            Path path = mods.configFolder().resolve(file);
            String found = standard;
            if (Files.isRegularFile(path)) {
                for (String line : Files.readAllLines(path)) {
                    String text = line.strip();
                    if (text.startsWith("[")) {
                        break;
                    }
                    int equals = text.indexOf('=');
                    if (equals > 0 && text.substring(0, equals).strip().equals(key)) {
                        found = text.substring(equals + 1).strip().replace("\"", "");
                    }
                }
            }
            return found.equalsIgnoreCase(value);
        };
    }

    default Probe and(Probe other) {
        return mods -> holds(mods) && other.holds(mods);
    }

    default Probe not() {
        return mods -> !holds(mods);
    }
}
