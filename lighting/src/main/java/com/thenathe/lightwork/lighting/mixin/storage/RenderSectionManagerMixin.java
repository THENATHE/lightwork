package com.thenathe.lightwork.lighting.mixin.storage;

import com.thenathe.lightwork.api.VulkanOnly;
import com.thenathe.lightwork.api.WorkNames;
import com.thenathe.lightwork.lighting.Lighting;
import com.thenathe.lightwork.lighting.air.HiddenLight;
import com.thenathe.lightwork.lighting.ext.ChunkBuildOutputExt;
import net.caffeinemc.mods.sodium.client.render.chunk.RenderSection;
import net.caffeinemc.mods.sodium.client.render.chunk.RenderSectionManager;
import net.caffeinemc.mods.sodium.client.render.chunk.UniformBufferManager;
import net.caffeinemc.mods.sodium.client.render.chunk.compile.BuilderTaskOutput;
import net.caffeinemc.mods.sodium.client.render.chunk.compile.ChunkBuildOutput;
import net.caffeinemc.mods.sodium.client.render.viewport.Viewport;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import java.util.ArrayList;
import java.util.List;

@Mixin(RenderSectionManager.class)
public class RenderSectionManagerMixin {
    /** Only called for what is newer than the mesh that is there. */
    @Inject(
            method = "updateWithResult",
            at = @At("HEAD")
    )
    private void updateContents(
            Viewport viewport,
            RenderSection section,
            ChunkBuildOutput output,
            List<RenderSection> sections,
            CallbackInfoReturnable<Integer> cir
    ) {
        if (VulkanOnly.switchedOff()) {
            return;
        }

        WorkNames.run("Lightwork hidden lights", () -> HiddenLight.onSectionBuilt(section, ((ChunkBuildOutputExt) output).lightwork$getContents()));
    }

    @Inject(
            method = "scheduleRebuild",
            at = @At("HEAD")
    )
    private void updateBlocks(int x, int y, int z, boolean isImportant, CallbackInfo ci) {
        if (VulkanOnly.switchedOff()) {
            return;
        }

        HiddenLight.onBlocksChanged(x, y, z);

        // which Sodium takes from the game, and that only says so for what the player does
        if (isImportant) {
            Lighting.onChangedByPlayer((RenderSectionManager) (Object) this, x, y, z);
        }
    }

    @Inject(
            method = "processChunkBuildResults",
            at = @At("TAIL")
    )
    private void updateLights(
            ArrayList<BuilderTaskOutput> results,
            Viewport viewport,
            UniformBufferManager uniforms,
            CallbackInfoReturnable<Integer> cir
    ) {
        if (VulkanOnly.switchedOff()) {
            return;
        }

        try (var ignored = WorkNames.zone("Lightwork lights of built sections")) {
            for (BuilderTaskOutput result : results) {
                if (result instanceof ChunkBuildOutput) {
                    Lighting.onSectionChanged(result.section);
                }
            }
        }
    }
}
