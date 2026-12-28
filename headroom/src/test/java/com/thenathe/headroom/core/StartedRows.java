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
        return start(mods, Set.of());
    }

    /** As with {@code -Dheadroom.off=} and these ids. */
    public static HeadroomCore withSwitchedOff(Path folder, String... ids) {
        return start(new FakeMods(folder), Set.of(ids));
    }

    private static HeadroomCore start(FakeMods mods, Set<String> switchedOff) {
        HeadroomCore core = new HeadroomCore(mods, true, switchedOff);
        Rows.registerAll(core);
        return core;
    }
}
