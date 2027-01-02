package com.thenathe.lightwork.engine.mixin.server.data;

import java.util.List;
import java.util.function.Predicate;
import net.minecraft.commands.arguments.selector.EntitySelectorParser;
import net.minecraft.world.entity.Entity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

@Mixin(EntitySelectorParser.class)
public interface EntitySelectorParserAccessor {
    @Accessor("predicates")
    List<Predicate<Entity>> lightwork$predicates();
}
