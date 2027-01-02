package com.thenathe.lightwork.engine.mixin.server.network;

import com.thenathe.lightwork.engine.network.share.ShareablePacket;
import com.thenathe.lightwork.engine.network.share.SharedBytes;
import com.thenathe.lightwork.engine.network.share.Sharing;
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
    private @Nullable SharedBytes lightwork$sharedBytes;

    @Override
    public void lightwork$share(Sharing sharing) {
        if (lightwork$sharedBytes == null) {
            lightwork$sharedBytes = new SharedBytes(sharing);
        }
    }

    @Override
    public @Nullable SharedBytes lightwork$sharedBytes() {
        return lightwork$sharedBytes;
    }
}
