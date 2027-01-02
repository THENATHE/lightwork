package com.thenathe.lightwork.engine.mixin.server.network;

import com.thenathe.lightwork.engine.network.NetworkRows;
import com.thenathe.lightwork.engine.network.share.ShareablePacket;
import com.thenathe.lightwork.engine.network.share.Sharing;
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
    private void lightwork$shareWithAll(List<ServerPlayer> players, Packet<?> packet, CallbackInfo callback) {
        if (players.size() > 1 && packet instanceof ShareablePacket shareable && NetworkRows.SHARED_CHUNKS.isActive()) {
            shareable.lightwork$share(Sharing.CHUNKS);
        }
    }
}
