package com.thenathe.lightwork.lighting.mixin.render;

import com.thenathe.lightwork.api.VulkanOnly;
import com.thenathe.lightwork.api.WorkNames;
import com.thenathe.lightwork.lighting.dynamic.DynamicLights;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.core.BlockPos;
import net.minecraft.core.SectionPos;
import net.minecraft.world.level.block.state.BlockState;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Blocks that change, and light that the server sends, which the light engine takes over without a word. */
@Mixin(ClientLevel.class)
public class ClientLevelMixin {
    @Inject(method = "setBlocksDirty", at = @At("HEAD"))
    private void blockChanged(BlockPos pos, BlockState oldState, BlockState newState, CallbackInfo ci) {
        if (!VulkanOnly.switchedOff()) {
            DynamicLights.onBlocksChanged(pos.getX(), pos.getY(), pos.getZ(), pos.getX(), pos.getY(), pos.getZ());
        }
    }

    @Inject(method = "setSectionDirtyWithNeighbors", at = @At("HEAD"))
    private void lightSent(int sectionX, int sectionY, int sectionZ, CallbackInfo ci) {
        if (!VulkanOnly.switchedOff()) {
            WorkNames.run("Lightwork light", () -> sectionsChanged(sectionX, sectionY, sectionZ, sectionX, sectionY, sectionZ));
        }
    }

    @Inject(method = "setSectionRangeDirty", at = @At("HEAD"))
    private void chunkSent(int minX, int minY, int minZ, int maxX, int maxY, int maxZ, CallbackInfo ci) {
        if (!VulkanOnly.switchedOff()) {
            WorkNames.run("Lightwork light", () -> sectionsChanged(minX, minY, minZ, maxX, maxY, maxZ));
        }
    }

    private static void sectionsChanged(int minX, int minY, int minZ, int maxX, int maxY, int maxZ) {
        DynamicLights.onBlocksChanged(
                SectionPos.sectionToBlockCoord(minX), SectionPos.sectionToBlockCoord(minY), SectionPos.sectionToBlockCoord(minZ),
                SectionPos.sectionToBlockCoord(maxX, 15), SectionPos.sectionToBlockCoord(maxY, 15), SectionPos.sectionToBlockCoord(maxZ, 15));
    }
}
