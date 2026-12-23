package com.thenathe.headroom.mixin.client.network;

import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import com.llamalad7.mixinextras.injector.v2.WrapWithCondition;
import com.llamalad7.mixinextras.sugar.Local;
import com.thenathe.headroom.core.Counter;
import com.thenathe.headroom.network.NetworkRows;
import com.thenathe.headroom.network.client.EarlyClicks;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.client.Options;
import net.minecraft.client.gui.Gui;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.player.LocalPlayer;
import org.jspecify.annotations.Nullable;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.ModifyVariable;
import org.spongepowered.asm.mixin.injection.Slice;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * Runs the part of the next tick that handles clicks as soon as there is one. The server is sent the same as always, as
 * nothing else is sent between two ticks: the click only leaves a little sooner.
 */
@Mixin(Minecraft.class)
abstract class EarlyInputMixin {
    @Unique
    private static final Counter HEADROOM$EARLY = Counter.of("network.input_at_press.early");

    @Shadow
    @Final
    public Options options;
    @Shadow
    @Final
    public Gui gui;
    @Shadow
    public @Nullable ClientLevel level;
    @Shadow
    public @Nullable LocalPlayer player;
    @Shadow
    private boolean pause;
    @Shadow
    private int rightClickDelay;

    @Unique
    private final EarlyClicks headroom$clicks = new EarlyClicks();

    @Shadow
    private void handleKeybinds() {
    }

    @Shadow
    private void pick(float partialTicks) {
    }

    @Inject(method = "runTick", at = @At(value = "INVOKE", target = "Lnet/minecraft/client/Minecraft;renderFrame(Z)V"))
    private void headroom$handleClicksNow(boolean advanceGameTime, CallbackInfo callback) {
        if (!advanceGameTime || pause || level == null || player == null || !NetworkRows.INPUT_AT_PRESS.isActive()
                || gui.screen() != null || gui.overlay() != null || player.isUsingItem() || !headroom$areClicksWaiting()) {
            return;
        }
        HEADROOM$EARLY.add();
        int delayBefore = rightClickDelay;
        rightClickDelay = 0;
        headroom$clicks.start();
        try {
            pick(1.0F);
            handleKeybinds();
        } finally {
            rightClickDelay = headroom$clicks.finish(delayBefore, rightClickDelay);
        }
    }

    /** Attacks and uses, unless a key that opens a screen was pressed as well: a screen closes the world to clicks. */
    @Unique
    private boolean headroom$areClicksWaiting() {
        return (headroom$isWaiting(options.keyAttack) || headroom$isWaiting(options.keyUse))
                && !headroom$isWaiting(options.keyInventory) && !headroom$isWaiting(options.keyChat) && !headroom$isWaiting(options.keyCommand)
                && !headroom$isWaiting(options.keyAdvancements) && !headroom$isWaiting(options.keyOtherPlayers)
                && !headroom$isWaiting(options.keyQuickActions);
    }

    @Unique
    private static boolean headroom$isWaiting(KeyMapping key) {
        return ((KeyMappingAccessor) key).headroom$waitingClicks() > 0;
    }

    /** Holding the button down goes on once a tick, never in between. */
    @ModifyExpressionValue(method = "handleKeybinds", at = @At(value = "INVOKE", target = "Lnet/minecraft/client/KeyMapping;isDown()Z"),
            slice = @Slice(from = @At(value = "FIELD", target = "Lnet/minecraft/client/Options;keySpectatorHotbar:Lnet/minecraft/client/KeyMapping;")))
    private boolean headroom$holdOnlyInTicks(boolean isDown) {
        return isDown && !headroom$clicks.isEarly();
    }

    @WrapWithCondition(method = "handleKeybinds", at = @At(value = "INVOKE", target = "Lnet/minecraft/client/Minecraft;continueAttack(Z)V"))
    private boolean headroom$continueOnlyInTicks(Minecraft minecraft, boolean down, @Local boolean instantAttack) {
        if (headroom$clicks.isEarly()) {
            headroom$clicks.noteAttack(instantAttack);
            return false;
        }
        return true;
    }

    @ModifyVariable(method = "continueAttack", at = @At("HEAD"), argsOnly = true)
    private boolean headroom$leaveOutAfterAttack(boolean down) {
        return headroom$clicks.goesOn(down);
    }
}
