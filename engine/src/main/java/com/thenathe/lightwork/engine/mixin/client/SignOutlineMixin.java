package com.thenathe.lightwork.engine.mixin.client;

import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.thenathe.lightwork.api.VulkanOnly;
import com.thenathe.lightwork.engine.client.TextCache;
import net.minecraft.client.gui.Font;
import net.minecraft.util.FormattedCharSequence;
import org.spongepowered.asm.mixin.Mixin;

@Mixin(Font.class)
abstract class SignOutlineMixin {
    @WrapMethod(method = "prepare8xTextOutline")
    private Font.PreparedText lightwork$rememberOutline(FormattedCharSequence text, float x, float y, int color, Operation<Font.PreparedText> original) {
        if (VulkanOnly.switchedOff()) {
            return original.call(text, x, y, color);
        }
        return TextCache.getOutline((Font) (Object) this, text::accept, x, y, color, () -> original.call(text, x, y, color));
    }
}
