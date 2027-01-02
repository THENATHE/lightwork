package com.thenathe.lightwork.engine.mixin.client;

import com.thenathe.lightwork.api.VulkanOnly;
import com.thenathe.lightwork.engine.client.WorkerThreads;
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
    private void lightwork$hurryWhileLoading(Minecraft client, ReloadInstance reload, Consumer<Optional<Throwable>> onFinish, boolean fadeIn, CallbackInfo callback) {
        if (!VulkanOnly.switchedOff()) {
            WorkerThreads.loading(reload.done());
        }
    }
}
