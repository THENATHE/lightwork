package com.thenathe.lightwork.engine.mixin.entity;

import net.minecraft.client.renderer.rendertype.RenderSetup;
import net.minecraft.client.renderer.rendertype.RenderType;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

@Mixin(RenderType.class)
public interface SheetedRenderTypeAccessor {
    @Accessor("state")
    RenderSetup lightwork$sheetSetup();

    @Accessor("name")
    String lightwork$name();
}
