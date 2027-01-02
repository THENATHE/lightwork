package com.thenathe.lightwork.engine.mixin.client;

import com.thenathe.lightwork.engine.client.DetailHolder;
import net.minecraft.client.renderer.entity.state.EntityRenderState;
import net.minecraft.world.entity.Entity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;

@Mixin({Entity.class, EntityRenderState.class})
abstract class DetailHolderMixin implements DetailHolder {
    @Unique
    private byte lightwork$leftOut;

    @Override
    public byte lightwork$leftOut() {
        return lightwork$leftOut;
    }

    @Override
    public void lightwork$leaveOut(byte parts) {
        lightwork$leftOut = parts;
    }
}
