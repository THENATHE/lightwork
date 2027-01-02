package com.thenathe.lightwork.engine.mixin.client;

import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.thenathe.lightwork.engine.client.TabListCache;
import java.util.List;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.components.PlayerTabOverlay;
import net.minecraft.client.multiplayer.PlayerInfo;
import net.minecraft.world.level.GameType;
import net.minecraft.world.scores.PlayerTeam;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(PlayerTabOverlay.class)
abstract class PlayerListMixin {
    @Shadow
    @Final
    private Minecraft minecraft;

    @Unique
    private final TabListCache<PlayerInfo> lightwork$players = new TabListCache<>(PlayerListMixin::lightwork$placeOf);

    @WrapMethod(method = "getPlayerInfos")
    private List<PlayerInfo> lightwork$rememberPlayers(Operation<List<PlayerInfo>> original) {
        return lightwork$players.get(minecraft.player.connection.getListedOnlinePlayers(), original::call);
    }

    @Inject(method = "reset", at = @At("HEAD"))
    private void lightwork$forgetPlayers(CallbackInfo callback) {
        lightwork$players.forget();
    }

    @Unique
    private static TabListCache.Place lightwork$placeOf(PlayerInfo player) {
        PlayerTeam team = player.getTeam();
        return new TabListCache.Place(player.getTabListOrder(), player.getGameMode() == GameType.SPECTATOR, team == null ? "" : team.getName());
    }
}
