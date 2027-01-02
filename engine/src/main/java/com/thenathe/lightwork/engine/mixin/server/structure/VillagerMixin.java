package com.thenathe.lightwork.engine.mixin.server.structure;

import com.thenathe.lightwork.engine.server.structure.MapSearches;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.npc.villager.Villager;
import net.minecraft.world.entity.player.Player;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(Villager.class)
abstract class VillagerMixin {
    /** The trades of the next level are made shortly after this one is done, and some of them are maps. */
    @Inject(method = "startTrading", at = @At("TAIL"))
    private void lightwork$prepareMaps(Player player, CallbackInfo info) {
        Villager villager = (Villager) (Object) this;
        if (villager.level() instanceof ServerLevel level) {
            MapSearches.prepareNextTrades(level, villager);
        }
    }
}
