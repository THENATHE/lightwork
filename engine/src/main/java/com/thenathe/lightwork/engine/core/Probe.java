package com.thenathe.lightwork.engine.core;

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

    default Probe and(Probe other) {
        return mods -> holds(mods) && other.holds(mods);
    }

    default Probe not() {
        return mods -> !holds(mods);
    }
}
