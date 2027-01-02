package com.thenathe.lightwork.engine.mixin.client;

import com.thenathe.lightwork.engine.client.PackedGlyphs;
import net.minecraft.client.gui.font.providers.UnihexProvider;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;

@Mixin(targets = "net.minecraft.client.gui.font.providers.UnihexProvider$Glyph")
abstract class UnihexGlyphMixin implements PackedGlyphs.Source {
    @Shadow
    @Final
    private UnihexProvider.LineData contents;
    @Shadow
    @Final
    private int left;
    @Shadow
    @Final
    private int right;

    @Override
    public int lightwork$row(int index) {
        return contents.line(index);
    }

    @Override
    public int lightwork$left() {
        return left;
    }

    @Override
    public int lightwork$right() {
        return right;
    }
}
