package com.thenathe.headroom.mixin.client;

import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.thenathe.headroom.client.SignLetters;
import com.thenathe.litelights.api.VulkanOnly;
import java.util.List;
import net.minecraft.client.renderer.feature.FeatureFrameContext;
import net.minecraft.client.renderer.feature.TextFeatureRenderer;
import org.spongepowered.asm.mixin.Mixin;

@Mixin(TextFeatureRenderer.class)
abstract class SignOrderMixin {
    @WrapMethod(method = "buildGroup")
    private void headroom$lookForSigns(FeatureFrameContext context, List<TextFeatureRenderer.Submit> texts, Operation<Void> original) {
        if (VulkanOnly.switchedOff()) {
            original.call(context, texts);
            return;
        }
        SignLetters.start(texts);
        try {
            original.call(context, texts);
        } finally {
            SignLetters.end();
        }
    }
}
