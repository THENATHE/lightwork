package com.thenathe.headroom.mixin.server.items;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.thenathe.headroom.core.CheckMode;
import com.thenathe.headroom.server.ServerRows;
import com.thenathe.headroom.server.items.ItemRest;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.MoverType;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Leaves out the parts of the tick that look around, see {@link ItemRest}. In check mode they are done and compared. */
@Mixin(ItemEntity.class)
abstract class ItemEntityMixin extends Entity {
    @Unique
    private final ItemRest headroom$rest = new ItemRest(ServerRows.RESTING_ITEMS);

    private ItemEntityMixin(EntityType<?> type, Level level) {
        super(type, level);
    }

    @WrapOperation(method = "tick", at = @At(value = "INVOKE", target = "Lnet/minecraft/world/entity/Entity;tick()V"))
    private void headroom$tickBase(ItemEntity item, Operation<Void> original) {
        if (!(level() instanceof ServerLevel level) || !headroom$rest.start(item, level)) {
            original.call(item);
        } else if (CheckMode.isOn()) {
            Vec3 before = getDeltaMovement();
            original.call(item);
            headroom$compare("what moves a resting item", before, getDeltaMovement());
        }
    }

    @WrapOperation(method = "tick", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/world/level/Level;noCollision(Lnet/minecraft/world/entity/Entity;Lnet/minecraft/world/phys/AABB;)Z"))
    private boolean headroom$isFree(Level level, Entity item, AABB box, Operation<Boolean> original) {
        if (!headroom$rest.isResting()) {
            return original.call(level, item, box);
        }
        if (!CheckMode.isOn()) {
            return true;
        }
        return CheckMode.compare(ServerRows.RESTING_ITEMS, "whether a resting item is free", true, () -> original.call(level, item, box));
    }

    @WrapOperation(method = "tick", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/world/entity/item/ItemEntity;move(Lnet/minecraft/world/entity/MoverType;Lnet/minecraft/world/phys/Vec3;)V"))
    private void headroom$fall(ItemEntity item, MoverType type, Vec3 movement, Operation<Void> original) {
        if (!(level() instanceof ServerLevel)) {
            original.call(item, type, movement);
            return;
        }
        Vec3 expected = ItemRest.movementAfterFalling(movement, getBlockSpeedFactor());
        if (!headroom$rest.isResting()) {
            original.call(item, type, movement);
            headroom$rest.compareMove(expected, getDeltaMovement());
        } else if (CheckMode.isOn()) {
            Vec3 place = position();
            original.call(item, type, movement);
            headroom$compare("where a resting item is", place, position());
            headroom$compare("the movement of a resting item", expected, getDeltaMovement());
        } else {
            setDeltaMovement(expected);
        }
    }

    @WrapOperation(method = "tick", at = {
            @At(value = "INVOKE", target = "Lnet/minecraft/world/entity/item/ItemEntity;applyEffectsFromBlocks()V"),
            @At(value = "INVOKE", target = "Lnet/minecraft/world/entity/item/ItemEntity;applyEffectsFromBlocksForLastMovements()V")
    })
    private void headroom$touchBlocks(ItemEntity item, Operation<Void> original) {
        if (!headroom$rest.isResting()) {
            original.call(item);
        } else if (CheckMode.isOn()) {
            Vec3 before = getDeltaMovement();
            original.call(item);
            headroom$compare("what blocks do to a resting item", before, getDeltaMovement());
        }
    }

    @WrapOperation(method = "tick", at = @At(value = "INVOKE", target = "Lnet/minecraft/world/entity/item/ItemEntity;updateFluidInteraction()Z"))
    private boolean headroom$lookForFluids(ItemEntity item, Operation<Boolean> original) {
        if (!headroom$rest.isResting()) {
            return original.call(item);
        }
        if (!CheckMode.isOn()) {
            return false;
        }
        return CheckMode.compare(ServerRows.RESTING_ITEMS, "whether a resting item is in a fluid", false, () -> original.call(item));
    }

    @Inject(method = "tick", at = @At("RETURN"))
    private void headroom$endTick(CallbackInfo info) {
        if (level() instanceof ServerLevel level && !isRemoved() && ServerRows.RESTING_ITEMS.isActive()) {
            headroom$rest.end((ItemEntity) (Object) this, level);
        }
    }

    @Unique
    private static void headroom$compare(String what, Vec3 ours, Vec3 games) {
        CheckMode.compare(ServerRows.RESTING_ITEMS, what, ours, () -> games);
    }
}
