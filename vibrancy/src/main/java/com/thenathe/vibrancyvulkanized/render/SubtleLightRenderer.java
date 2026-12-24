package com.thenathe.vibrancyvulkanized.render;

import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.renderpearl.api.commands.RenderPass;
import com.mojang.renderpearl.api.textures.FilterMode;
import com.thenathe.vibrancyvulkanized.VibrancySettings;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.Iterator;
import java.util.List;
import net.caffeinemc.mods.sodium.client.render.chunk.DefaultChunkRenderer;
import net.caffeinemc.mods.sodium.client.render.chunk.RenderSectionManager;
import net.caffeinemc.mods.sodium.client.render.chunk.data.SectionRenderDataUnsafe;
import net.caffeinemc.mods.sodium.client.render.chunk.lists.ChunkRenderList;
import net.caffeinemc.mods.sodium.client.render.chunk.region.RenderRegion;
import net.caffeinemc.mods.sodium.client.render.chunk.terrain.TerrainRenderPass;
import net.caffeinemc.mods.sodium.client.render.viewport.CameraTransform;
import net.caffeinemc.mods.sodium.client.util.iterator.ByteIterator;
import net.typho.vibrancy.Vibrancy;
import net.typho.vibrancy.storage.SubtleLightRegion;
import net.typho.vibrancy.storage.SubtleLightSection;
import net.typho.vibrancy.storage.SubtleLightStorage;

/**
 * Draws the glow of subtle lights over the terrain that is on screen. Only what Sodium draws in this frame is looked at, as
 * there are thousands of glowing sections in the Nether, and all of a region goes out in one draw.
 */
public final class SubtleLightRenderer {
    /** Sections updated per frame, nearest first. */
    private static final int UPDATES_PER_FRAME = 16;
    /** After this many nanoseconds the rest waits for the next frame. One full of lava takes most of a millisecond. */
    private static final long UPDATE_TIME = 2_000_000L;

    private static final FrameDraws solidDraws = new FrameDraws();
    private static final FrameDraws translucentDraws = new FrameDraws();

    private static final List<VisibleRegion> visible = new ArrayList<>();
    private static final List<SubtleLightSection> dirty = new ArrayList<>();
    private static final List<RegionDraw> draws = new ArrayList<>();

    private static int visibleSections;
    private static int rendered;
    private static int updated;

    private SubtleLightRenderer() {
    }

    private record VisibleRegion(RenderRegion region, SubtleLightRegion lights, List<SubtleLightSection> sections) {
    }

    /** What a region has on one page of the atlas, and where that is in the draws of the frame. */
    private record RegionDraw(RenderRegion region, SubtleLightAtlas.Page page, int firstSolid, int solidCount, int firstTranslucent, int translucentCount) {
    }

    public static int getRendered() {
        return rendered;
    }

    public static int getUpdated() {
        return updated;
    }

    /** Forgets what was on screen, which would keep the level that was left in memory. */
    public static void stop() {
        visible.clear();
        dirty.clear();
        draws.clear();
    }

    public static void close() {
        stop();
        solidDraws.delete();
        translucentDraws.delete();
        SubtleLightTiles.close();
        SubtleLightAtlas.close();
    }

    public static void prepare(LightFrame frame, RenderSectionManager sectionManager) {
        stop();
        solidDraws.clear();
        translucentDraws.clear();
        updated = 0;
        visibleSections = 0;

        findVisible(sectionManager);
        updateNearest(frame.camera);
        collectDraws(frame.camera);

        solidDraws.upload();
        translucentDraws.upload();
    }

    private static void findVisible(RenderSectionManager sectionManager) {
        Iterator<ChunkRenderList> renderLists = sectionManager.getRenderLists().iterator(false);

        while (renderLists.hasNext()) {
            ChunkRenderList renderList = renderLists.next();
            RenderRegion region = renderList.getRegion();
            SubtleLightRegion lights = SubtleLightStorage.getRegion(region);
            ByteIterator indices = lights == null || region.getResources() == null ? null : renderList.sectionsWithGeometryIterator(false);

            if (indices == null) {
                continue;
            }

            var sections = new ArrayList<SubtleLightSection>();

            while (indices.hasNext()) {
                SubtleLightSection section = lights.get(indices.nextByteAsInt());

                if (section != null) {
                    sections.add(section);

                    if (section.updateDirty) {
                        dirty.add(section);
                    }
                }
            }

            if (!sections.isEmpty()) {
                visible.add(new VisibleRegion(region, lights, sections));
            }
        }
    }

    private static void updateNearest(CameraTransform camera) {
        dirty.sort(Comparator.comparingDouble(section -> section.distanceSquared(camera)));

        long start = System.nanoTime();

        for (SubtleLightSection section : dirty.subList(0, Math.min(dirty.size(), UPDATES_PER_FRAME))) {
            section.update();
            updated++;

            if (System.nanoTime() - start > UPDATE_TIME) {
                break;
            }
        }
    }

    private static void collectDraws(CameraTransform camera) {
        int mostId = -1;

        for (VisibleRegion region : visible) {
            mostId = Math.max(mostId, region.region.getId());
        }

        if (mostId < 0) {
            return;
        }

        SubtleLightTiles.require(mostId);
        var pages = new ArrayList<SubtleLightAtlas.Page>();

        for (VisibleRegion region : visible) {
            region.sections.removeIf(section -> section.getTile() == null);
            int id = region.region.getId();

            if (id < 0 || region.sections.isEmpty()) {
                continue;
            }

            visibleSections += region.sections.size();
            SubtleLightTiles.write(region.lights, id);
            pages.clear();

            for (SubtleLightSection section : region.sections) {
                SubtleLightAtlas.Page page = section.getTile().page;

                if (!pages.contains(page)) {
                    pages.add(page);
                }
            }

            for (SubtleLightAtlas.Page page : pages) {
                addDraw(region, page, camera);
            }
        }

        // Every change of texture costs the game a new descriptor set. The light of one section never falls on another's
        // terrain, so the order can't be seen.
        draws.sort(Comparator.comparingInt(draw -> draw.page.number));
    }

    private static void addDraw(VisibleRegion region, SubtleLightAtlas.Page page, CameraTransform camera) {
        int firstSolid = solidDraws.size;
        int firstTranslucent = translucentDraws.size;

        addCommands(solidDraws, Vibrancy.solidPasses, region, page, camera);

        if (VibrancySettings.translucentLightEnabled) {
            addCommands(translucentDraws, Vibrancy.translucentPasses, region, page, camera);
        }

        draws.add(new RegionDraw(region.region, page, firstSolid, solidDraws.size - firstSolid, firstTranslucent, translucentDraws.size - firstTranslucent));
    }

    private static void addCommands(FrameDraws commands, List<TerrainRenderPass> passes, VisibleRegion region, SubtleLightAtlas.Page page, CameraTransform camera) {
        for (TerrainRenderPass pass : passes) {
            var storage = region.region.getStorage(pass);

            if (storage == null) {
                continue;
            }

            for (SubtleLightSection section : region.sections) {
                if (section.getTile().page != page) {
                    continue;
                }

                long pMeshData = storage.getDataPointer(section.index);
                int facings = SectionRenderDataUnsafe.getSliceMask(pMeshData)
                        & DefaultChunkRenderer.getVisibleFaces(camera.intX, camera.intY, camera.intZ, section.pos.x(), section.pos.y(), section.pos.z());

                if (facings != 0) {
                    commands.add(pMeshData, facings);
                }
            }
        }
    }

    public static void render(RenderPass pass, LightFrame frame, boolean translucent) {
        if (!translucent) {
            rendered = 0;
        }

        if (draws.isEmpty() || !LightPipelines.use(pass, LightPipelines.subtleLight(translucent))) {
            return;
        }

        BlockLightRenderer.bindTerrainTextures(pass);
        QuadIndices.bind(pass);
        pass.setUniform("u_Tiles", SubtleLightTiles.getBuffer());
        SubtleLightAtlas.Page page = null;

        for (RegionDraw draw : draws) {
            int count = translucent ? draw.translucentCount : draw.solidCount;
            var resources = draw.region.getResources();

            if (count == 0 || resources == null) {
                continue;
            }

            if (draw.page != page) {
                page = draw.page;
                pass.setUniform("u_LightTex", page.getView(), RenderSystem.getSamplerCache().getClampToEdge(FilterMode.LINEAR));
            }

            pushRegion(pass, frame, draw.region);
            pass.setVertexBuffer(0, resources.getGeometryBuffer().slice());

            if (translucent) {
                translucentDraws.draw(pass, draw.firstTranslucent, count);
            } else {
                solidDraws.draw(pass, draw.firstSolid, count);
            }
        }

        if (!translucent) {
            rendered = visibleSections;
        }
    }

    private static void pushRegion(RenderPass pass, LightFrame frame, RenderRegion region) {
        PushConstants.begin()
                .vec4(
                        region.getOriginX() - frame.camera.intX,
                        region.getOriginY() - frame.camera.intY,
                        region.getOriginZ() - frame.camera.intZ,
                        VibrancySettings.subtleLightBrightness
                )
                .vec4(frame.ageOf(region), region.getId(), 0, 0)
                .vec4(
                        // only for a pattern, so it doesn't matter where it starts over
                        Math.floorMod(region.getOriginX(), 1024),
                        Math.floorMod(region.getOriginZ(), 1024),
                        (frame.gameTime % 24000L + frame.partialTick) / 20f,
                        VibrancySettings.flickerStrength
                )
                .push(pass);
    }
}
