package com.thenathe.lightwork.engine.mixin.server.network;

import com.thenathe.lightwork.engine.network.share.SharedChunks;
import java.util.function.BooleanSupplier;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.players.PlayerList;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(MinecraftServer.class)
abstract class SendChunksMixin {
    @Shadow
    public abstract PlayerList getPlayerList();

    @Inject(method = "tickChildren", at = @At(value = "INVOKE", target = "Lnet/minecraft/server/network/PlayerChunkSender;sendNextChunks(Lnet/minecraft/server/level/ServerPlayer;)V"))
    private void lightwork$startSharing(BooleanSupplier haveTime, CallbackInfo callback) {
        SharedChunks.open(getPlayerList().getPlayers().size());
    }

    @Inject(method = "tickChildren", at = @At("TAIL"))
    private void lightwork$stopSharing(BooleanSupplier haveTime, CallbackInfo callback) {
        SharedChunks.close();
    }
}
