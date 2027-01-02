package com.thenathe.lightwork.engine.mixin.client;

import com.mojang.blaze3d.pipeline.RenderPipeline;
import com.thenathe.lightwork.engine.client.CountedUse;
import com.thenathe.lightwork.engine.client.UsedShaders;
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
    private boolean lightwork$isUsed;

    @Override
    public void lightwork$use() {
        if (!lightwork$isUsed) {
            lightwork$isUsed = true;
            UsedShaders.used(location);
        }
    }
}
