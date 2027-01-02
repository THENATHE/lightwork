package com.thenathe.lightwork.engine.mixin.server.network;

import com.thenathe.lightwork.engine.network.share.ShareablePacket;
import com.thenathe.lightwork.engine.network.share.SharedBytes;
import com.thenathe.lightwork.engine.network.share.Sharing;
import net.minecraft.network.protocol.game.ClientboundEntityPositionSyncPacket;
import net.minecraft.network.protocol.game.ClientboundMoveEntityPacket;
import net.minecraft.network.protocol.game.ClientboundRotateHeadPacket;
import net.minecraft.network.protocol.game.ClientboundSetEntityMotionPacket;
import org.jspecify.annotations.Nullable;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;

/** Where mobs are and look, which has nothing in it that could be different for one player. */
@Mixin({ClientboundEntityPositionSyncPacket.class, ClientboundMoveEntityPacket.class, ClientboundRotateHeadPacket.class, ClientboundSetEntityMotionPacket.class})
abstract class ShareableEntityPacketMixin implements ShareablePacket {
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
