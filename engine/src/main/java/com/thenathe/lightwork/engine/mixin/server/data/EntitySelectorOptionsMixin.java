package com.thenathe.lightwork.engine.mixin.server.data;

import com.llamalad7.mixinextras.sugar.Local;
import com.thenathe.lightwork.engine.server.data.NbtSelector;
import net.minecraft.commands.arguments.selector.options.EntitySelectorOptions;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyVariable;

@Mixin(EntitySelectorOptions.class)
abstract class EntitySelectorOptionsMixin {
    @ModifyVariable(method = "register", at = @At("HEAD"), argsOnly = true)
    private static EntitySelectorOptions.Modifier lightwork$readOnlyExpected(EntitySelectorOptions.Modifier option, @Local(argsOnly = true) String name) {
        return name.equals("nbt") ? new NbtSelector(option) : option;
    }
}
