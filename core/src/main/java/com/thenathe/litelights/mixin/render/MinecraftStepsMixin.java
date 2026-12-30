package com.thenathe.litelights.mixin.render;

import com.llamalad7.mixinextras.injector.ModifyReturnValue;
import com.thenathe.litelights.api.VulkanOnly;
import com.thenathe.litelights.render.startup.WorldEntryLog;
import net.minecraft.client.Minecraft;
import net.minecraft.util.profiling.ProfilerFiller;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

@Mixin(Minecraft.class)
abstract class MinecraftStepsMixin {
    @ModifyReturnValue(method = "constructProfiler", at = @At("RETURN"))
    private ProfilerFiller litelights$watchWorldEntry(ProfilerFiller profiler) {
        return VulkanOnly.switchedOff() ? profiler : WorldEntryLog.follow((Minecraft) (Object) this, profiler);
    }
}
