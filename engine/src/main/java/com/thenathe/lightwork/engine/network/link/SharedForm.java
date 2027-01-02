package com.thenathe.lightwork.engine.network.link;

import java.util.List;
import net.minecraft.network.protocol.Packet;
import org.jspecify.annotations.Nullable;

/** What {@link ChunkLink} made of a chunk that several players get, kept with the game's packet for the others. */
public final class SharedForm {
    @Nullable List<byte[]> pieces;
    @Nullable Packet<?> whole;
    /** The same for games up to 2.2.3, whose type has another name. */
    @Nullable Packet<?> formerWhole;
}
