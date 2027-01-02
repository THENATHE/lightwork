package com.thenathe.lightwork.engine.mixin.server.world;

import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.thenathe.lightwork.engine.core.CheckMode;
import com.thenathe.lightwork.engine.world.WorldRows;
import java.util.List;
import net.minecraft.advancements.predicates.ItemPredicate;
import net.minecraft.advancements.triggers.InventoryChangeTrigger;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.item.ItemStack;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;

/**
 * For several items, the game goes through all slots with all of the items. Each has to be in some slot, so the first one
 * that isn't there settles it.
 */
@Mixin(InventoryChangeTrigger.TriggerInstance.class)
abstract class InventoryCriterionMixin {
    @Shadow
    @Final
    private InventoryChangeTrigger.TriggerInstance.Slots slots;
    @Shadow
    @Final
    private List<ItemPredicate> items;

    @WrapMethod(method = "matches")
    private boolean lightwork$stopAtFirstMissing(Inventory inventory, ItemStack changed, int full, int empty, int occupied, Operation<Boolean> original) {
        if (items.size() < 2 || !WorldRows.INVENTORY_TRIGGER.isActive()) {
            return original.call(inventory, changed, full, empty, occupied);
        }
        boolean matches = slots.matches(full, empty, occupied) && lightwork$hasAll(inventory);
        if (CheckMode.isOn()) {
            return CheckMode.compare(WorldRows.INVENTORY_TRIGGER, "whether a player has several items", matches,
                    () -> original.call(inventory, changed, full, empty, occupied));
        }
        return matches;
    }

    @Unique
    private boolean lightwork$hasAll(Inventory inventory) {
        for (ItemPredicate item : items) {
            if (!lightwork$has(inventory, item)) {
                return false;
            }
        }
        return true;
    }

    @Unique
    private static boolean lightwork$has(Inventory inventory, ItemPredicate item) {
        for (int slot = 0; slot < inventory.getContainerSize(); slot++) {
            ItemStack stack = inventory.getItem(slot);
            if (!stack.isEmpty() && item.test(stack)) {
                return true;
            }
        }
        return false;
    }
}
