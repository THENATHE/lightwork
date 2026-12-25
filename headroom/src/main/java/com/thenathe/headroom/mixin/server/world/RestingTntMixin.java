package com.thenathe.headroom.mixin.server.world;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.thenathe.headroom.core.CheckMode;
import com.thenathe.headroom.server.items.ItemRest;
import com.thenathe.headroom.world.WorldRows;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.MoverType;
import net.minecraft.world.entity.item.PrimedTnt;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** The same as for items that lie still, see {@link ItemRest}. The fuse burns down as always. */
@Mixin(PrimedTnt.class)
abstract class RestingTntMixin extends Entity {
    @Unique
    private final ItemRest headroom$rest = new ItemRest(WorldRows.RESTING_TNT);

    private RestingTntMixin(EntityType<?> type, Level level) {
        super(type, level);
    }

    @WrapOperation(method = "tick", at = @At(value = "INVOKE", target = "Lnet/minecraft/world/entity/item/PrimedTnt;handlePortal()V"))
    private void headroom$lookForPortal(PrimedTnt tnt, Operation<Void> original) {
        if (!(level() instanceof ServerLevel level) || !headroom$rest.start(tnt, level) || CheckMode.isOn()) {
            original.call(tnt);
        }
    }

    @WrapOperation(method = "tick", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/world/entity/item/PrimedTnt;move(Lnet/minecraft/world/entity/MoverType;Lnet/minecraft/world/phys/Vec3;)V"))
    private void headroom$fall(PrimedTnt tnt, MoverType type, Vec3 movement, Operation<Void> original) {
        if (!(level() instanceof ServerLevel)) {
            original.call(tnt, type, movement);
            return;
        }
        Vec3 expected = ItemRest.movementAfterFalling(movement, getBlockSpeedFactor());
        if (!headroom$rest.isResting()) {
            original.call(tnt, type, movement);
            headroom$rest.compareMove(expected, getDeltaMovement());
        } else if (CheckMode.isOn()) {
            Vec3 place = position();
            original.call(tnt, type, movement);
            headroom$compare("where resting TNT is", place, position());
            headroom$compare("the movement of resting TNT", expected, getDeltaMovement());
        } else {
            setDeltaMovement(expected);
        }
    }

    @WrapOperation(method = "tick", at = @At(value = "INVOKE", target = "Lnet/minecraft/world/entity/item/PrimedTnt;applyEffectsFromBlocks()V"))
    private void headroom$touchBlocks(PrimedTnt tnt, Operation<Void> original) {
        if (!headroom$rest.isResting()) {
            original.call(tnt);
        } else if (CheckMode.isOn()) {
            Vec3 before = getDeltaMovement();
            original.call(tnt);
            headroom$compare("what blocks do to resting TNT", before, getDeltaMovement());
        }
    }

    @WrapOperation(method = "tick", at = @At(value = "INVOKE", target = "Lnet/minecraft/world/entity/item/PrimedTnt;updateFluidInteraction()Z"))
    private boolean headroom$lookForFluids(PrimedTnt tnt, Operation<Boolean> original) {
        if (!headroom$rest.isResting()) {
            return original.call(tnt);
        }
        if (!CheckMode.isOn()) {
            return false;
        }
        return CheckMode.compare(WorldRows.RESTING_TNT, "whether resting TNT is in a fluid", false, () -> original.call(tnt));
    }

    @Inject(method = "tick", at = @At("RETURN"))
    private void headroom$endTick(CallbackInfo info) {
        if (level() instanceof ServerLevel level && !isRemoved() && WorldRows.RESTING_TNT.isActive()) {
            headroom$rest.end((PrimedTnt) (Object) this, level);
        }
    }

    @Unique
    private static void headroom$compare(String what, Vec3 ours, Vec3 games) {
        CheckMode.compare(WorldRows.RESTING_TNT, what, ours, () -> games);
    }
}
