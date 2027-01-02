package com.thenathe.lightwork.engine.mixin.client;

import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.thenathe.lightwork.engine.client.FriendsCache;
import java.util.List;
import net.minecraft.client.gui.screens.social.PlayerSocialManager;
import net.minecraft.client.gui.screens.social.RemoteFriendListUpdateHandler;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;

@Mixin(PlayerSocialManager.class)
abstract class FriendsListMixin {
    @Shadow
    @Final
    private RemoteFriendListUpdateHandler remoteFriendListUpdateHandler;

    @Unique
    private final FriendsCache lightwork$friends = new FriendsCache();

    @WrapMethod(method = "getFriends")
    private List<PlayerSocialManager.PlayerData> lightwork$rememberFriends(Operation<List<PlayerSocialManager.PlayerData>> original) {
        return lightwork$friends.get(remoteFriendListUpdateHandler.getLatestFriendData().friends(), original::call);
    }
}
