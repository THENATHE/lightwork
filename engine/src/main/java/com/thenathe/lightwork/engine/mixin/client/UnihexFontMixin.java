package com.thenathe.lightwork.engine.mixin.client;

import com.llamalad7.mixinextras.injector.ModifyReturnValue;
import com.mojang.blaze3d.font.GlyphProvider;
import com.thenathe.lightwork.engine.client.PackedGlyphs;
import com.thenathe.lightwork.engine.client.StartupRows;
import com.thenathe.lightwork.engine.core.CheckMode;
import net.minecraft.client.gui.font.providers.UnihexProvider;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

@Mixin(UnihexProvider.Definition.class)
abstract class UnihexFontMixin {
    @ModifyReturnValue(method = "load", at = @At("RETURN"))
    private GlyphProvider lightwork$pack(GlyphProvider font) {
        if (!PackedGlyphs.isWanted()) {
            return font;
        }
        int[] codepoints = font.getSupportedGlyphs().toIntArray();
        PackedGlyphs packed = new PackedGlyphs(codepoints, codepoint -> (PackedGlyphs.Source) font.getGlyph(codepoint));
        if (!CheckMode.isOn()) {
            return packed;
        }
        return CheckMode.compare(StartupRows.PACKED_UNIFONT, "the fallback font", packed, () -> font, (ours, vanilla) -> {
            for (int codepoint : codepoints) {
                if (!packed.isSame(codepoint, (PackedGlyphs.Source) vanilla.getGlyph(codepoint))) {
                    return false;
                }
            }
            return true;
        });
    }
}
