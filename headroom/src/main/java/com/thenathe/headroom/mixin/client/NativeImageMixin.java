package com.thenathe.headroom.mixin.client;

import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.mojang.blaze3d.platform.NativeImage;
import com.mojang.jtracy.MemoryPool;
import com.thenathe.headroom.client.SpritePixels;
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
    @Unique private static final int HEADROOM$NEVER_PACKED = 0;
    @Unique private static final int HEADROOM$READ = 1;
    @Unique private static final int HEADROOM$UNREAD = 2;
    @Unique private static final int HEADROOM$PACKED = 3;

    @Shadow @Final private static MemoryPool MEMORY_POOL;
    @Shadow @Final private long size;
    @Shadow @Final @Mutable private boolean useStbFree;
    @Shadow private long pixels;
    /** Changes only while this image is locked. */
    @Unique private volatile int headroom$state;
    @Unique private byte @Nullable [] headroom$packed;

    @Override
    public synchronized void headroom$packWhenUnused() {
        if (headroom$state == HEADROOM$NEVER_PACKED) {
            headroom$state = HEADROOM$READ;
        }
    }

    @Override
    public long headroom$packIfUnused(Deflater deflater) {
        if (headroom$state != HEADROOM$READ && headroom$state != HEADROOM$UNREAD) {
            return 0;
        }
        synchronized (this) {
            if (pixels == 0) {
                return 0;
            }
            if (headroom$state == HEADROOM$READ) {
                headroom$state = HEADROOM$UNREAD;
                return 0;
            }
            byte[] packed = SpritePixels.pack(MemoryUtil.memByteBuffer(pixels, Math.toIntExact(size)), deflater);
            if (packed == null) {
                headroom$state = HEADROOM$NEVER_PACKED;
                return 0;
            }
            headroom$packed = packed;
            headroom$state = HEADROOM$PACKED;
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
    private void headroom$unpack(int nextState) {
        if (headroom$state == HEADROOM$NEVER_PACKED || headroom$state == nextState) {
            return;
        }
        synchronized (this) {
            if (headroom$state == HEADROOM$PACKED) {
                long address = MemoryUtil.nmemAllocChecked(size);
                SpritePixels.unpack(headroom$packed, MemoryUtil.memByteBuffer(address, Math.toIntExact(size)));
                MEMORY_POOL.malloc(address, (int) size);
                useStbFree = false;
                pixels = address;
                headroom$packed = null;
                SpritePixels.noteReadAgain();
            }
            headroom$state = nextState;
        }
    }

    @Inject(method = "checkAllocated", at = @At("HEAD"))
    private void headroom$unpackToRead(CallbackInfo callback) {
        headroom$unpack(HEADROOM$READ);
    }

    @Inject(method = "getLuminanceOrAlpha", at = @At("HEAD"))
    private void headroom$unpackToReadOne(CallbackInfoReturnable<Byte> callback) {
        headroom$unpack(HEADROOM$READ);
    }

    @Inject(method = {"getPointer", "getPixelBytes"}, at = @At("HEAD"))
    private void headroom$unpackForGood(CallbackInfoReturnable<?> callback) {
        headroom$unpack(HEADROOM$NEVER_PACKED);
    }

    @Inject(method = "isClosed", at = @At("HEAD"), cancellable = true)
    private void headroom$isOnlyPacked(CallbackInfoReturnable<Boolean> callback) {
        if (headroom$state == HEADROOM$PACKED) {
            callback.setReturnValue(false);
        }
    }

    @WrapMethod(method = "close")
    private void headroom$closePacked(Operation<Void> original) {
        if (headroom$state == HEADROOM$NEVER_PACKED) {
            original.call();
            return;
        }
        synchronized (this) {
            headroom$state = HEADROOM$NEVER_PACKED;
            headroom$packed = null;
            original.call();
        }
    }
}
