package com.thenathe.lightwork.engine.mixin.client.network;

import com.llamalad7.mixinextras.injector.v2.WrapWithCondition;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.thenathe.lightwork.engine.core.Counter;
import com.thenathe.lightwork.engine.network.NetworkRows;
import com.thenathe.lightwork.engine.network.client.BudgetedPackets;
import com.thenathe.lightwork.engine.network.client.PacketBudget;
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
    private static final Counter LIGHTWORK$POSTPONED = Counter.of("network.packet_budget.frames_postponed");

    @Shadow
    public @Nullable ClientLevel level;
    @Shadow
    @Final
    public Gui gui;

    @Unique
    private final PacketBudget lightwork$budget = new PacketBudget();
    @Unique
    private boolean lightwork$hasPacketsLeft;

    /** While a screen covers the world, such as the one for loading it, there is no frame to keep smooth. */
    @WrapOperation(method = "runTick", at = @At(value = "INVOKE", target = "Lnet/minecraft/network/PacketProcessor;processQueuedPackets()V"))
    private void lightwork$handlePartOfThem(PacketProcessor packets, Operation<Void> original) {
        if (NetworkRows.PACKET_BUDGET.isActive() && level != null && gui.screen() == null && gui.overlay() == null) {
            lightwork$hasPacketsLeft = ((BudgetedPackets) packets).lightwork$handleWithin(lightwork$budget);
        } else {
            original.call(packets);
            lightwork$hasPacketsLeft = false;
        }
    }

    /** Tasks run after all of the packets that were there before them, so they wait as well. */
    @WrapWithCondition(method = "runTick", at = @At(value = "INVOKE", target = "Lnet/minecraft/client/Minecraft;runAllTasks()V"))
    private boolean lightwork$runTasksAfterPackets(Minecraft minecraft) {
        if (lightwork$hasPacketsLeft) {
            LIGHTWORK$POSTPONED.add();
        }
        return !lightwork$hasPacketsLeft;
    }
}
