package com.thenathe.headroom.mixin.debugscreen;

import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.thenathe.headroom.meshterrain.MeshTerrainDebugLine;
import com.thenathe.litelights.api.VulkanOnly;
import net.minecraft.client.gui.components.debug.DebugEntrySimplePerformanceImpactors;
import net.minecraft.client.gui.components.debug.DebugScreenDisplayer;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.chunk.LevelChunk;
import org.spongepowered.asm.mixin.Mixin;

@Mixin(DebugEntrySimplePerformanceImpactors.class)
abstract class PerformanceImpactorsMixin {
    /** Sodium puts its line "Terrain Rendering" last and cancels the rest, so only what wraps the method comes right after it. */
    @WrapMethod(method = "display")
    private void headroom$addMeshTerrain(DebugScreenDisplayer displayer, Level level, LevelChunk clientChunk, LevelChunk serverChunk,
                                         Operation<Void> original) {
        original.call(displayer, level, clientChunk, serverChunk);
        if (!VulkanOnly.switchedOff()) {
            MeshTerrainDebugLine.add(displayer);
        }
    }
}
