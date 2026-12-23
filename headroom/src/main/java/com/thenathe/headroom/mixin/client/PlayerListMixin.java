package com.thenathe.headroom.mixin.client;

import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.thenathe.headroom.client.TabListCache;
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
    private final TabListCache<PlayerInfo> headroom$players = new TabListCache<>(PlayerListMixin::headroom$placeOf);

    @WrapMethod(method = "getPlayerInfos")
    private List<PlayerInfo> headroom$rememberPlayers(Operation<List<PlayerInfo>> original) {
        return headroom$players.get(minecraft.player.connection.getListedOnlinePlayers(), original::call);
    }

    @Inject(method = "reset", at = @At("HEAD"))
    private void headroom$forgetPlayers(CallbackInfo callback) {
        headroom$players.forget();
    }

    @Unique
    private static TabListCache.Place headroom$placeOf(PlayerInfo player) {
        PlayerTeam team = player.getTeam();
        return new TabListCache.Place(player.getTabListOrder(), player.getGameMode() == GameType.SPECTATOR, team == null ? "" : team.getName());
    }
}
