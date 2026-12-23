package com.thenathe.headroom.mixin.client;

import com.thenathe.headroom.client.DetailHolder;
import net.minecraft.client.renderer.entity.state.EntityRenderState;
import net.minecraft.world.entity.Entity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;

@Mixin({Entity.class, EntityRenderState.class})
abstract class DetailHolderMixin implements DetailHolder {
    @Unique
    private byte headroom$leftOut;

    @Override
    public byte headroom$leftOut() {
        return headroom$leftOut;
    }

    @Override
    public void headroom$leaveOut(byte parts) {
        headroom$leftOut = parts;
    }
}
