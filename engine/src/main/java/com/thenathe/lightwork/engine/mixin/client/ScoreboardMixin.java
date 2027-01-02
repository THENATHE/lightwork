package com.thenathe.lightwork.engine.mixin.client;

import com.thenathe.lightwork.engine.client.CountedScoreboard;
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
    private int lightwork$changes;

    @Inject(method = {"onScoreChanged", "onPlayerRemoved", "onPlayerScoreRemoved", "onObjectiveRemoved", "loadPlayerScore"},
            at = @At("HEAD"))
    private void lightwork$countChange(CallbackInfo callback) {
        lightwork$changes++;
    }

    @Inject(method = "getOrCreatePlayerInfo", at = @At("HEAD"))
    private void lightwork$countNewScore(String name, CallbackInfoReturnable<?> callback) {
        lightwork$changes++;
    }

    @Override
    public int lightwork$changes() {
        return lightwork$changes;
    }
}
