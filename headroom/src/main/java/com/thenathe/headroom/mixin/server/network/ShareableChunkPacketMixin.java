package com.thenathe.headroom.mixin.server.network;

import com.thenathe.headroom.network.share.ShareablePacket;
import com.thenathe.headroom.network.share.SharedBytes;
import com.thenathe.headroom.network.share.Sharing;
import net.minecraft.network.protocol.common.ClientboundCustomPayloadPacket;
import net.minecraft.network.protocol.game.ClientboundLevelChunkWithLightPacket;
import net.minecraft.network.protocol.game.ClientboundLightUpdatePacket;
import net.minecraft.network.protocol.game.ClientboundSectionBlocksUpdatePacket;
import org.jspecify.annotations.Nullable;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;

/** Chunks in our own form are in the packet for mods' data. Nobody asks to share anything else that comes in one. */
@Mixin({ClientboundLevelChunkWithLightPacket.class, ClientboundLightUpdatePacket.class, ClientboundSectionBlocksUpdatePacket.class,
        ClientboundCustomPayloadPacket.class})
abstract class ShareableChunkPacketMixin implements ShareablePacket {
    @Unique
    private @Nullable SharedBytes headroom$sharedBytes;

    @Override
    public void headroom$share(Sharing sharing) {
        if (headroom$sharedBytes == null) {
            headroom$sharedBytes = new SharedBytes(sharing);
        }
    }

    @Override
    public @Nullable SharedBytes headroom$sharedBytes() {
        return headroom$sharedBytes;
    }
}
