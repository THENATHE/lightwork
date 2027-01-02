package com.thenathe.lightwork.engine.mixin.server.structure;

import com.llamalad7.mixinextras.injector.ModifyReturnValue;
import com.thenathe.lightwork.engine.server.structure.StructureSearches;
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
    private boolean lightwork$isSearching;
    @Unique
    private boolean lightwork$isReady;

    /** A dolphin with a fish does something else until the treasure can be looked up, and then sets off as always. */
    @ModifyReturnValue(method = "canUse", at = @At("RETURN"))
    private boolean lightwork$waitForSearch(boolean canUse) {
        if (!canUse || lightwork$isSearching || !(dolphin.level() instanceof ServerLevel level)) {
            return canUse && !lightwork$isSearching;
        }
        if (lightwork$isReady) {
            lightwork$isReady = false;
            return true;
        }
        lightwork$isSearching = !StructureSearches.prepare(level, StructureTags.DOLPHIN_LOCATED, dolphin.blockPosition(), 50, () -> {
            lightwork$isSearching = false;
            lightwork$isReady = true;
        });
        return !lightwork$isSearching;
    }
}
