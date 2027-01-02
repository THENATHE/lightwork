package com.thenathe.lightwork.engine.core;

import java.io.IOException;
import java.nio.file.Path;
import org.jspecify.annotations.Nullable;
import org.objectweb.asm.tree.ClassNode;

/** What {@link StandDown} rules can look at. Fabric Loader's answers in the game, made up ones in tests. */
public interface InstalledMods {
    boolean isInstalled(String modId);

    /** Whether the mod is installed in this version or a newer one. */
    boolean isAtLeast(String modId, String version);

    /** A class as it is in its jar, without loading it, or null if there is none. {@code name} has dots. */
    @Nullable ClassNode readClass(String name) throws IOException;

    /** The folder with every mod's config files. */
    Path configFolder();
}
