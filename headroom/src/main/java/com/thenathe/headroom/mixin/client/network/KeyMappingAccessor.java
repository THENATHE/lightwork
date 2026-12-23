package com.thenathe.headroom.mixin.client.network;

import net.minecraft.client.KeyMapping;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

@Mixin(KeyMapping.class)
public interface KeyMappingAccessor {
    /** Presses that no tick has handled yet. */
    @Accessor("clickCount")
    int headroom$waitingClicks();
}
