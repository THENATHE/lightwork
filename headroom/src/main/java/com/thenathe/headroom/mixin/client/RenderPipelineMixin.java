package com.thenathe.headroom.mixin.client;

import com.mojang.blaze3d.pipeline.RenderPipeline;
import com.thenathe.headroom.client.CountedUse;
import com.thenathe.headroom.client.UsedShaders;
import net.minecraft.resources.Identifier;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;

@Mixin(RenderPipeline.class)
abstract class RenderPipelineMixin implements CountedUse {
    @Shadow
    @Final
    private Identifier location;

    @Unique
    private boolean headroom$isUsed;

    @Override
    public void headroom$use() {
        if (!headroom$isUsed) {
            headroom$isUsed = true;
            UsedShaders.used(location);
        }
    }
}
