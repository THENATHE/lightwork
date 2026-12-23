package com.thenathe.headroom.mixin.client.network;

import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import com.thenathe.headroom.network.client.BudgetedPackets;
import com.thenathe.headroom.network.client.PacketBudget;
import net.minecraft.network.PacketProcessor;
import org.jspecify.annotations.Nullable;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;

/** The server has a queue of this kind too, which never gets a budget. */
@Mixin(PacketProcessor.class)
abstract class PacketQueueMixin implements BudgetedPackets {
    @Unique
    private @Nullable PacketBudget headroom$budget;
    @Unique
    private boolean headroom$hasHandledOne;

    @Shadow
    public abstract void processQueuedPackets();

    @Override
    public boolean headroom$handleWithin(PacketBudget budget) {
        headroom$budget = budget;
        headroom$hasHandledOne = false;
        budget.startFrame(System.nanoTime());
        try {
            processQueuedPackets();
        } finally {
            headroom$budget = null;
        }
        return budget.finishFrame();
    }

    @ModifyExpressionValue(method = "processQueuedPackets", at = @At(value = "INVOKE", target = "Ljava/util/Queue;isEmpty()Z"))
    private boolean headroom$stopWhenSpent(boolean isEmpty) {
        if (isEmpty || headroom$budget == null) {
            return isEmpty;
        }
        if (headroom$hasHandledOne && headroom$budget.isSpent(System.nanoTime())) {
            return true;
        }
        headroom$hasHandledOne = true;
        return false;
    }
}
