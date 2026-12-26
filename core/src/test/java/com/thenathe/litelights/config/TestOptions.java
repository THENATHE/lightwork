package com.thenathe.litelights.config;

import com.google.gson.JsonObject;
import java.nio.file.Path;
import java.util.Set;

/** The options for tests of other packages. */
public final class TestOptions {
    private TestOptions() {
    }

    /** Before the first of them is named. */
    public static void load(Path folder) {
        if (!LiteLightsConfig.loaded()) {
            LiteLightsConfig.useFile(folder.resolve(LiteLightsConfig.FILE_NAME));
        }
        LiteLightsConfig.init();
    }

    /** Pretends that of the mods some settings need only these are there. */
    public static void installMods(String... ids) {
        RequiredMod.pretend(Set.of(ids)::contains);
    }

    /** Asks the loader for them again. */
    public static void forgetMods() {
        RequiredMod.pretend(null);
    }

    /** The English text of the settings and of everything else core shows. */
    public static JsonObject english() {
        return UnifiedConfig.english();
    }
}
