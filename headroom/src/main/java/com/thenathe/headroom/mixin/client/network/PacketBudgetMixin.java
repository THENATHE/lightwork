package com.thenathe.headroom.mixin.client.network;

import com.llamalad7.mixinextras.injector.v2.WrapWithCondition;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.thenathe.headroom.core.Counter;
import com.thenathe.headroom.network.NetworkRows;
import com.thenathe.headroom.network.client.BudgetedPackets;
import com.thenathe.headroom.network.client.PacketBudget;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Gui;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.network.PacketProcessor;
import org.jspecify.annotations.Nullable;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;

@Mixin(Minecraft.class)
abstract class PacketBudgetMixin {
    @Unique
    private static final Counter HEADROOM$POSTPONED = Counter.of("network.packet_budget.frames_postponed");

    @Shadow
    public @Nullable ClientLevel level;
    @Shadow
    @Final
    public Gui gui;

    @Unique
    private final PacketBudget headroom$budget = new PacketBudget();
    @Unique
    private boolean headroom$hasPacketsLeft;

    /** While a screen covers the world, such as the one for loading it, there is no frame to keep smooth. */
    @WrapOperation(method = "runTick", at = @At(value = "INVOKE", target = "Lnet/minecraft/network/PacketProcessor;processQueuedPackets()V"))
    private void headroom$handlePartOfThem(PacketProcessor packets, Operation<Void> original) {
        if (NetworkRows.PACKET_BUDGET.isActive() && level != null && gui.screen() == null && gui.overlay() == null) {
            headroom$hasPacketsLeft = ((BudgetedPackets) packets).headroom$handleWithin(headroom$budget);
        } else {
            original.call(packets);
            headroom$hasPacketsLeft = false;
        }
    }

    /** Tasks run after all of the packets that were there before them, so they wait as well. */
    @WrapWithCondition(method = "runTick", at = @At(value = "INVOKE", target = "Lnet/minecraft/client/Minecraft;runAllTasks()V"))
    private boolean headroom$runTasksAfterPackets(Minecraft minecraft) {
        if (headroom$hasPacketsLeft) {
            HEADROOM$POSTPONED.add();
        }
        return !headroom$hasPacketsLeft;
    }
}
