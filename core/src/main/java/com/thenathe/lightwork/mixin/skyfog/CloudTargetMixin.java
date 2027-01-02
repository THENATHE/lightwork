package com.thenathe.lightwork.mixin.skyfog;

import com.llamalad7.mixinextras.injector.v2.WrapWithCondition;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.mojang.renderpearl.api.commands.CommandEncoder;
import com.mojang.renderpearl.api.commands.RenderPass;
import com.mojang.renderpearl.api.pipeline.RenderPassLayout;
import com.mojang.renderpearl.api.textures.GpuTexture;
import com.mojang.renderpearl.api.textures.GpuTextureView;
import com.thenathe.lightwork.api.VulkanOnly;
import com.thenathe.lightwork.render.feature.skyfog.GameCloudTarget;
import com.thenathe.lightwork.render.feature.skyfog.LightworkClouds;
import java.util.Optional;
import java.util.OptionalDouble;
import java.util.function.Supplier;
import net.minecraft.client.renderer.LevelRenderer;
import net.minecraft.client.renderer.LevelTargetBundle;
import net.minecraft.client.renderer.oit.OitStage;
import org.joml.Vector4fc;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;

/**
 * While the Layered clouds draw, the game's own cloud target isn't emptied again when it still is empty, and isn't blended
 * over the picture ({@link GameCloudTarget}). Only the clear and the draw go: the pass opens and everything in it and around
 * the draw runs as before, for other mods that hook in there. Both hooks are optional, for mods that replace these methods.
 */
@Mixin(LevelRenderer.class)
abstract class CloudTargetMixin {
    @Shadow
    @Final
    private LevelTargetBundle targets;

    @WrapOperation(method = "lambda$addCloudsPass$0", require = 0, at = @At(value = "INVOKE",
        target = "Lcom/mojang/renderpearl/api/commands/CommandEncoder;createRenderPass(Ljava/util/function/Supplier;Lcom/mojang/renderpearl/api/pipeline/RenderPassLayout;Lcom/mojang/renderpearl/api/textures/GpuTextureView;Ljava/util/Optional;Lcom/mojang/renderpearl/api/textures/GpuTextureView;Ljava/util/OptionalDouble;)Lcom/mojang/renderpearl/api/commands/RenderPass;"))
    private RenderPass lightwork$keepEmpty(CommandEncoder encoder, Supplier<String> label, RenderPassLayout layout, GpuTextureView colourView,
                                            Optional<Vector4fc> clearColour, GpuTextureView depthView, OptionalDouble clearDepth,
                                            Operation<RenderPass> original) {
        boolean leavesEmpty = !VulkanOnly.switchedOff() && LightworkClouds.get().layeredThisFrame()
            && clearColour.isPresent() && clearDepth.isPresent()
            && GameCloudTarget.isGamesClear(clearColour.get(), clearDepth.getAsDouble());
        if (!leavesEmpty) {
            return original.call(encoder, label, layout, colourView, clearColour, depthView, clearDepth);
        }
        GameCloudTarget target = GameCloudTarget.get();
        GpuTexture colour = colourView.texture();
        GpuTexture depth = depthView.texture();
        boolean isEmpty = target.isEmpty(colour, depth);
        RenderPass pass = original.call(encoder, label, layout, colourView, isEmpty ? Optional.empty() : clearColour,
            depthView, isEmpty ? OptionalDouble.empty() : clearDepth);
        target.passBegan(colour, depth, pass);
        return pass;
    }

    @WrapWithCondition(method = "blitClouds", require = 0,
        at = @At(value = "INVOKE", target = "Lcom/mojang/renderpearl/api/commands/RenderPass;draw(IIII)V"))
    private boolean lightwork$blendsSomething(RenderPass drawn, int vertexCount, int instanceCount, int firstVertex, int firstInstance,
                                               OitStage stage, RenderPass renderPass) {
        return VulkanOnly.switchedOff() || !LightworkClouds.get().layeredThisFrame()
            || !GameCloudTarget.get().blendsNothing(targets.clouds.get(), stage, renderPass);
    }
}
