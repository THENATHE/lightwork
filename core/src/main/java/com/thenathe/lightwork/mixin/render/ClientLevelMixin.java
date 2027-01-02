package com.thenathe.lightwork.mixin.render;

import com.thenathe.lightwork.api.ModuleEvents;
import com.thenathe.lightwork.api.VulkanOnly;
import com.thenathe.lightwork.api.WorkNames;
import com.thenathe.lightwork.render.LightworkRenderer;
import com.thenathe.lightwork.render.compat.SharedSections;
import com.thenathe.lightwork.render.compat.SharedSpaces;
import com.thenathe.lightwork.render.feature.lightpost.LightPost;
import com.thenathe.lightwork.render.feature.particles.ParticleSystem;
import com.thenathe.lightwork.render.feature.vegetation.SwingingLanterns;
import com.thenathe.lightwork.render.feature.water.WaterRenderer;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.block.state.BlockState;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * Tells the shadow caster store which sections changed, and water's column map, the modules (far
 * terrain), fire's marks and veins, the swinging lanterns and the heat shimmer's sources which blocks did.
 * These are the client level's own entry points for block and section updates, so they fire
 * whichever renderer (vanilla or Sodium) is listening downstream.
 *
 * <p>Light updates come through here too, and the casters leave them alone: setSectionDirtyWithNeighbors
 * is only called for new light data (27 sections at a time), and setSectionRangeDirty is ignored while
 * a chunk's light is switched on (ClientPacketListenerMixin). Light never changes caster geometry.
 */
@Mixin(ClientLevel.class)
abstract class ClientLevelMixin {
    @Inject(method = "sendBlockUpdated", at = @At("HEAD"))
    private void lightwork$blockUpdated(BlockPos pos, BlockState oldState, BlockState newState, int updateFlags, CallbackInfo callback) {
        if (VulkanOnly.switchedOff()) {
            return;
        }
        if (oldState != newState) {
            LightworkRenderer.get().onBlockChanged(pos);
            WaterRenderer.get().onBlockChanged(pos, oldState, newState);
            ModuleEvents.BLOCK_CHANGED.invoker().onBlockChanged((ClientLevel) (Object) this, pos, oldState, newState);
            ParticleSystem.get().onBlockChanged(pos, oldState, newState);
            SwingingLanterns.get().onBlockChanged((ClientLevel) (Object) this, pos, oldState, newState);
            LightPost.get().onBlockChanged(pos, oldState, newState);
        } else if (SharedSpaces.get().rebuildsUnchangedBlock(newState)) {
            // Joinery's client updates a shared space to the same block when only its other pieces changed, and when it arrives.
            SharedSections.get().onUnchangedBlock((ClientLevel) (Object) this, pos, newState);
            LightworkRenderer.get().onBlockChanged(pos);
        }
    }

    @Inject(method = "setBlocksDirty", at = @At("HEAD"))
    private void lightwork$blocksDirty(BlockPos pos, BlockState oldState, BlockState newState, CallbackInfo callback) {
        if (VulkanOnly.switchedOff()) {
            return;
        }
        LightworkRenderer.get().onBlockChanged(pos);
    }

    @Inject(method = "setSectionRangeDirty", at = @At("HEAD"))
    private void lightwork$sectionRangeDirty(int minX, int minY, int minZ, int maxX, int maxY, int maxZ, CallbackInfo callback) {
        if (VulkanOnly.switchedOff()) {
            return;
        }
        WorkNames.run("Lightwork block grid", () -> LightworkRenderer.get().onSectionsDirty(minX, minY, minZ, maxX, maxY, maxZ));
    }
}
