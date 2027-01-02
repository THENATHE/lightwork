package com.thenathe.lightwork.engine.network.client;

import com.thenathe.lightwork.engine.network.NetworkRows;
import com.thenathe.lightwork.engine.network.link.ChunkPayload;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;

/** Tells servers which of our packets this game reads. Fabric does that for every kind that has a receiver. */
public final class ChunkLinkClient {
    private ChunkLinkClient() {
    }

    /** The receivers have nothing to do, as a chunk is turned back into the game's packet on its way here. */
    public static void register() {
        if (NetworkRows.CHUNK_LINK.isActive()) {
            ClientPlayNetworking.registerGlobalReceiver(ChunkPayload.WHOLE, (chunk, context) -> { });
            ClientPlayNetworking.registerGlobalReceiver(ChunkPayload.FORMER_WHOLE, (chunk, context) -> { });
        }
        if (NetworkRows.CHUNK_CACHE.isActive()) {
            ClientPlayNetworking.registerGlobalReceiver(ChunkPayload.IN_PIECES, (chunk, context) -> { });
            ClientPlayNetworking.registerGlobalReceiver(ChunkPayload.FORMER_IN_PIECES, (chunk, context) -> { });
        }
    }
}
