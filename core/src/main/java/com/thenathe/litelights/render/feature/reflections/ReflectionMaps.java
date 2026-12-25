package com.thenathe.litelights.render.feature.reflections;

import com.mojang.blaze3d.pipeline.RenderPipeline;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.renderpearl.api.GpuFormat;
import com.mojang.renderpearl.api.commands.RenderPass;
import com.mojang.renderpearl.api.pipeline.PrimitiveTopology;
import com.mojang.renderpearl.api.textures.FilterMode;
import com.mojang.renderpearl.api.textures.GpuTexture;
import com.mojang.renderpearl.api.textures.GpuTextureView;
import com.thenathe.litelights.LiteLightsClient;
import com.thenathe.litelights.render.LiteLightsRenderer;
import com.thenathe.litelights.render.feature.clouds.LayeredClouds;
import com.thenathe.litelights.render.pipeline.GuardedRenderPass;
import com.thenathe.litelights.render.post.PostPipelines;
import java.nio.ByteBuffer;
import java.util.Optional;
import net.minecraft.client.renderer.BindGroupLayouts;
import org.jspecify.annotations.Nullable;
import org.lwjgl.system.MemoryStack;

/**
 * What the Screen-space and Ray Traced reflections look things up in besides the copy of the scene: a map of the sky
 * and the depth of the screen in tiles. Both are in one texture, as the terrain's shaders have next to no room for more
 * (shaders/include/reflections/layout.glsl). Drawn in two small passes right after the scene is copied.
 */
final class ReflectionMaps implements AutoCloseable {
    // as in layout.glsl
    static final int WIDTH = 1024;
    static final int HEIGHT = 512;
    static final int TILES_ACROSS = 512;
    static final int TILES_DOWN = 384;
    private static final int SMALLEST_TILE = 8;

    static final RenderPipeline TILES = PostPipelines.fullScreen("reflection_tiles", LiteLightsClient.id("reflections/tiles"),
        PostPipelines.samplers("InScene"), PostPipelines.HALF_FLOAT, 16).build();
    static final RenderPipeline TILE_MAP = PostPipelines.fullScreen("reflection_tile_map", LiteLightsClient.id("reflections/tile_map"),
            PostPipelines.samplers("InTiles"), PostPipelines.HALF_FLOAT, 0)
        .withVertexShader(LiteLightsClient.id("reflections/half")).withShaderDefine("LITE_RIGHT_HALF")
        .withPrimitiveTopology(PrimitiveTopology.TRIANGLES).build();
    static final RenderPipeline SKY_MAP = PostPipelines.fullScreen("reflection_sky_map", LiteLightsClient.id("skyfog/sky"),
            PostPipelines.samplers("InClouds"), PostPipelines.HALF_FLOAT, 16)
        .withVertexShader(LiteLightsClient.id("reflections/half")).withShaderDefine("LITE_SKY_MAP")
        .withBindGroupLayout(BindGroupLayouts.FOG)
        .withPrimitiveTopology(PrimitiveTopology.TRIANGLES).build();

    private static final int USAGE = GpuTexture.USAGE_TEXTURE_BINDING | GpuTexture.USAGE_RENDER_ATTACHMENT;

    /** Of this frame and, for surfaces that are drawn before the scene is copied, of the last one. */
    private final Texture[] maps = {new Texture("reflection maps A"), new Texture("reflection maps B")};
    private final Texture tiles = new Texture("reflection tiles");
    private int newest;

    /** The width of a tile in pixels: as small as fits all of the screen. */
    static int tileSize(int screenWidth, int screenHeight) {
        int size = SMALLEST_TILE;
        while (tilesFor(screenWidth, size) > TILES_ACROSS || tilesFor(screenHeight, size) > TILES_DOWN) {
            size *= 2;
        }
        return size;
    }

    static int tilesFor(int pixels, int tileSize) {
        return (pixels + tileSize - 1) / tileSize;
    }

    /** Draws them for a copied scene. {@code keepsLast} leaves the ones drawn before as they are. */
    GpuTextureView draw(GpuTextureView scene, LayeredClouds.@Nullable FromAbove clouds, boolean keepsLast) {
        int tileSize = tileSize(scene.getWidth(0), scene.getHeight(0));
        GpuTextureView tileView = tiles.ensure(tilesFor(scene.getWidth(0), tileSize), tilesFor(scene.getHeight(0), tileSize));
        var nearest = RenderSystem.getSamplerCache().getClampToEdge(FilterMode.NEAREST);
        try (RenderPass pass = GuardedRenderPass.open(() -> "LiteLights reflection tiles", tileView, Optional.empty());
             MemoryStack stack = MemoryStack.stackPush()) {
            RenderSystem.bindDefaultUniforms(pass);
            pass.setPipeline(RenderSystem.getCompiledPipeline(TILES, pass.activeSubpass()));
            pass.setUniform("InScene", scene, nearest);
            ByteBuffer push = stack.calloc(16);
            push.putInt(0, tileSize);
            pass.pushConstants(push);
            pass.draw(3, 1, 0, 0);
        }

        if (keepsLast) {
            newest = 1 - newest;
        }
        GpuTextureView map = maps[newest].ensure(WIDTH, HEIGHT);
        try (RenderPass pass = GuardedRenderPass.open(() -> "LiteLights reflection maps", map, Optional.empty());
             MemoryStack stack = MemoryStack.stackPush()) {
            RenderSystem.bindDefaultUniforms(pass);
            LiteLightsRenderer.get().bindWorldUniforms(pass);
            pass.setPipeline(RenderSystem.getCompiledPipeline(TILE_MAP, pass.activeSubpass()));
            pass.setUniform("InTiles", tileView, nearest);
            pass.draw(6, 1, 0, 0);

            pass.setPipeline(RenderSystem.getCompiledPipeline(SKY_MAP, pass.activeSubpass()));
            // Without clouds nothing is read from it.
            pass.setUniform("InClouds", clouds == null ? tileView : clouds.light(), RenderSystem.getSamplerCache().getClampToEdge(FilterMode.LINEAR));
            ByteBuffer push = stack.calloc(16);
            if (clouds != null) {
                push.putFloat(0, clouds.cornerX()).putFloat(4, clouds.cornerZ()).putFloat(8, clouds.width()).putFloat(12, clouds.reach());
            }
            pass.pushConstants(push);
            pass.draw(6, 1, 0, 0);
        }
        return map;
    }

    /** Those drawn last, or null if there are none. */
    @Nullable GpuTextureView newest() {
        return maps[newest].view;
    }

    /** What is on the graphics card for it, in bytes. */
    long bytes() {
        return maps[0].bytes() + maps[1].bytes() + tiles.bytes();
    }

    @Override
    public void close() {
        maps[0].close();
        maps[1].close();
        tiles.close();
    }

    private static final class Texture implements AutoCloseable {
        private final String label;
        private @Nullable GpuTexture texture;
        private @Nullable GpuTextureView view;

        Texture(String label) {
            this.label = label;
        }

        GpuTextureView ensure(int width, int height) {
            if (texture == null || view == null || texture.getWidth(0) != width || texture.getHeight(0) != height) {
                close();
                var device = RenderSystem.getDevice();
                texture = device.createTexture("LiteLights " + label, USAGE, GpuFormat.RGBA16_FLOAT, width, height, 1, 1);
                view = device.createTextureView(texture);
            }
            return view;
        }

        long bytes() {
            return texture == null ? 0L : 8L * texture.getWidth(0) * texture.getHeight(0);
        }

        @Override
        public void close() {
            if (view != null) {
                view.close();
                view = null;
            }
            if (texture != null) {
                texture.close();
                texture = null;
            }
        }
    }
}
