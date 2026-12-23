package com.thenathe.headroom.mixin.server.data;

import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.thenathe.headroom.server.data.PartialData;
import net.minecraft.commands.arguments.NbtPathArgument;
import net.minecraft.server.commands.ExecuteCommand;
import net.minecraft.server.commands.data.DataAccessor;
import org.spongepowered.asm.mixin.Mixin;

@Mixin(ExecuteCommand.class)
abstract class ExecuteCommandMixin {
    /** {@code execute if data}. */
    @WrapMethod(method = "checkMatchingData")
    private static int headroom$checkField(DataAccessor accessor, NbtPathArgument.NbtPath path, Operation<Integer> original) {
        PartialData partial = PartialData.canRead(accessor) ? PartialData.of(accessor, path) : null;
        return partial == null ? original.call(accessor, path) : partial.countMatching(path);
    }
}
