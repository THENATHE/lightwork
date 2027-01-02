package com.thenathe.lightwork.engine.mixin.client;

import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.thenathe.lightwork.api.VulkanOnly;
import com.thenathe.lightwork.engine.client.SignLetters;
import java.util.List;
import net.minecraft.client.renderer.feature.FeatureFrameContext;
import net.minecraft.client.renderer.feature.TextFeatureRenderer;
import org.spongepowered.asm.mixin.Mixin;

@Mixin(TextFeatureRenderer.class)
abstract class SignOrderMixin {
    @WrapMethod(method = "buildGroup")
    private void lightwork$lookForSigns(FeatureFrameContext context, List<TextFeatureRenderer.Submit> texts, Operation<Void> original) {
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
