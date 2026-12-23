package com.thenathe.headroom.server;

import com.thenathe.headroom.server.items.ItemRest;
import com.thenathe.headroom.server.saves.PlayerFiles;
import com.thenathe.headroom.server.structure.StructureSearches;
import com.thenathe.headroom.world.WorldRows;

/** What the server's rows do at fixed moments, such as the end of a tick. */
public final class ServerWork {
    private ServerWork() {
    }

    /** From the entrypoint. A row that wasn't patched when the game started has nothing to do before the next start. */
    public static void register() {
        if (ServerRows.STRUCTURE_SEARCH.isActive()) {
            StructureSearches.register();
        }
        if (ServerRows.PLAYER_SAVES.isActive()) {
            PlayerFiles.register();
        }
        if (ServerRows.RESTING_ITEMS.isActive() || WorldRows.RESTING_TNT.isActive()) {
            ItemRest.register();
        }
    }
}
