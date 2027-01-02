package com.thenathe.lightwork.engine.mixin.client.distance;

import com.thenathe.lightwork.engine.terrain.LongDistance;
import net.minecraft.client.Options;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyArg;
import org.spongepowered.asm.mixin.injection.Slice;

@Mixin(Options.class)
abstract class RenderDistanceRangeMixin {
    /** Sodium takes the range of its own slider from this one. */
    @ModifyArg(method = "<init>", index = 1,
            slice = @Slice(from = @At(value = "CONSTANT", args = "stringValue=options.renderDistance")),
            at = @At(value = "INVOKE", target = "Lnet/minecraft/client/OptionInstance$IntRange;<init>(IIZ)V", ordinal = 0))
    private static int lightwork$goFurther(int largest) {
        return LongDistance.largest(largest);
    }
}
