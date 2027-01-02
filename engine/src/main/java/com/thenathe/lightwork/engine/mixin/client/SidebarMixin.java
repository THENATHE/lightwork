package com.thenathe.lightwork.engine.mixin.client;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.thenathe.lightwork.engine.client.SidebarCache;
import java.util.Collection;
import net.minecraft.client.gui.Hud;
import net.minecraft.world.scores.Objective;
import net.minecraft.world.scores.PlayerScoreEntry;
import net.minecraft.world.scores.Scoreboard;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(Hud.class)
abstract class SidebarMixin {
    @Unique
    private final SidebarCache lightwork$sidebar = new SidebarCache();

    @WrapOperation(method = "displayScoreboardSidebar", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/world/scores/Scoreboard;listPlayerScores(Lnet/minecraft/world/scores/Objective;)Ljava/util/Collection;"))
    private Collection<PlayerScoreEntry> lightwork$rememberScores(Scoreboard scoreboard, Objective objective,
                                                                 Operation<Collection<PlayerScoreEntry>> original) {
        return lightwork$sidebar.get(objective, () -> original.call(scoreboard, objective));
    }

    @Inject(method = "onDisconnected", at = @At("HEAD"))
    private void lightwork$forgetScores(CallbackInfo callback) {
        lightwork$sidebar.forget();
    }
}
