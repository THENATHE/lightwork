package com.thenathe.lightwork.engine.mixin.server.structure;

import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.thenathe.lightwork.engine.server.structure.LocateLater;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.arguments.ResourceOrTagArgument;
import net.minecraft.server.commands.LocateCommand;
import net.minecraft.world.level.levelgen.structure.Structure;
import org.spongepowered.asm.mixin.Mixin;

@Mixin(LocateCommand.class)
abstract class LocateCommandMixin {
    @WrapMethod(method = "locateStructure")
    private static int lightwork$locateLater(CommandSourceStack source, ResourceOrTagArgument.Result<Structure> structure, Operation<Integer> original) {
        return LocateLater.locate(source, structure, original::call);
    }
}
