package com.thenathe.headroom.mixin.client;

import com.thenathe.headroom.client.StartupRows;
import com.thenathe.headroom.client.WorkerThreads;
import com.thenathe.litelights.api.VulkanOnly;
import java.util.Optional;
import java.util.function.Consumer;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.LoadingOverlay;
import net.minecraft.server.packs.resources.ReloadInstance;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(LoadingOverlay.class)
abstract class WorkerThreadsLoadingMixin {
    @Inject(method = "<init>", at = @At("RETURN"))
    private void headroom$hurryWhileLoading(Minecraft client, ReloadInstance reload, Consumer<Optional<Throwable>> onFinish, boolean fadeIn, CallbackInfo callback) {
        if (!VulkanOnly.switchedOff() && StartupRows.WORKER_PRIORITY.isActive()) {
            WorkerThreads.loading(reload.done());
        }
    }
}
