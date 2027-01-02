package com.thenathe.lightwork.engine.mixin.server.structure;

import net.minecraft.commands.CommandResultCallback;
import net.minecraft.commands.CommandSource;
import net.minecraft.commands.CommandSourceStack;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

@Mixin(CommandSourceStack.class)
public interface CommandSourceStackAccessor {
    @Accessor("source")
    CommandSource lightwork$source();

    @Accessor("silent")
    boolean lightwork$isSilent();

    @Accessor("resultCallback")
    CommandResultCallback lightwork$resultCallback();
}
