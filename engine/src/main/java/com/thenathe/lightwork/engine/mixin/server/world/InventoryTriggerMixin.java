package com.thenathe.lightwork.engine.mixin.server.world;

import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.thenathe.lightwork.engine.core.Counter;
import com.thenathe.lightwork.engine.world.WorldRows;
import net.minecraft.advancements.triggers.InventoryChangeTrigger;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.item.ItemStack;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;

/** Counting all slots of a player is only worth it if an advancement or a recipe is still waiting for an item. */
@Mixin(InventoryChangeTrigger.class)
abstract class InventoryTriggerMixin {
    @Unique
    private static final Counter LIGHTWORK$LEFT_OUT = Counter.of("world.inventory_trigger.left_out");

    @WrapMethod(method = "trigger(Lnet/minecraft/server/level/ServerPlayer;Lnet/minecraft/world/entity/player/Inventory;Lnet/minecraft/world/item/ItemStack;)V")
    private void lightwork$onlyIfWaiting(ServerPlayer player, Inventory inventory, ItemStack changed, Operation<Void> original) {
        if (WorldRows.INVENTORY_TRIGGER.isActive()) {
            var waiting = player.getAdvancements().getTriggerMapForType((InventoryChangeTrigger) (Object) this);
            if (waiting == null || waiting.isEmpty()) {
                LIGHTWORK$LEFT_OUT.add();
                return;
            }
        }
        original.call(player, inventory, changed);
    }
}
