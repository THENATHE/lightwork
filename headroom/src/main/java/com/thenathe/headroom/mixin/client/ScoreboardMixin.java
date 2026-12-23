package com.thenathe.headroom.mixin.client;

import com.thenathe.headroom.client.CountedScoreboard;
import net.minecraft.world.scores.Scoreboard;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** Every way a score comes, changes or goes. The callbacks are empty in the class the client uses. */
@Mixin(Scoreboard.class)
abstract class ScoreboardMixin implements CountedScoreboard {
    @Unique
    private int headroom$changes;

    @Inject(method = {"onScoreChanged", "onPlayerRemoved", "onPlayerScoreRemoved", "onObjectiveRemoved", "loadPlayerScore"},
            at = @At("HEAD"))
    private void headroom$countChange(CallbackInfo callback) {
        headroom$changes++;
    }

    @Inject(method = "getOrCreatePlayerInfo", at = @At("HEAD"))
    private void headroom$countNewScore(String name, CallbackInfoReturnable<?> callback) {
        headroom$changes++;
    }

    @Override
    public int headroom$changes() {
        return headroom$changes;
    }
}
