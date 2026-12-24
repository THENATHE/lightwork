package com.thenathe.headroom.mixin.meshterrain;

import net.caffeinemc.mods.sodium.client.gpu.device.batch.MultiDrawBatch;
import net.caffeinemc.mods.sodium.client.render.chunk.DefaultChunkRenderer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Invoker;

@Mixin(DefaultChunkRenderer.class)
public interface DefaultChunkRendererAccessor {
    /** Puts the draws of one section into the batch, those of the directions in {@code facings}. */
    @Invoker("addSharedIndexedDrawCommands")
    static void headroom$addDraws(MultiDrawBatch batch, long section, int facings) {
        throw new AssertionError();
    }
}
