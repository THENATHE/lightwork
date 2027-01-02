package com.thenathe.lightwork.engine.core;

import java.io.IOException;
import java.io.InputStream;
import java.nio.file.Path;
import java.util.HashMap;
import java.util.Map;
import org.objectweb.asm.ClassReader;
import org.objectweb.asm.tree.ClassNode;

/** Mods with whole numbers for versions, of which only the first number of a wanted one counts, and the classes on the test's own class path. */
final class FakeMods implements InstalledMods {
    private final Path configFolder;
    private final Map<String, Integer> versions = new HashMap<>();

    FakeMods(Path configFolder) {
        this.configFolder = configFolder;
    }

    FakeMods with(String modId, int version) {
        versions.put(modId, version);
        return this;
    }

    @Override
    public boolean isInstalled(String modId) {
        return versions.containsKey(modId);
    }

    @Override
    public boolean isAtLeast(String modId, String version) {
        return versions.getOrDefault(modId, -1) >= Integer.parseInt(version.split("\\.")[0]);
    }

    @Override
    public ClassNode readClass(String name) throws IOException {
        try (InputStream bytes = FakeMods.class.getClassLoader().getResourceAsStream(name.replace('.', '/') + ".class")) {
            if (bytes == null) {
                return null;
            }
            ClassNode node = new ClassNode();
            new ClassReader(bytes).accept(node, 0);
            return node;
        }
    }

    @Override
    public Path configFolder() {
        return configFolder;
    }
}
