package com.thenathe.lightwork.engine.mixin.server.saves;

import com.thenathe.lightwork.engine.server.saves.PlayerFiles;
import net.minecraft.server.MinecraftServer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(MinecraftServer.class)
abstract class MinecraftServerMixin {
    /** The server's stop and {@code /save-all flush} come through here after the players, and wait for everything to be on the disk. */
    @Inject(method = "saveAllChunks", at = @At("HEAD"))
    private void lightwork$waitForPlayers(boolean isSilent, boolean flush, boolean force, CallbackInfoReturnable<Boolean> info) {
        if (flush) {
            PlayerFiles.finish();
        }
    }
}
