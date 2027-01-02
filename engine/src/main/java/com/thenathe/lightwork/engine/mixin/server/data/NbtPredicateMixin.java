package com.thenathe.lightwork.engine.mixin.server.data;

import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.thenathe.lightwork.engine.server.data.PartialData;
import net.minecraft.advancements.predicates.NbtPredicate;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.entity.Entity;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;

@Mixin(NbtPredicate.class)
abstract class NbtPredicateMixin {
    @Shadow
    @Final
    private CompoundTag tag;

    /** The game compares what is in the predicate and nothing else, so nothing else has to be read. */
    @WrapMethod(method = "matches(Lnet/minecraft/world/entity/Entity;)Z")
    private boolean lightwork$readOnlyExpected(Entity entity, Operation<Boolean> original) {
        PartialData partial = PartialData.of(entity, tag.keySet());
        return partial == null ? original.call(entity) : partial.matches(tag);
    }
}
