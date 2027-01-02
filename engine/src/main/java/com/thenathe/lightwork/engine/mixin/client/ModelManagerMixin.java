package com.thenathe.lightwork.engine.mixin.client;

import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.thenathe.lightwork.engine.client.LateModels;
import com.thenathe.lightwork.engine.client.StartupRows;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.Executor;
import net.minecraft.client.model.geom.EntityModelSet;
import net.minecraft.client.renderer.block.BlockStateModelSet;
import net.minecraft.client.resources.model.ModelManager;
import net.minecraft.server.packs.resources.PreparableReloadListener;
import org.jspecify.annotations.Nullable;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(ModelManager.class)
abstract class ModelManagerMixin {
    @Shadow private EntityModelSet entityModelSet;
    @Shadow private @Nullable BlockStateModelSet blockStateModelSet;
    @Unique private CompletableFuture<EntityModelSet> lightwork$entityModels;

    @WrapMethod(method = "reload")
    private CompletableFuture<Void> lightwork$loadBehindTitle(PreparableReloadListener.SharedState state, Executor workers,
                                                              PreparableReloadListener.PreparationBarrier barrier, Executor renderThread,
                                                              Operation<CompletableFuture<Void>> original) {
        if (blockStateModelSet != null || !StartupRows.LATE_MODELS.isActive()) {
            return original.call(state, workers, barrier, renderThread);
        }
        // creatures and block entities get their renderers on the loading screen, and those need the entity models
        return LateModels.start(barrier, renderThread, (ownBarrier, lastStep) -> original.call(state, workers, ownBarrier, lastStep),
                () -> entityModelSet = lightwork$entityModels.join());
    }

    @ModifyExpressionValue(method = "reload", at = @At(value = "INVOKE", ordinal = 0,
            target = "Ljava/util/concurrent/CompletableFuture;supplyAsync(Ljava/util/function/Supplier;Ljava/util/concurrent/Executor;)Ljava/util/concurrent/CompletableFuture;"))
    private CompletableFuture<EntityModelSet> lightwork$keepEntityModels(CompletableFuture<EntityModelSet> models) {
        lightwork$entityModels = models;
        return models;
    }

    @Inject(method = {"getItemModel", "getItemProperties", "getBlockStateModelSet", "getBlockModelSet", "getFluidStateModelSet", "requiresRender"},
            at = @At("HEAD"))
    private void lightwork$waitForModels(CallbackInfoReturnable<?> callback) {
        LateModels.need();
    }
}
