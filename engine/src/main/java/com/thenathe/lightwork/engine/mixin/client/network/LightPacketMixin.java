package com.thenathe.lightwork.engine.mixin.client.network;

import com.llamalad7.mixinextras.injector.v2.WrapWithCondition;
import com.llamalad7.mixinextras.sugar.Share;
import com.llamalad7.mixinextras.sugar.ref.LocalBooleanRef;
import com.thenathe.lightwork.engine.network.client.SameLight;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.multiplayer.ClientPacketListener;
import net.minecraft.core.SectionPos;
import net.minecraft.world.level.LightLayer;
import net.minecraft.world.level.chunk.DataLayer;
import net.minecraft.world.level.lighting.LevelLightEngine;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

@Mixin(ClientPacketListener.class)
abstract class LightPacketMixin {
    @WrapWithCondition(method = "readSectionList", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/world/level/lighting/LevelLightEngine;queueSectionData(Lnet/minecraft/world/level/LightLayer;Lnet/minecraft/core/SectionPos;Lnet/minecraft/world/level/chunk/DataLayer;)V"))
    private boolean lightwork$leaveOutSameLight(LevelLightEngine lightEngine, LightLayer layer, SectionPos section, DataLayer light,
            @Share("isKnown") LocalBooleanRef isKnown) {
        isKnown.set(SameLight.isKnown(lightEngine, layer, section, light));
        return !isKnown.get();
    }

    @WrapWithCondition(method = "readSectionList", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/client/multiplayer/ClientLevel;setSectionDirtyWithNeighbors(III)V"))
    private boolean lightwork$leaveOutRebuild(ClientLevel level, int x, int y, int z, @Share("isKnown") LocalBooleanRef isKnown) {
        return !isKnown.get();
    }
}
