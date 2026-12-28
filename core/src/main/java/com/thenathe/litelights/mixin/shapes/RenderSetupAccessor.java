package com.thenathe.litelights.mixin.shapes;

import java.util.Map;
import net.minecraft.client.renderer.rendertype.RenderSetup;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

@Mixin(RenderSetup.class)
public interface RenderSetupAccessor {
    /** Each is a {@link TextureBindingAccessor}, by the name of its sampler. */
    @Accessor("textures")
    Map<String, ?> litelights$textures();
}
