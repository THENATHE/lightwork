package com.thenathe.lightwork.engine.mixin.server.structure;

import java.util.Optional;
import net.minecraft.core.Holder;
import net.minecraft.world.item.trading.VillagerTrade;
import net.minecraft.world.level.storage.loot.functions.LootItemFunction;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

@Mixin(VillagerTrade.class)
public interface VillagerTradeAccessor {
    @Accessor("givenItemModifier")
    Optional<Holder<LootItemFunction>> lightwork$modifier();
}
