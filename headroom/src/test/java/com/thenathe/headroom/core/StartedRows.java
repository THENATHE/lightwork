package com.thenathe.headroom.core;

import java.nio.file.Path;
import java.util.Set;

/** The rows as a client starts them, for tests outside this package. */
public final class StartedRows {
    private StartedRows() {
    }

    public static HeadroomCore withMods(Path folder, String... modIds) {
        FakeMods mods = new FakeMods(folder);
        for (String modId : modIds) {
            mods.with(modId, 1);
        }
        HeadroomCore core = new HeadroomCore(mods, true, Set.of());
        Rows.registerAll(core);
        return core;
    }
}
