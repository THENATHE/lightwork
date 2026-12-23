package com.thenathe.headroom.mixin.meshterrain;

import com.llamalad7.mixinextras.sugar.Local;
import com.mojang.renderpearl.api.pipeline.CompiledRenderPipeline;
import com.mojang.renderpearl.backend.vulkan.VulkanDevice;
import com.mojang.renderpearl.backend.vulkan.VulkanRenderPipeline;
import com.thenathe.headroom.meshterrain.MeshPipeline;
import com.thenathe.headroom.meshterrain.MeshPipelines;
import com.thenathe.headroom.meshterrain.MeshTerrain;
import com.thenathe.headroom.meshterrain.SourcePipeline;
import com.thenathe.headroom.meshterrain.TerrainPipeline;
import it.unimi.dsi.fastutil.longs.LongList;
import org.jspecify.annotations.Nullable;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.ModifyArg;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(VulkanRenderPipeline.class)
abstract class VulkanRenderPipelineMixin implements SourcePipeline {
    @Shadow
    @Final
    private VulkanDevice device;

    @Shadow
    @Final
    private long descriptorSetLayout;

    @Shadow
    @Final
    private LongList shaderModules;

    /** Until the pipeline with mesh shaders was made, or turned out to be impossible. */
    @Unique
    private @Nullable TerrainPipeline headroom$terrain;

    @Unique
    private @Nullable MeshPipeline headroom$meshPipeline;

    /** Everything the vertex shader reads, the mesh shader made from it reads from the same descriptor set. */
    @ModifyArg(
            method = "compile",
            at = @At(value = "INVOKE", target = "Lorg/lwjgl/vulkan/VkDescriptorSetLayoutBinding;stageFlags(I)Lorg/lwjgl/vulkan/VkDescriptorSetLayoutBinding;", ordinal = 1)
    )
    private static int headroom$readableByMeshShaders(int stages, @Local(argsOnly = true) VulkanDevice device, @Local(argsOnly = true) CompiledRenderPipeline.CreateInfo info) {
        return MeshTerrain.isTerrain(device, info) ? stages | MeshPipelines.MESH_STAGE : stages;
    }

    @Inject(method = "compile", at = @At("RETURN"))
    private static void headroom$prepareMeshPipeline(VulkanDevice device, CompiledRenderPipeline.CreateInfo info, CallbackInfoReturnable<VulkanRenderPipeline> callback) {
        TerrainPipeline terrain = MeshTerrain.takeTerrain(device, info);
        if (terrain != null) {
            VulkanRenderPipelineMixin made = (VulkanRenderPipelineMixin) (Object) callback.getReturnValue();
            made.headroom$terrain = terrain;
            if (MeshTerrain.isNeededRightAway(terrain)) {
                made.headroom$meshPipeline();
            }
        }
    }

    @Override
    public @Nullable MeshPipeline headroom$meshPipeline() {
        if (headroom$terrain != null) {
            TerrainPipeline terrain = headroom$terrain;
            headroom$terrain = null;
            headroom$meshPipeline = MeshTerrain.makePipeline(device, terrain, descriptorSetLayout, shaderModules.getLong(terrain.fragmentShader()));
        }
        return headroom$meshPipeline;
    }

    /** When the graphics card is done with it. */
    @Inject(method = "destroy", at = @At("HEAD"))
    private void headroom$destroyMeshPipeline(CallbackInfo callback) {
        if (headroom$meshPipeline != null) {
            MeshPipelines.destroy(device, headroom$meshPipeline);
            headroom$meshPipeline = null;
        }
    }
}
