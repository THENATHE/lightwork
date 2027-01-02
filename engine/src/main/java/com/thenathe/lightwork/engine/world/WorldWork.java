package com.thenathe.lightwork.engine.world;

import com.thenathe.lightwork.engine.world.block.SturdyFaces;
import com.thenathe.lightwork.engine.world.structure.IdleTemplates;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerLifecycleEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;

/** What the world's rows do at fixed moments. */
public final class WorldWork {
    private static final int TICKS_BETWEEN_SWEEPS = 1200;

    private WorldWork() {
    }

    /** From the entrypoint, on a server and in the game. */
    public static void register() {
        ServerLifecycleEvents.SERVER_STARTING.register(server -> SturdyFaces.forget());
        ServerTickEvents.END_SERVER_TICK.register(server -> {
            if (server.getTickCount() % TICKS_BETWEEN_SWEEPS == 0 && WorldRows.STRUCTURES.isActive()
                    && server.getStructureTemplateManager() instanceof IdleTemplates templates) {
                templates.lightwork$dropIdle();
            }
        });
    }
}
