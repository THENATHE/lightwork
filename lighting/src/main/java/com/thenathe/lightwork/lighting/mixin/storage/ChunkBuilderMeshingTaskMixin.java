package com.thenathe.lightwork.lighting.mixin.storage;

import com.thenathe.lightwork.api.VulkanOnly;
import com.thenathe.lightwork.lighting.air.SectionContents;
import com.thenathe.lightwork.lighting.ext.ChunkBuildOutputExt;
import net.caffeinemc.mods.sodium.client.render.chunk.compile.ChunkBuildContext;
import net.caffeinemc.mods.sodium.client.render.chunk.compile.ChunkBuildOutput;
import net.caffeinemc.mods.sodium.client.render.chunk.compile.tasks.ChunkBuilderMeshingTask;
import net.caffeinemc.mods.sodium.client.util.task.CancellationToken;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(ChunkBuilderMeshingTask.class)
public class ChunkBuilderMeshingTaskMixin {
    @Inject(
            method = "execute(Lnet/caffeinemc/mods/sodium/client/render/chunk/compile/ChunkBuildContext;Lnet/caffeinemc/mods/sodium/client/util/task/CancellationToken;)Lnet/caffeinemc/mods/sodium/client/render/chunk/compile/ChunkBuildOutput;",
            at = @At("RETURN")
    )
    private void readContents(ChunkBuildContext context, CancellationToken cancellationToken, CallbackInfoReturnable<ChunkBuildOutput> cir) {
        ChunkBuildOutput output = cir.getReturnValue();

        // there is none if the task was cancelled
        if (VulkanOnly.switchedOff() || output == null) {
            return;
        }

        ((ChunkBuildOutputExt) output).lightwork$setContents(SectionContents.read(output.section, context, output));
    }
}
