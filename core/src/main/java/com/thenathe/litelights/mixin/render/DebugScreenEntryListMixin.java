package com.thenathe.litelights.mixin.render;

import com.thenathe.litelights.gui.debug.EffectsDebugEntry;
import java.util.Map;
import net.minecraft.client.gui.components.debug.DebugScreenEntry;
import net.minecraft.client.gui.components.debug.DebugScreenEntryList;
import net.minecraft.client.gui.components.debug.DebugScreenEntryStatus;
import net.minecraft.resources.ResourceKey;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Shows Lightwork's lines with F3 in every profile, and in lists saved before there were any. One where they are turned off says so. */
@Mixin(DebugScreenEntryList.class)
abstract class DebugScreenEntryListMixin {
    @Shadow
    @Final
    private Map<ResourceKey<DebugScreenEntry>, DebugScreenEntryStatus> allStatuses;

    @Inject(method = "resetStatuses", at = @At("TAIL"), require = 0)
    private void litelights$showEffects(Map<ResourceKey<DebugScreenEntry>, DebugScreenEntryStatus> newEntries, CallbackInfo info) {
        allStatuses.putIfAbsent(EffectsDebugEntry.KEY, DebugScreenEntryStatus.IN_OVERLAY);
    }
}
