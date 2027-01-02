package com.thenathe.lightwork.engine.mixin.entity;

import com.mojang.blaze3d.vertex.VertexConsumer;
import com.thenathe.lightwork.api.VulkanOnly;
import com.thenathe.lightwork.engine.entity.DrawnModels;
import java.util.List;
import net.minecraft.client.renderer.StagedVertexBuffer;
import net.minecraft.client.renderer.rendertype.PreparedRenderType;
import net.minecraft.client.renderer.rendertype.RenderType;
import org.jspecify.annotations.Nullable;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(targets = "net.minecraft.client.renderer.feature.RenderTypeFeatureRenderer$Group")
abstract class GroupMixin {
    @Shadow
    @Final
    private StagedVertexBuffer stagedBuffer;

    @Shadow
    @Final
    private List<StagedVertexBuffer.Draw> draws;

    @Shadow
    @Final
    private List<PreparedRenderType> drawRenderTypes;

    @Shadow
    private StagedVertexBuffer.@Nullable Draw lastDraw;

    @Inject(method = "getVertexBuilder", at = @At("RETURN"))
    private void lightwork$noteDraw(RenderType renderType, CallbackInfoReturnable<VertexConsumer> callback) {
        if (!VulkanOnly.switchedOff() && lastDraw != null && DrawnModels.isElsewhere(lastDraw)) {
            DrawnModels.onDraw(stagedBuffer, lastDraw, drawRenderTypes.get(draws.lastIndexOf(lastDraw)));
        }
    }
}
