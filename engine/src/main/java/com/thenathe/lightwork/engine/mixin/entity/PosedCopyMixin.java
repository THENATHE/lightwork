package com.thenathe.lightwork.engine.mixin.entity;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.mojang.renderpearl.api.buffers.GpuBufferSlice;
import com.mojang.renderpearl.api.commands.CommandEncoder;
import com.thenathe.lightwork.api.VulkanOnly;
import com.thenathe.lightwork.engine.entity.FilledParts;
import com.thenathe.lightwork.engine.entity.MobInstancing;
import java.util.List;
import net.minecraft.client.renderer.StagedVertexBuffer;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;

/**
 * The game copies all vertices of a frame to the graphics card in one piece. The room that was left for models the card works out
 * itself has nothing in it yet, and with a crowd in chainmail it is fifteen megabytes in every frame, so it is left out.
 */
@Mixin(StagedVertexBuffer.class)
abstract class PosedCopyMixin {
    @Shadow
    @Final
    private List<StagedVertexBuffer.Draw> draws;

    @WrapOperation(method = "uploadDrawsToBuffers", at = @At(value = "INVOKE", ordinal = 0,
            target = "Lcom/mojang/renderpearl/api/commands/CommandEncoder;copyToBuffer(Lcom/mojang/renderpearl/api/buffers/GpuBufferSlice;Lcom/mojang/renderpearl/api/buffers/GpuBufferSlice;)V"))
    private void lightwork$copyWhatIsFilled(CommandEncoder encoder, GpuBufferSlice staged, GpuBufferSlice target, Operation<Void> copy) {
        FilledParts parts = new FilledParts((int) staged.length());
        if (!VulkanOnly.switchedOff()) {
            for (StagedVertexBuffer.Draw draw : draws) {
                MobInstancing.OpenDraw open = (MobInstancing.OpenDraw) draw;
                if (open.lightwork$isRoom()) {
                    parts.leaveOut(open.lightwork$byteOffset(), open.lightwork$bytes());
                }
            }
        }
        if (parts.isWhole()) {
            copy.call(encoder, staged, target);
            return;
        }
        parts.forEach((start, length) -> copy.call(encoder, staged.slice(start, length), target.slice(start, length)));
    }
}
