package com.thenathe.headroom.mixin.server.structure;

import com.llamalad7.mixinextras.injector.ModifyReturnValue;
import com.thenathe.headroom.server.structure.StructureSearches;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.tags.StructureTags;
import net.minecraft.world.entity.animal.dolphin.Dolphin;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;

@Mixin(targets = "net.minecraft.world.entity.animal.dolphin.Dolphin$DolphinSwimToTreasureGoal")
abstract class DolphinTreasureMixin {
    @Shadow
    @Final
    private Dolphin dolphin;
    @Unique
    private boolean headroom$isSearching;
    @Unique
    private boolean headroom$isReady;

    /** A dolphin with a fish does something else until the treasure can be looked up, and then sets off as always. */
    @ModifyReturnValue(method = "canUse", at = @At("RETURN"))
    private boolean headroom$waitForSearch(boolean canUse) {
        if (!canUse || headroom$isSearching || !(dolphin.level() instanceof ServerLevel level)) {
            return canUse && !headroom$isSearching;
        }
        if (headroom$isReady) {
            headroom$isReady = false;
            return true;
        }
        headroom$isSearching = !StructureSearches.prepare(level, StructureTags.DOLPHIN_LOCATED, dolphin.blockPosition(), 50, () -> {
            headroom$isSearching = false;
            headroom$isReady = true;
        });
        return !headroom$isSearching;
    }
}
