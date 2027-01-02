package com.thenathe.lightwork.engine.mixin.client;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.thenathe.lightwork.api.VulkanOnly;
import com.thenathe.lightwork.engine.client.HalfPostEffects;
import java.util.Set;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.GameRenderer;
import net.minecraft.client.renderer.PostChain;
import net.minecraft.client.renderer.ShaderManager;
import net.minecraft.resources.Identifier;
import org.jspecify.annotations.Nullable;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

@Mixin(GameRenderer.class)
abstract class BlurSizeMixin {
    @WrapOperation(method = "processBlurEffect", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/client/renderer/ShaderManager;getPostChain(Lnet/minecraft/resources/Identifier;Ljava/util/Set;)Lnet/minecraft/client/renderer/PostChain;"))
    private @Nullable PostChain lightwork$useHalf(ShaderManager shaders, Identifier id, Set<Identifier> targets, Operation<PostChain> original) {
        PostChain vanilla = original.call(shaders, id, targets);
        return VulkanOnly.switchedOff() ? vanilla
                : HalfPostEffects.MENU_BLUR.standIn(vanilla, targets, Minecraft.getInstance().gameRenderer.mainRenderTarget());
    }
}
