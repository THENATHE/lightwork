package com.thenathe.lightwork.engine.mixin.server.network;

import com.thenathe.lightwork.engine.network.NetworkRows;
import com.thenathe.lightwork.engine.network.share.ShareablePacket;
import com.thenathe.lightwork.engine.network.share.Sharing;
import java.util.Set;
import net.minecraft.network.protocol.Packet;
import net.minecraft.server.network.ServerPlayerConnection;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(targets = "net.minecraft.server.level.ChunkMap$TrackedEntity")
abstract class TrackedEntityMixin {
    @Shadow
    @Final
    private Set<ServerPlayerConnection> seenBy;

    @Inject(method = "sendToTrackingPlayers", at = @At("HEAD"))
    private void lightwork$shareWithAll(Packet<?> packet, CallbackInfo callback) {
        if (seenBy.size() > 1 && packet instanceof ShareablePacket shareable && NetworkRows.SHARED_ENTITY_PACKETS.isActive()) {
            shareable.lightwork$share(Sharing.ENTITIES);
        }
    }
}
