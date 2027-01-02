package com.thenathe.lightwork.engine.mixin.client;

import net.minecraft.client.renderer.LevelRenderer;
import net.minecraft.gizmos.SimpleGizmoCollector;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

@Mixin(LevelRenderer.class)
public interface LevelGizmosAccessor {
    @Accessor("renderThreadGizmos")
    SimpleGizmoCollector lightwork$renderThreadGizmos();
}
