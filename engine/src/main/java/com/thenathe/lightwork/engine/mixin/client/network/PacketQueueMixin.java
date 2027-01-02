package com.thenathe.lightwork.engine.mixin.client.network;

import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import com.thenathe.lightwork.engine.network.client.BudgetedPackets;
import com.thenathe.lightwork.engine.network.client.PacketBudget;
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
    private @Nullable PacketBudget lightwork$budget;
    @Unique
    private boolean lightwork$hasHandledOne;

    @Shadow
    public abstract void processQueuedPackets();

    @Override
    public boolean lightwork$handleWithin(PacketBudget budget) {
        lightwork$budget = budget;
        lightwork$hasHandledOne = false;
        budget.startFrame(System.nanoTime());
        try {
            processQueuedPackets();
        } finally {
            lightwork$budget = null;
        }
        return budget.finishFrame();
    }

    @ModifyExpressionValue(method = "processQueuedPackets", at = @At(value = "INVOKE", target = "Ljava/util/Queue;isEmpty()Z"))
    private boolean lightwork$stopWhenSpent(boolean isEmpty) {
        if (isEmpty || lightwork$budget == null) {
            return isEmpty;
        }
        if (lightwork$hasHandledOne && lightwork$budget.isSpent(System.nanoTime())) {
            return true;
        }
        lightwork$hasHandledOne = true;
        return false;
    }
}
