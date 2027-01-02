package com.thenathe.lightwork.engine.mixin.client;

import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.thenathe.lightwork.engine.client.TextCache;
import net.minecraft.client.gui.Font;
import net.minecraft.network.chat.Style;
import net.minecraft.util.FormattedCharSequence;
import net.minecraft.util.StringDecomposer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;

@Mixin(Font.class)
abstract class FontMixin {
    @WrapMethod(method = "prepareText(Lnet/minecraft/util/FormattedCharSequence;FFIZZI)Lnet/minecraft/client/gui/Font$PreparedText;")
    private Font.PreparedText lightwork$rememberText(FormattedCharSequence text, float x, float y, int color, boolean hasShadow,
                                                    boolean includesEmpty, int background, Operation<Font.PreparedText> original) {
        return TextCache.get((Font) (Object) this, text::accept, x, y, color, background, hasShadow, includesEmpty,
                () -> original.call(text, x, y, color, hasShadow, includesEmpty, background));
    }

    /** In a language written from right to left the game puts the letters in order first, which is left to it. */
    @WrapMethod(method = "prepareText(Ljava/lang/String;FFIZI)Lnet/minecraft/client/gui/Font$PreparedText;")
    private Font.PreparedText lightwork$rememberString(String text, float x, float y, int color, boolean hasShadow, int background,
                                                      Operation<Font.PreparedText> original) {
        if (isBidirectional()) {
            return original.call(text, x, y, color, hasShadow, background);
        }
        return TextCache.get((Font) (Object) this, letters -> StringDecomposer.iterateFormatted(text, Style.EMPTY, letters),
                x, y, color, background, hasShadow, false, () -> original.call(text, x, y, color, hasShadow, background));
    }

    @Shadow
    public abstract boolean isBidirectional();
}
