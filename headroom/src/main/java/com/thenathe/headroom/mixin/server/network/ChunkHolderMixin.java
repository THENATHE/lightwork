package com.thenathe.headroom.mixin.server.network;

import com.thenathe.headroom.network.NetworkRows;
import com.thenathe.headroom.network.share.ShareablePacket;
import com.thenathe.headroom.network.share.Sharing;
import java.util.List;
import net.minecraft.network.protocol.Packet;
import net.minecraft.server.level.ChunkHolder;
import net.minecraft.server.level.ServerPlayer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(ChunkHolder.class)
abstract class ChunkHolderMixin {
    @Inject(method = "broadcast", at = @At("HEAD"))
    private void headroom$shareWithAll(List<ServerPlayer> players, Packet<?> packet, CallbackInfo callback) {
        if (players.size() > 1 && packet instanceof ShareablePacket shareable && NetworkRows.SHARED_CHUNKS.isActive()) {
            shareable.headroom$share(Sharing.CHUNKS);
        }
    }
}
