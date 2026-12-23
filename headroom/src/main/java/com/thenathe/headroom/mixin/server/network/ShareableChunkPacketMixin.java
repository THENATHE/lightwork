package com.thenathe.headroom.mixin.server.network;

import com.thenathe.headroom.core.Optimization;
import com.thenathe.headroom.network.share.ShareablePacket;
import com.thenathe.headroom.network.share.SharedBytes;
import net.minecraft.network.protocol.game.ClientboundLevelChunkWithLightPacket;
import net.minecraft.network.protocol.game.ClientboundLightUpdatePacket;
import net.minecraft.network.protocol.game.ClientboundSectionBlocksUpdatePacket;
import org.jspecify.annotations.Nullable;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;

@Mixin({ClientboundLevelChunkWithLightPacket.class, ClientboundLightUpdatePacket.class, ClientboundSectionBlocksUpdatePacket.class})
abstract class ShareableChunkPacketMixin implements ShareablePacket {
    @Unique
    private @Nullable SharedBytes headroom$sharedBytes;

    @Override
    public void headroom$share(Optimization row) {
        if (headroom$sharedBytes == null) {
            headroom$sharedBytes = new SharedBytes(row);
        }
    }

    @Override
    public @Nullable SharedBytes headroom$sharedBytes() {
        return headroom$sharedBytes;
    }
}
