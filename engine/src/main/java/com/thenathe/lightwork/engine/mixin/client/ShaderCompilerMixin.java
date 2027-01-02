package com.thenathe.lightwork.engine.mixin.client;

import com.mojang.blaze3d.pipeline.GlslCompiler;
import com.thenathe.lightwork.engine.client.IdleCompilers;
import it.unimi.dsi.fastutil.longs.LongArrayList;
import org.lwjgl.util.shaderc.Shaderc;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** The game takes and returns compilers under the lock of this object, and one that is taken is not in the list. */
@Mixin(GlslCompiler.class)
abstract class ShaderCompilerMixin implements IdleCompilers.Pool {
    @Shadow
    @Final
    private LongArrayList compilers;

    @Unique
    private long lightwork$lastUse;

    @Inject(method = "<init>", at = @At("TAIL"))
    private void lightwork$opened(CallbackInfo callback) {
        lightwork$lastUse = System.nanoTime();
        IdleCompilers.opened(this);
    }

    @Inject(method = "close", at = @At("HEAD"))
    private void lightwork$closed(CallbackInfo callback) {
        IdleCompilers.closed(this);
    }

    @Inject(method = "acquireCompiler", at = @At("HEAD"))
    private void lightwork$noteTaking(CallbackInfoReturnable<Long> callback) {
        lightwork$lastUse = System.nanoTime();
    }

    @Inject(method = "releaseCompiler", at = @At("HEAD"))
    private void lightwork$noteReturn(CallbackInfo callback) {
        lightwork$lastUse = System.nanoTime();
    }

    @Override
    public synchronized int lightwork$freeIdleSince(long time) {
        if (compilers.isEmpty() || lightwork$lastUse - time > 0) {
            return 0;
        }
        int count = compilers.size();
        compilers.forEach(Shaderc::shaderc_compiler_release);
        compilers.clear();
        return count;
    }
}
