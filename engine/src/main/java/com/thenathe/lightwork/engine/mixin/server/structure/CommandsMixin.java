package com.thenathe.lightwork.engine.mixin.server.structure;

import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.thenathe.lightwork.engine.server.structure.LocateLater;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.commands.ParseBox;
import org.spongepowered.asm.mixin.Mixin;

@Mixin(Commands.class)
abstract class CommandsMixin {
    @WrapMethod(method = "performCommand")
    private static void lightwork$noteWhatWasTyped(CommandSourceStack source, ParseBox.Result command, String text, Operation<Void> original) {
        String outer = LocateLater.beginCommand(text);
        try {
            original.call(source, command, text);
        } finally {
            LocateLater.endCommand(outer);
        }
    }
}
