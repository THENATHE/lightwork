package com.thenathe.lightwork.lighting.render;

import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.renderpearl.api.buffers.GpuBuffer;
import com.mojang.renderpearl.api.commands.RenderPass;
import com.mojang.renderpearl.api.textures.FilterMode;
import com.thenathe.lightwork.api.ArrivalBudget;
import com.thenathe.lightwork.lighting.Lighting;
import com.thenathe.lightwork.lighting.LightingSettings;
import com.thenathe.lightwork.lighting.storage.SubtleLightRegion;
import com.thenathe.lightwork.lighting.storage.SubtleLightSection;
import com.thenathe.lightwork.lighting.storage.SubtleLightStorage;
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

/**
 * Draws the glow of subtle lights over the terrain that is on screen. Only what Sodium draws in this frame is looked at, as
 * there are thousands of glowing sections in the Nether, and all of a region goes out in one draw.
 */
public final class SubtleLightRenderer {
    /** Sections that workers have at once, nearest first. One full of lava takes most of a millisecond. */
    private static final int MOST_AT_WORK = 64;
    /** Sections per frame that get what was worked out, which is a copy of 23 KB for each. */
    private static final int UPDATES_PER_FRAME = 32;

    private static final FrameDraws solidDraws = new FrameDraws();
    private static final FrameDraws translucentDraws = new FrameDraws();

    private static final List<VisibleRegion> visible = new ArrayList<>();
    /** The lists of the regions that were visible, empty, to be used again. */
    private static final List<List<SubtleLightSection>> spareLists = new ArrayList<>();
    private static final List<SubtleLightSection> dirty = new ArrayList<>();
    /** Those that a worker has, whether they are still on screen or not. */
    private static final List<SubtleLightSection> atWork = new ArrayList<>();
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
        for (VisibleRegion region : visible) {
            region.sections.clear();
            spareLists.add(region.sections);
        }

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
        finishUpdates();
        startUpdates(frame.camera);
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

            List<SubtleLightSection> sections = spareLists.isEmpty() ? new ArrayList<>() : spareLists.removeLast();

            while (indices.hasNext()) {
                SubtleLightSection section = lights.get(indices.nextByteAsInt());

                if (section != null) {
                    sections.add(section);

                    if (section.updateDirty && !section.isWorkedOn()) {
                        dirty.add(section);
                    }
                }
            }

            if (sections.isEmpty()) {
                spareLists.add(sections);
            } else {
                visible.add(new VisibleRegion(region, lights, sections));
            }
        }
    }

    private static void finishUpdates() {
        if (atWork.isEmpty()) {
            return;
        }

        // as if all places were taken, which makes it 8 frames at most for each of them
        try (ArrivalBudget.Part part = ArrivalBudget.shared().begin(MOST_AT_WORK, ArrivalBudget.shared().frame())) {
            for (Iterator<SubtleLightSection> sections = atWork.iterator(); sections.hasNext() && updated < UPDATES_PER_FRAME; ) {
                SubtleLightSection section = sections.next();

                if (!section.hasUpdate()) {
                    continue;
                }

                if (!part.hasRoom()) {
                    return;
                }

                section.finishUpdate();
                sections.remove();
                updated++;
            }
        }
    }

    private static void startUpdates(CameraTransform camera) {
        int count = Math.min(dirty.size(), MOST_AT_WORK - atWork.size());

        if (count <= 0) {
            return;
        }

        dirty.sort(Comparator.comparingDouble(section -> section.distanceSquared(camera)));

        for (SubtleLightSection section : dirty.subList(0, count)) {
            section.startUpdate();
            atWork.add(section);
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

        addCommands(solidDraws, Lighting.solidPasses, region, page, camera);

        if (LightingSettings.translucentLightEnabled) {
            addCommands(translucentDraws, Lighting.translucentPasses, region, page, camera);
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
        GpuBuffer geometry = null;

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

            // many regions share one
            if (geometry != resources.getGeometryBuffer()) {
                geometry = resources.getGeometryBuffer();
                pass.setVertexBuffer(0, geometry.slice());
            }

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
                        LightingSettings.subtleLightBrightness
                )
                .vec4(frame.ageOf(region), region.getId(), 0, 0)
                .vec4(
                        // only for a pattern, so it doesn't matter where it starts over
                        Math.floorMod(region.getOriginX(), 1024),
                        Math.floorMod(region.getOriginZ(), 1024),
                        (frame.gameTime % 24000L + frame.partialTick) / 20f,
                        LightingSettings.flickerStrength
                )
                .push(pass);
    }
}
