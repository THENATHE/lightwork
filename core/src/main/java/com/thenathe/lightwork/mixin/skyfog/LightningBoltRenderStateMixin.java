package com.thenathe.lightwork.mixin.skyfog;

import com.thenathe.lightwork.render.feature.lightning.BoltLife;
import net.minecraft.client.renderer.entity.state.LightningBoltRenderState;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;

/** Carries the bolt's life from extraction to drawing, for the branching bolt's flicker. */
@Mixin(LightningBoltRenderState.class)
abstract class LightningBoltRenderStateMixin implements BoltLife {
    @Unique
    private int lightwork$life;
    @Unique
    private float lightwork$partialTick;

    @Override
    public int lightwork$life() {
        return lightwork$life;
    }

    @Override
    public float lightwork$partialTick() {
        return lightwork$partialTick;
    }

    @Override
    public void lightwork$setLife(int life, float partialTick) {
        lightwork$life = life;
        lightwork$partialTick = partialTick;
    }
}
