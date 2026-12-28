package com.thenathe.litelights.render.feature.lightpost;

import com.mojang.blaze3d.pipeline.RenderPipeline;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.renderpearl.api.GpuFormat;
import com.mojang.renderpearl.api.commands.RenderPass;
import com.mojang.renderpearl.api.pipeline.ColorTargetState;
import com.mojang.renderpearl.api.pipeline.CompiledRenderPipeline;
import com.mojang.renderpearl.api.pipeline.PrimitiveTopology;
import com.mojang.renderpearl.api.textures.GpuTextureView;
import com.thenathe.litelights.LiteLightsClient;
import com.thenathe.litelights.render.pipeline.GuardedRenderPass;
import com.thenathe.litelights.render.pipeline.PassLayouts;
import com.thenathe.litelights.render.post.PostContext;
import com.thenathe.litelights.render.post.PostPipelines;
import com.thenathe.litelights.render.post.PostTexture;
import java.nio.ByteBuffer;
import java.util.List;
import java.util.Optional;
import net.minecraft.client.renderer.BindGroupLayouts;
import org.joml.Vector4f;
import org.joml.Vector4fc;
import org.lwjgl.system.MemoryStack;

/**
 * Finished glows of items in one texture, side by side, for {@link MenuOutlines}. Each is worked out once from the picture the
 * game has made of the item, with the steps and shaders of the outline in the level: which pixels count and how far they spread
 * (outline_menu_prepare.fsh), across and down (outline_level_spread.fsh), then colour and edge (outline_composite.fsh). The
 * places of a sheet have the glow's whole reach around the item, so none ever reads what belongs to its neighbour.
 */
final class GlowSheet implements AutoCloseable {
    private static final RenderPipeline PREPARE = PostPipelines.fullScreen("outline_menu_prepare", "outline_menu_prepare",
        PostPipelines.samplers("ItemSampler"), PostPipelines.HALF_FLOAT, 48).build();
    private static final RenderPipeline COMPOSITE = PassLayouts.drawnInto(PostPipelines.fullScreen("outline_menu_composite", "outline_composite",
        PostPipelines.samplers("GlowSampler"), ColorTargetState.DEFAULT, 32).build(), GpuFormat.RGBA8_UNORM);
    /** Draws a finished glow with the GUI's other rectangles, blended as the outline in the level is. */
    static final RenderPipeline ON_SCREEN = RenderPipeline.builder()
        .withLocation(LiteLightsClient.id("pipeline/outline_menu"))
        .withBindGroupLayout(BindGroupLayouts.PROJECTION)
        .withBindGroupLayout(BindGroupLayouts.DYNAMIC_TRANSFORMS)
        .withBindGroupLayout(BindGroupLayouts.SAMPLER0)
        .withVertexShader("core/position_tex_color")
        .withFragmentShader(LiteLightsClient.id("outline/menu"))
        .withVertexBinding(0, DefaultVertexFormat.POSITION_TEX_COLOR)
        .withPrimitiveTopology(PrimitiveTopology.QUADS)
        .withColorTargetState(PostPipelines.MAIN_TARGET_SCREEN)
        .build();

    private static final Vector4fc NOTHING = new Vector4f(0.0f);

    /**
     * @param sigma how far the glow spreads, in pixels of the sheet
     * @param reach the room around the item, in pixels of the sheet
     * @param edge the composite's shape (see {@link EnchantmentOutline#setEdge})
     */
    record Look(float sigma, int reach, float intensity, Vector4fc edge) {
    }

    /** Where a picture is in its texture, from its lowest to its highest row as the texture has them. */
    record Picture(GpuTextureView texture, float left, float low, float right, float high) {
    }

    /** A glow to draw at a place of the sheet, whose size includes the reach on all sides. */
    record Order(Picture picture, int colour, int x, int y, int width, int height) {
    }

    private final PostTexture prepared = new PostTexture("menu outline shapes", GpuFormat.RGBA16_FLOAT, 1);
    private final PostTexture spread = new PostTexture("menu outline spread", GpuFormat.RGBA16_FLOAT, 1);
    private final PostTexture strength = new PostTexture("menu outline strength", GpuFormat.RGBA16_FLOAT, 1);
    private final PostTexture glows = new PostTexture("menu outlines", GpuFormat.RGBA8_UNORM, 1);

    /** Whether it still has what was drawn. Its memory is given back after some time without use. */
    boolean isKept() {
        return glows.isOpen();
    }

    /** The texture for this size. With another size than before, everything has to be drawn again. */
    GpuTextureView open(int width, int height) {
        return openCleared(glows, width, height);
    }

    void draw(List<Order> orders, Look look) {
        int width = glows.width();
        int height = glows.height();
        GpuTextureView preparedView = openCleared(prepared, width, height);
        GpuTextureView spreadView = openCleared(spread, width, height);
        GpuTextureView strengthView = openCleared(strength, width, height);
        prepare(orders, look, preparedView);
        float taps = Math.min(EnchantmentOutline.MAX_TAPS, (float) Math.ceil(EnchantmentOutline.TAPS_PER_SIGMA * look.sigma()));
        spread(orders, EnchantmentOutline.LEVEL_SPREAD_ACROSS, preparedView, spreadView, new Vector4f(1.0f / width, 0.0f, taps, 0.0f));
        spread(orders, EnchantmentOutline.LEVEL_SPREAD_DOWN, spreadView, strengthView, new Vector4f(0.0f, 1.0f / height, taps, 0.0f));
        colour(orders, look, strengthView, glows.view());
    }

    private static GpuTextureView openCleared(PostTexture texture, int width, int height) {
        boolean isKept = texture.isOpen() && texture.width() == width && texture.height() == height;
        GpuTextureView view = texture.ensure(width, height);
        if (!isKept) {
            RenderSystem.getDevice().createCommandEncoder().clearColorTexture(texture.texture(), NOTHING);
        }
        return view;
    }

    private static void prepare(List<Order> orders, Look look, GpuTextureView output) {
        try (RenderPass pass = open(PREPARE, output)) {
            for (Order order : orders) {
                Picture picture = order.picture();
                // The picture without the room around it, in pixels of the sheet.
                float acrossPixel = (picture.right() - picture.left()) / (order.width() - 2 * look.reach());
                float downPixel = (picture.high() - picture.low()) / (order.height() - 2 * look.reach());
                pass.setViewport(order.x(), order.y(), order.width(), order.height());
                pass.enableScissor(order.x(), order.y(), order.width(), order.height());
                pass.setUniform("ItemSampler", picture.texture(), PostContext.nearestSampler());
                draw(pass, new Vector4f(picture.left() - look.reach() * acrossPixel, picture.low() - look.reach() * downPixel,
                        order.width() * acrossPixel, order.height() * downPixel),
                    new Vector4f(picture.left(), picture.low(), picture.right(), picture.high()), new Vector4f(look.sigma(), 0.0f, 0.0f, 0.0f));
            }
        }
    }

    private static void spread(List<Order> orders, RenderPipeline pipeline, GpuTextureView input, GpuTextureView output, Vector4f step) {
        try (RenderPass pass = open(pipeline, output)) {
            pass.setUniform("InputSampler", input, PostContext.nearestSampler());
            for (Order order : orders) {
                pass.enableScissor(order.x(), order.y(), order.width(), order.height());
                draw(pass, step);
            }
        }
    }

    private static void colour(List<Order> orders, Look look, GpuTextureView input, GpuTextureView output) {
        try (RenderPass pass = open(COMPOSITE, output)) {
            pass.setUniform("GlowSampler", input, PostContext.nearestSampler());
            for (Order order : orders) {
                pass.enableScissor(order.x(), order.y(), order.width(), order.height());
                int colour = order.colour();
                draw(pass, new Vector4f((colour >> 16 & 255) / 255.0f, (colour >> 8 & 255) / 255.0f, (colour & 255) / 255.0f, look.intensity()),
                    look.edge());
            }
        }
    }

    private static RenderPass open(RenderPipeline pipeline, GpuTextureView output) {
        // Compiled before the pass opens: a pipeline that fails to compile then leaves no pass behind.
        CompiledRenderPipeline compiled = RenderSystem.getCompiledPipeline(pipeline, PassLayouts.only(PassLayouts.of(output)));
        RenderPass pass = GuardedRenderPass.open(() -> "LiteLights menu outlines", output, Optional.empty());
        try {
            pass.setPipeline(compiled);
            RenderSystem.bindDefaultUniforms(pass);
        } catch (RuntimeException failure) {
            pass.close();
            throw failure;
        }
        return pass;
    }

    private static void draw(RenderPass pass, Vector4fc... values) {
        try (MemoryStack stack = MemoryStack.stackPush()) {
            ByteBuffer push = stack.malloc(16 * values.length);
            for (int index = 0; index < values.length; index++) {
                values[index].get(16 * index, push);
            }
            pass.pushConstants(push);
            pass.draw(3, 1, 0, 0);
        }
    }

    @Override
    public void close() {
        prepared.close();
        spread.close();
        strength.close();
        glows.close();
    }

    static RenderPipeline[] pipelines() {
        return new RenderPipeline[] {PREPARE, COMPOSITE, ON_SCREEN};
    }
}
