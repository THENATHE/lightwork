package com.thenathe.headroom.mixin.client;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.renderpearl.api.textures.FilterMode;
import com.mojang.renderpearl.api.textures.GpuSampler;
import com.mojang.renderpearl.api.textures.GpuTextureView;
import com.thenathe.headroom.client.ClientRows;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.render.TextureSetup;
import net.minecraft.client.renderer.state.gui.GlyphRenderState;
import org.joml.Matrix4f;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;

/** Two objects the game makes for each letter, though the letters of a text share them. */
@Mixin(GlyphRenderState.class)
abstract class GlyphStateMixin {
    @Unique
    private static final Matrix4f HEADROOM$POSE = new Matrix4f();

    @Unique
    private static TextureSetup headroom$lastSetup = TextureSetup.noTexture();

    @WrapOperation(method = "buildVertices", at = @At(value = "NEW", target = "()Lorg/joml/Matrix4f;"))
    private Matrix4f headroom$reusePose(Operation<Matrix4f> original) {
        return ClientRows.TEXT_CACHE.isActive() && RenderSystem.isOnRenderThread() ? HEADROOM$POSE.identity() : original.call();
    }

    @WrapOperation(method = "textureSetup", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/client/gui/render/TextureSetup;singleTextureWithLightmap(Lcom/mojang/renderpearl/api/textures/GpuTextureView;Lcom/mojang/renderpearl/api/textures/GpuSampler;)Lnet/minecraft/client/gui/render/TextureSetup;"))
    private TextureSetup headroom$reuseSetup(GpuTextureView texture, GpuSampler sampler, Operation<TextureSetup> original) {
        if (!ClientRows.TEXT_CACHE.isActive()) {
            return original.call(texture, sampler);
        }
        TextureSetup last = headroom$lastSetup;
        if (last.texure0() == texture && last.sampler0() == sampler && last.texure2() == Minecraft.getInstance().gameRenderer.lightmap()
                && last.sampler2() == RenderSystem.getSamplerCache().getClampToEdge(FilterMode.LINEAR)) {
            return last;
        }
        return headroom$lastSetup = original.call(texture, sampler);
    }
}
