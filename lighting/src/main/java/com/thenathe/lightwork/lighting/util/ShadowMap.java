package com.thenathe.lightwork.lighting.util;

import com.mojang.blaze3d.pipeline.TextureTarget;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.renderpearl.api.GpuFormat;
import com.mojang.renderpearl.api.commands.RenderPass;
import com.mojang.renderpearl.api.commands.RenderPassDescriptor;
import com.mojang.renderpearl.api.pipeline.RenderPassLayout;
import com.mojang.renderpearl.api.textures.GpuTextureView;
import java.util.function.Consumer;
import java.util.function.Supplier;
import net.minecraft.client.renderer.RenderPassLayouts;
import org.joml.Vector4f;
import org.jspecify.annotations.Nullable;

/** A depth texture, with a colour texture for the tint of translucent blocks if {@link #hasColor} is set. */
public final class ShadowMap implements AutoCloseable {
    // (1, 1, 1, 0) leaves light as it is, since the equation is mix(light.rgb * tint.rgb, light.rgb, tint.a)
    private static final Vector4f NO_TINT = new Vector4f(1f, 1f, 1f, 0f);

    private static final RenderPassLayout HALF_DEPTH = RenderPassLayout.simple("Lightwork lighting shadow map", GpuFormat.D16_UNORM);
    private static final RenderPassLayout COLOR_HALF_DEPTH = RenderPassLayout.simple("Lightwork lighting tint map", GpuFormat.RGBA8_UNORM, GpuFormat.D16_UNORM);

    private static int count;
    private static @Nullable ShadowMap empty;

    public final int width;
    public final int height;
    public final boolean hasColor;
    private final boolean hasHalfDepth;
    private final TextureTarget target;

    public ShadowMap(int width, int height, boolean hasColor, String name) {
        this(width, height, hasColor, false, name);
    }

    /** {@code hasHalfDepth} is for 16 bits instead of 32, which takes an even scale. */
    public ShadowMap(int width, int height, boolean hasColor, boolean hasHalfDepth, String name) {
        this.width = width;
        this.height = height;
        this.hasColor = hasColor;
        this.hasHalfDepth = hasHalfDepth;
        target = new TextureTarget(name, width, height, hasColor ? GpuFormat.RGBA8_UNORM : null, hasHalfDepth ? GpuFormat.D16_UNORM : GpuFormat.D32_FLOAT);
        count++;
    }

    /** How many there are at the moment. */
    public static int getCount() {
        return count;
    }

    /** Bound in place of a map that a light doesn't have, nothing in it casts a shadow. */
    public static ShadowMap getEmpty() {
        if (empty == null) {
            var map = new ShadowMap(1, 1, true, "Empty shadow map");
            map.update(() -> "Clear empty shadow map", pass -> {
            });
            empty = map;
        }

        return empty;
    }

    public GpuTextureView getDepth() {
        return target.getDepthTextureView();
    }

    public GpuTextureView getColor() {
        return target.getColorTextureView();
    }

    /** Clears the map and draws into it. */
    public void update(Supplier<String> label, Consumer<RenderPass> draw) {
        update(label, NO_TINT, draw);
    }

    public void update(Supplier<String> label, Vector4f clearColor, Consumer<RenderPass> draw) {
        update(label, clearColor, new RenderPass.RenderArea(0, 0, width, height), draw);
    }

    /** Clears a part of the map and draws into it. The rest stays as it is. */
    public void update(Supplier<String> label, RenderPass.RenderArea area, Consumer<RenderPass> draw) {
        update(label, NO_TINT, area, draw);
    }

    private void update(Supplier<String> label, Vector4f clearColor, RenderPass.RenderArea area, Consumer<RenderPass> draw) {
        var descriptor = RenderPassDescriptor.builder(label, layout());

        if (hasColor) {
            descriptor.withAttachment(getColor(), clearColor);
        }

        descriptor.withAttachment(getDepth(), 0f);
        draw(descriptor, area, draw);
    }

    /** Draws on top of what is there. Nothing outside of {@code area} can be reached. */
    public void add(Supplier<String> label, RenderPass.RenderArea area, Consumer<RenderPass> draw) {
        var descriptor = RenderPassDescriptor.builder(label, layout());

        if (hasColor) {
            descriptor.withAttachment(getColor());
        }

        descriptor.withAttachment(getDepth());
        draw(descriptor, area, draw);
    }

    private RenderPassLayout layout() {
        if (hasHalfDepth) {
            return hasColor ? COLOR_HALF_DEPTH : HALF_DEPTH;
        }

        return hasColor ? RenderPassLayouts.COLOR_DEPTH : RenderPassLayouts.DEPTH_ONLY;
    }

    private static void draw(RenderPassDescriptor.Builder descriptor, RenderPass.RenderArea area, Consumer<RenderPass> draw) {
        try (var pass = RenderSystem.getDevice().createCommandEncoder().createRenderPass(descriptor.build(area))) {
            draw.accept(pass);
        }
    }

    @Override
    public void close() {
        count--;
        target.destroyBuffers();
    }
}
