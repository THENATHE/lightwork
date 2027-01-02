package com.thenathe.lightwork.engine.network.share;

import com.thenathe.lightwork.engine.core.CheckMode;
import com.thenathe.lightwork.engine.core.Counter;
import com.thenathe.lightwork.engine.network.NetworkRows;
import java.util.IdentityHashMap;
import java.util.Map;
import java.util.function.Supplier;
import net.minecraft.network.protocol.game.ClientboundLevelChunkWithLightPacket;
import net.minecraft.world.level.chunk.LevelChunk;

/**
 * The chunks that were sent in this tick. The server sends chunks to one player after the other at the end of a tick, when
 * nothing changes any more, so that all who get the same chunk can be sent the same packet. Only used on the server's thread.
 */
public final class SharedChunks {
    private static final Counter MADE = Counter.of("network.shared_chunks.made");
    private static final Counter SHARED = Counter.of("network.shared_chunks.shared");
    private static final Map<LevelChunk, ClientboundLevelChunkWithLightPacket> SENT = new IdentityHashMap<>();
    private static boolean isOpen;

    private SharedChunks() {
    }

    /** With a single player there is nobody to share with. */
    public static void open(int players) {
        isOpen = players > 1 && NetworkRows.SHARED_CHUNKS.isActive();
    }

    public static void close() {
        isOpen = false;
        SENT.clear();
    }

    public static ClientboundLevelChunkWithLightPacket get(LevelChunk chunk, Supplier<ClientboundLevelChunkWithLightPacket> make) {
        if (!isOpen) {
            return make.get();
        }
        ClientboundLevelChunkWithLightPacket sent = SENT.get(chunk);
        if (sent == null) {
            MADE.add();
            sent = make.get();
            ((ShareablePacket) (Object) sent).lightwork$share(Sharing.CHUNKS);
            SENT.put(chunk, sent);
            return sent;
        }
        SHARED.add();
        if (CheckMode.isOn()) {
            // light is worked out on another thread, and a change is sent to everyone on its own
            return CheckMode.compare(NetworkRows.SHARED_CHUNKS, "the blocks of a chunk", sent, make,
                    (ours, fresh) -> ours.chunkData().getReadBuffer().equals(fresh.chunkData().getReadBuffer()));
        }
        return sent;
    }
}
