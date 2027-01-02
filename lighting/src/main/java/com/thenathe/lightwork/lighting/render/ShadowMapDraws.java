package com.thenathe.lightwork.lighting.render;

import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.renderpearl.api.buffers.GpuBuffer;
import com.mojang.renderpearl.api.commands.RenderPass;
import com.mojang.renderpearl.api.textures.FilterMode;
import com.thenathe.lightwork.lighting.Lighting;
import com.thenathe.lightwork.lighting.storage.RaytracedLight;
import java.util.ArrayList;
import java.util.List;
import net.caffeinemc.mods.sodium.client.render.chunk.DefaultChunkRenderer;
import net.caffeinemc.mods.sodium.client.render.chunk.RenderSection;
import net.caffeinemc.mods.sodium.client.render.chunk.data.SectionRenderDataStorage;
import net.caffeinemc.mods.sodium.client.render.chunk.data.SectionRenderDataUnsafe;
import net.caffeinemc.mods.sodium.client.render.chunk.region.RenderRegion;
import net.caffeinemc.mods.sodium.client.render.chunk.terrain.TerrainRenderPass;
import net.minecraft.client.Minecraft;
import org.jspecify.annotations.Nullable;

/**
 * What of the lamps' shadow maps has to be drawn in this frame, as single sides of their cubes. It is collected first, so that
 * one render pass is enough for all that is in the same texture. The other sides and lamps in there stay as they are, which is
 * why each side is cleared by drawing over it.
 */
final class ShadowMapDraws {
    /** What one side of a lamp sees of a region. {@code first} and {@code count} are its commands. No {@code slot} yet when it was just found. */
    private record Terrain(RaytracedLight light, ShadowMapSlots.@Nullable Slot slot, RenderRegion region, int face, int first, int count) {
    }

    private record Side(ShadowMapSlots.Slot slot, int face) {
    }

    /** What is in one texture. */
    private static final class Page {
        final List<Side> cleared = new ArrayList<>();
        final List<Terrain> terrain = new ArrayList<>();

        void clear() {
            cleared.clear();
            terrain.clear();
        }
    }

    private final ShadowMapPages pages;
    private final FrameDraws commands;
    private final List<TerrainRenderPass> passes;
    /** Whether faces that point away from a lamp are left out, as they are behind others. */
    private final boolean cullsFacings;
    private final String label;

    private final Page[] waiting = new Page[ShadowMapSlots.PAGES];
    private final List<Terrain> found = new ArrayList<>();

    /** {@code commands} is shared by those that are drawn right after each other. */
    ShadowMapDraws(ShadowMapPages pages, FrameDraws commands, List<TerrainRenderPass> passes, boolean cullsFacings, String label) {
        this.pages = pages;
        this.commands = commands;
        this.passes = passes;
        this.cullsFacings = cullsFacings;
        this.label = label;

        for (int page = 0; page < waiting.length; page++) {
            waiting[page] = new Page();
        }
    }

    /** Looks up what some of a light's sides can see, one bit for each. Returns those that see anything. */
    int find(RaytracedLight light, int faces) {
        int seen = 0;
        found.clear();

        for (var entry : light.getSections().entrySet()) {
            RenderRegion region = entry.getKey();

            for (int face = 0; face < CubeShadowProjection.FACES; face++) {
                if ((faces & 1 << face) == 0) {
                    continue;
                }

                int first = commands.size;

                for (TerrainRenderPass pass : passes) {
                    addCommands(light, region.getStorage(pass), entry.getValue(), face);
                }

                if (commands.size > first) {
                    found.add(new Terrain(light, null, region, face, first, commands.size - first));
                    seen |= 1 << face;
                }
            }
        }

        return seen;
    }

    private void addCommands(RaytracedLight light, @Nullable SectionRenderDataStorage storage, List<RenderSection> sections, int face) {
        if (storage == null) {
            return;
        }

        for (RenderSection section : sections) {
            long pMeshData = storage.getDataPointer(section.getSectionIndex());
            int mask = SectionRenderDataUnsafe.getSliceMask(pMeshData);

            if (cullsFacings) {
                mask &= DefaultChunkRenderer.getVisibleFaces(
                        light.pos.getX(), light.pos.getY(), light.pos.getZ(), section.getChunkX(), section.getChunkY(), section.getChunkZ());
            }

            if (mask != 0 && isInFace(light, section, face)) {
                commands.add(pMeshData, mask);
            }
        }
    }

    /** With one block of slack for models that reach out of their section. */
    private static boolean isInFace(RaytracedLight light, RenderSection section, int face) {
        return CubeShadowProjection.isInFace(
                face,
                section.getOriginX() - 1 - light.x,
                section.getOriginY() - 1 - light.y,
                section.getOriginZ() - 1 - light.z,
                section.getOriginX() + 17 - light.x,
                section.getOriginY() + 17 - light.y,
                section.getOriginZ() + 17 - light.z);
    }

    /** Has {@code faces} cleared and what {@link #find} came up with last drawn into them. */
    void add(ShadowMapSlots.Slot slot, int faces) {
        Page page = waiting[slot.page()];

        for (int face = 0; face < CubeShadowProjection.FACES; face++) {
            if ((faces & 1 << face) != 0) {
                page.cleared.add(new Side(slot, face));
            }
        }

        for (Terrain terrain : found) {
            page.terrain.add(new Terrain(terrain.light, slot, terrain.region, terrain.face, terrain.first, terrain.count));
        }
    }

    /** For a slot that something else can be in from now on. */
    void forget(ShadowMapSlots.Slot slot) {
        Page page = waiting[slot.page()];
        page.cleared.removeIf(side -> side.slot == slot);
        page.terrain.removeIf(terrain -> terrain.slot == slot);
    }

    /** After the commands were uploaded. */
    void draw() {
        for (int number = 0; number < waiting.length; number++) {
            Page page = waiting[number];

            if (!page.cleared.isEmpty()) {
                pages.pageOrEmpty(number).add(() -> label, areaOf(page.cleared), pass -> draw(pass, page));
            }

            page.clear();
        }
    }

    /** Around all that is drawn, as some graphics cards load and store what is in it. */
    private static RenderPass.RenderArea areaOf(List<Side> sides) {
        int minX = Integer.MAX_VALUE;
        int minY = Integer.MAX_VALUE;
        int maxX = 0;
        int maxY = 0;

        for (Side side : sides) {
            int x = side.slot.x() + side.face * CubeShadowProjection.FACE_SIZE;
            minX = Math.min(minX, x);
            minY = Math.min(minY, side.slot.y());
            maxX = Math.max(maxX, x + CubeShadowProjection.FACE_SIZE);
            maxY = Math.max(maxY, side.slot.y() + CubeShadowProjection.FACE_SIZE);
        }

        return new RenderPass.RenderArea(minX, minY, maxX - minX, maxY - minY);
    }

    private void draw(RenderPass pass, Page page) {
        // without any of the shaders a lamp shines through everything, which is better than whatever was there before
        if (!LightPipelines.use(pass, LightPipelines.emptyShadowMap(pages.hasColor()))) {
            return;
        }

        for (Side side : page.cleared) {
            setViewport(pass, side.slot, side.face);
            pass.draw(3, 1, 0, 0);
        }

        if (page.terrain.isEmpty() || !LightPipelines.use(pass, LightPipelines.blockLightShadowMap(pages.hasColor(), null))) {
            return;
        }

        pass.setUniform(
                "u_BlockTex",
                Minecraft.getInstance().getTextureManager().getTexture(Lighting.transmissionAtlasLocation).textureView(),
                RenderSystem.getSamplerCache().getClampToEdge(FilterMode.NEAREST));
        QuadIndices.bind(pass);
        GpuBuffer geometry = null;

        for (Terrain terrain : page.terrain) {
            RenderRegion.DeviceResources resources = terrain.region.getResources();

            if (resources == null) {
                continue;
            }

            if (geometry != resources.getGeometryBuffer()) {
                geometry = resources.getGeometryBuffer();
                pass.setVertexBuffer(0, geometry.slice());
            }

            RaytracedLight light = terrain.light;
            setViewport(pass, terrain.slot, terrain.face);
            PushConstants.begin()
                    .vec4(
                            (float) (terrain.region.getOriginX() - light.x),
                            (float) (terrain.region.getOriginY() - light.y),
                            (float) (terrain.region.getOriginZ() - light.z),
                            light.info.radius())
                    .vec4(terrain.face, 0.0F, 0.0F, 0.0F)
                    .push(pass);
            commands.draw(pass, terrain.first, terrain.count);
        }
    }

    private static void setViewport(RenderPass pass, ShadowMapSlots.Slot slot, int face) {
        pass.setViewport(slot.x() + face * CubeShadowProjection.FACE_SIZE, slot.y(), CubeShadowProjection.FACE_SIZE, CubeShadowProjection.FACE_SIZE);
    }
}
