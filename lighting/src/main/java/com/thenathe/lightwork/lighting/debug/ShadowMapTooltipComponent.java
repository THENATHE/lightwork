package com.thenathe.lightwork.lighting.debug;

import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.renderpearl.api.commands.RenderPass;
import com.mojang.renderpearl.api.textures.FilterMode;
import com.mojang.renderpearl.api.textures.GpuTextureView;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.inventory.tooltip.ClientTooltipComponent;

public class ShadowMapTooltipComponent implements ClientTooltipComponent {
    public final GpuTextureView texture;
    /** The part of the texture that is shown. */
    public final RenderPass.RenderArea area;
    public final int width;
    public final float scale;

    public ShadowMapTooltipComponent(GpuTextureView texture, int width) {
        this(texture, new RenderPass.RenderArea(texture), width);
    }

    public ShadowMapTooltipComponent(GpuTextureView texture, RenderPass.RenderArea area, int width) {
        this.texture = texture;
        this.area = area;
        this.width = width;
        scale = width / (float) area.width();
    }

    @Override
    public int getWidth(Font font) {
        return width;
    }

    @Override
    public int getHeight(Font font) {
        return (int) (area.height() * scale);
    }

    @Override
    public void extractImage(Font font, int x, int y, int w, int h, GuiGraphicsExtractor graphics) {
        graphics.blit(
                texture,
                RenderSystem.getSamplerCache().getClampToEdge(FilterMode.NEAREST),
                x,
                y,
                x + getWidth(font),
                y + getHeight(font),
                area.x() / (float) texture.getWidth(0),
                (area.x() + area.width()) / (float) texture.getWidth(0),
                (area.y() + area.height()) / (float) texture.getHeight(0), // flip
                area.y() / (float) texture.getHeight(0)
        );
    }
}
