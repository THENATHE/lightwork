package net.typho.vibrancy.mixin.storage;

import com.thenathe.litelights.api.VulkanOnly;
import com.thenathe.litelights.api.WorkNames;
import com.thenathe.vibrancyvulkanized.air.HiddenLight;
import net.caffeinemc.mods.sodium.client.render.chunk.RenderSection;
import net.caffeinemc.mods.sodium.client.render.chunk.RenderSectionManager;
import net.caffeinemc.mods.sodium.client.render.chunk.UniformBufferManager;
import net.caffeinemc.mods.sodium.client.render.chunk.compile.BuilderTaskOutput;
import net.caffeinemc.mods.sodium.client.render.chunk.compile.ChunkBuildOutput;
import net.caffeinemc.mods.sodium.client.render.viewport.Viewport;
import net.typho.vibrancy.Vibrancy;
import net.typho.vibrancy.ext.ChunkBuildOutputExt;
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

        WorkNames.run("Lightwork hidden lights", () -> HiddenLight.onSectionBuilt(section, ((ChunkBuildOutputExt) output).vibrancy$getContents()));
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
            Vibrancy.onChangedByPlayer((RenderSectionManager) (Object) this, x, y, z);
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
                    Vibrancy.onSectionChanged(result.section);
                }
            }
        }
    }
}
