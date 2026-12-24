package com.thenathe.headroom.network.link;

import java.util.List;
import net.minecraft.network.protocol.Packet;
import org.jspecify.annotations.Nullable;

/** What {@link ChunkLink} made of a chunk that several players get, kept with the game's packet for the others. */
public final class SharedForm {
    @Nullable List<byte[]> pieces;
    @Nullable Packet<?> whole;
}
