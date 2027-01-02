package com.thenathe.lightwork.engine.mixin.client;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.llamalad7.mixinextras.sugar.Local;
import com.thenathe.lightwork.engine.client.ParallelMipmaps;
import com.thenathe.lightwork.engine.client.StartupRows;
import java.util.Map;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.Executor;
import net.minecraft.client.renderer.texture.SpriteLoader;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import net.minecraft.resources.Identifier;
import org.jspecify.annotations.Nullable;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

@Mixin(SpriteLoader.class)
abstract class AtlasMipmapsMixin {
    /** Null leaves the work to the handler below, which knows the size and the textures. */
    @WrapOperation(method = "stitch", at = @At(value = "INVOKE",
            target = "Ljava/util/concurrent/CompletableFuture;runAsync(Ljava/lang/Runnable;Ljava/util/concurrent/Executor;)Ljava/util/concurrent/CompletableFuture;"))
    private @Nullable CompletableFuture<Void> lightwork$holdBack(Runnable work, Executor executor, Operation<CompletableFuture<Void>> original) {
        return StartupRows.MIPMAPS.isActive() ? null : original.call(work, executor);
    }

    @WrapOperation(method = "stitch", at = @At(value = "NEW",
            target = "(IIILnet/minecraft/client/renderer/texture/TextureAtlasSprite;Ljava/util/Map;Ljava/util/concurrent/CompletableFuture;)Lnet/minecraft/client/renderer/texture/SpriteLoader$Preparations;"))
    private SpriteLoader.Preparations lightwork$makeInParts(int width, int height, int mipLevel, TextureAtlasSprite missing,
                                                            Map<Identifier, TextureAtlasSprite> sprites, @Nullable CompletableFuture<Void> work,
                                                            Operation<SpriteLoader.Preparations> original, @Local(argsOnly = true) Executor executor) {
        CompletableFuture<Void> mipmaps = work == null ? ParallelMipmaps.make(sprites.values(), mipLevel, executor) : work;
        return original.call(width, height, mipLevel, missing, sprites, mipmaps);
    }
}
