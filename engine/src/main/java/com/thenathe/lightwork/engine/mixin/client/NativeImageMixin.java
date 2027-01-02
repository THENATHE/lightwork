package com.thenathe.lightwork.engine.mixin.client;

import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.mojang.blaze3d.platform.NativeImage;
import com.mojang.jtracy.MemoryPool;
import com.thenathe.lightwork.engine.client.SpritePixels;
import java.util.zip.Deflater;
import org.jspecify.annotations.Nullable;
import org.lwjgl.stb.STBImage;
import org.lwjgl.system.MemoryUtil;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Mutable;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * Whoever reads or changes pixels comes past one of the methods below first. An image goes from read to unread to packed, one
 * step at a time and at least 15 seconds apart, so nobody is still at work on it when its memory goes.
 */
@Mixin(NativeImage.class)
abstract class NativeImageMixin implements SpritePixels.Image {
    /** Any image that isn't a sprite's, and one whose memory somebody may have kept the address of. */
    @Unique private static final int LIGHTWORK$NEVER_PACKED = 0;
    @Unique private static final int LIGHTWORK$READ = 1;
    @Unique private static final int LIGHTWORK$UNREAD = 2;
    @Unique private static final int LIGHTWORK$PACKED = 3;

    @Shadow @Final private static MemoryPool MEMORY_POOL;
    @Shadow @Final private long size;
    @Shadow @Final @Mutable private boolean useStbFree;
    @Shadow private long pixels;
    /** Changes only while this image is locked. */
    @Unique private volatile int lightwork$state;
    @Unique private byte @Nullable [] lightwork$packed;

    @Override
    public synchronized void lightwork$packWhenUnused() {
        if (lightwork$state == LIGHTWORK$NEVER_PACKED) {
            lightwork$state = LIGHTWORK$READ;
        }
    }

    @Override
    public long lightwork$packIfUnused(Deflater deflater) {
        if (lightwork$state != LIGHTWORK$READ && lightwork$state != LIGHTWORK$UNREAD) {
            return 0;
        }
        synchronized (this) {
            if (pixels == 0) {
                return 0;
            }
            if (lightwork$state == LIGHTWORK$READ) {
                lightwork$state = LIGHTWORK$UNREAD;
                return 0;
            }
            byte[] packed = SpritePixels.pack(MemoryUtil.memByteBuffer(pixels, Math.toIntExact(size)), deflater);
            if (packed == null) {
                lightwork$state = LIGHTWORK$NEVER_PACKED;
                return 0;
            }
            lightwork$packed = packed;
            lightwork$state = LIGHTWORK$PACKED;
            if (useStbFree) {
                STBImage.nstbi_image_free(pixels);
            } else {
                MemoryUtil.nmemFree(pixels);
            }
            MEMORY_POOL.free(pixels);
            pixels = 0;
            return size - packed.length;
        }
    }

    @Unique
    private void lightwork$unpack(int nextState) {
        if (lightwork$state == LIGHTWORK$NEVER_PACKED || lightwork$state == nextState) {
            return;
        }
        synchronized (this) {
            if (lightwork$state == LIGHTWORK$PACKED) {
                long address = MemoryUtil.nmemAllocChecked(size);
                SpritePixels.unpack(lightwork$packed, MemoryUtil.memByteBuffer(address, Math.toIntExact(size)));
                MEMORY_POOL.malloc(address, (int) size);
                useStbFree = false;
                pixels = address;
                lightwork$packed = null;
                SpritePixels.noteReadAgain();
            }
            lightwork$state = nextState;
        }
    }

    @Inject(method = "checkAllocated", at = @At("HEAD"))
    private void lightwork$unpackToRead(CallbackInfo callback) {
        lightwork$unpack(LIGHTWORK$READ);
    }

    @Inject(method = "getLuminanceOrAlpha", at = @At("HEAD"))
    private void lightwork$unpackToReadOne(CallbackInfoReturnable<Byte> callback) {
        lightwork$unpack(LIGHTWORK$READ);
    }

    @Inject(method = {"getPointer", "getPixelBytes"}, at = @At("HEAD"))
    private void lightwork$unpackForGood(CallbackInfoReturnable<?> callback) {
        lightwork$unpack(LIGHTWORK$NEVER_PACKED);
    }

    @Inject(method = "isClosed", at = @At("HEAD"), cancellable = true)
    private void lightwork$isOnlyPacked(CallbackInfoReturnable<Boolean> callback) {
        if (lightwork$state == LIGHTWORK$PACKED) {
            callback.setReturnValue(false);
        }
    }

    @WrapMethod(method = "close")
    private void lightwork$closePacked(Operation<Void> original) {
        if (lightwork$state == LIGHTWORK$NEVER_PACKED) {
            original.call();
            return;
        }
        synchronized (this) {
            lightwork$state = LIGHTWORK$NEVER_PACKED;
            lightwork$packed = null;
            original.call();
        }
    }
}
