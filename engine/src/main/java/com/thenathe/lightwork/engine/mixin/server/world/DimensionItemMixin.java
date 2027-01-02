package com.thenathe.lightwork.engine.mixin.server.world;

import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.thenathe.lightwork.engine.core.Counter;
import com.thenathe.lightwork.engine.world.WorldRows;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.item.ItemEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;

/** The items don't get older either, so nothing is lost by it. Hoppers still take them. */
@Mixin(ItemEntity.class)
abstract class DimensionItemMixin {
    @Unique
    private static final Counter LIGHTWORK$LEFT_OUT = Counter.of("world.dimension_items.left_out");

    @WrapMethod(method = "tick")
    private void lightwork$waitForPlayers(Operation<Void> original) {
        if (WorldRows.DIMENSION_ITEMS.isActive() && ((ItemEntity) (Object) this).level() instanceof ServerLevel level && level.players().isEmpty()) {
            LIGHTWORK$LEFT_OUT.add();
        } else {
            original.call();
        }
    }
}
