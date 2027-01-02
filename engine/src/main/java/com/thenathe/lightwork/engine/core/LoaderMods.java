package com.thenathe.lightwork.engine.core;

import java.io.IOException;
import java.io.InputStream;
import java.nio.file.Path;
import java.util.Set;
import net.fabricmc.loader.api.FabricLoader;
import net.fabricmc.loader.api.Version;
import net.fabricmc.loader.api.VersionParsingException;
import org.jspecify.annotations.Nullable;
import org.objectweb.asm.ClassReader;
import org.objectweb.asm.tree.ClassNode;

/**
 * The mods Fabric Loader found. For tests, {@code -Dlightwork.engine.qa.pretendInstalled=blindspot,krypton} adds some that are not
 * there, in a version newer than any.
 */
final class LoaderMods implements InstalledMods {
    private final Set<String> pretended = SystemLists.read("lightwork.engine.qa.pretendInstalled");

    @Override
    public boolean isInstalled(String modId) {
        return pretended.contains(modId) || FabricLoader.getInstance().isModLoaded(modId);
    }

    @Override
    public boolean isAtLeast(String modId, String version) {
        if (pretended.contains(modId)) {
            return true;
        }
        return FabricLoader.getInstance().getModContainer(modId).map(mod -> {
            try {
                return mod.getMetadata().getVersion().compareTo(Version.parse(version)) >= 0;
            } catch (VersionParsingException problem) {
                throw new IllegalArgumentException(problem);
            }
        }).orElse(false);
    }

    @Override
    public @Nullable ClassNode readClass(String name) throws IOException {
        try (InputStream bytes = LoaderMods.class.getClassLoader().getResourceAsStream(name.replace('.', '/') + ".class")) {
            if (bytes == null) {
                return null;
            }
            ClassNode node = new ClassNode();
            new ClassReader(bytes).accept(node, ClassReader.SKIP_DEBUG | ClassReader.SKIP_FRAMES);
            return node;
        }
    }

    @Override
    public Path configFolder() {
        return FabricLoader.getInstance().getConfigDir();
    }
}
