package com.thenathe.lightwork.engine.network;

import com.thenathe.lightwork.engine.network.link.ChunkLink;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerLifecycleEvents;

/** What the network's rows do at fixed moments. */
public final class NetworkWork {
    private NetworkWork() {
    }

    /** From the entrypoint, on a server and in the game. */
    public static void register() {
        ChunkLink.register();
        ServerLifecycleEvents.SERVER_STOPPED.register(server -> JoinPackets.REGISTRIES.forget());
    }
}
