package com.thenathe.litelights.mixin.lightpost;

import net.minecraft.client.renderer.item.ItemStackRenderState;
import net.minecraft.client.resources.model.geometry.ItemQuads;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

@Mixin(ItemStackRenderState.LayerRenderState.class)
interface LayerQuadsAccessor {
    @Accessor("quads")
    ItemQuads litelights$quads();
}
