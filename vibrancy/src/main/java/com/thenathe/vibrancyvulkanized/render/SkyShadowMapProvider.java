package com.thenathe.vibrancyvulkanized.render;

import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.VertexFormat;
import com.mojang.renderpearl.api.GpuFormat;
import com.mojang.renderpearl.api.commands.RenderPass;
import com.mojang.renderpearl.api.pipeline.BindGroupLayout;
import com.mojang.renderpearl.api.pipeline.UniformType;
import com.mojang.renderpearl.api.textures.FilterMode;
import com.mojang.renderpearl.api.textures.GpuSampler;
import com.mojang.renderpearl.api.textures.GpuTextureView;
import com.thenathe.litelights.api.ShadowMethod;
import com.thenathe.vibrancyvulkanized.VibrancySettings;
import com.thenathe.vibrancyvulkanized.air.HiddenLight;
import java.util.ArrayList;
import java.util.BitSet;
import java.util.Collection;
import java.util.Collections;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import net.caffeinemc.mods.sodium.client.render.chunk.RenderSection;
import net.caffeinemc.mods.sodium.client.render.chunk.RenderSectionManager;
import net.caffeinemc.mods.sodium.client.render.chunk.data.SectionRenderDataStorage;
import net.caffeinemc.mods.sodium.client.render.chunk.data.SectionRenderDataUnsafe;
import net.caffeinemc.mods.sodium.client.render.chunk.region.RenderRegion;
import net.caffeinemc.mods.sodium.client.render.chunk.terrain.DefaultTerrainRenderPasses;
import net.caffeinemc.mods.sodium.client.render.chunk.terrain.TerrainRenderPass;
import net.minecraft.client.Minecraft;
import net.minecraft.world.phys.Vec3;
import net.typho.vibrancy.Vibrancy;
import net.typho.vibrancy.ext.RenderRegionExt;
import net.typho.vibrancy.mixin.collection.RenderRegionAccessor;
import net.typho.vibrancy.util.ShadowMap;
import org.joml.Matrix4f;
import org.joml.Matrix4fc;
import org.jspecify.annotations.Nullable;

/**
 * One map around the camera that gets coarser with distance. Terrain is only drawn again when the light turned, the camera
 * left the block the map is centred on, or terrain on the map changed; entities are in a map of their own.
 *
 * <p>With {@link HiddenLight#isLeftOut} sections in which no face has light of the sky are left out. Sunlight that gets to one
 * has come more than 14 blocks under something else, and what it lights behind that is dark as well.
 */
public final class SkyShadowMapProvider implements SkyShadowProvider {
    private static final int FLAG_DYNAMIC = 1;
    private static final int FLAG_TRANSLUCENT = 2;
    private static final int FLAG_DYNAMIC_TINT = 4;
    /** The map's centre moves in steps of this many blocks. */
    private static final int CENTER_STEP = 2;

    /** At least how often changes to terrain show while the game's time stands still. */
    private static final long REDRAW_NANOSECONDS = 50_000_000L;

    private static final List<TerrainRenderPass> TRANSLUCENT_PASSES = List.of(DefaultTerrainRenderPasses.TRANSLUCENT);

    /**
     * @param contentVersion what the region looked like
     * @param geometryVersion where Sodium had its geometry
     * @param isDarkLeftOut whether they are without the sections that the sky doesn't reach
     * @param darkSections the ones that were left out for that
     */
    private record RegionDraws(int contentVersion, int geometryVersion, boolean isDarkLeftOut, int sections, BitSet darkSections, @Nullable DrawList solid, @Nullable DrawList translucent) {
        void close() {
            if (solid != null) {
                solid.close();
            }

            if (translucent != null) {
                translucent.close();
            }
        }
    }

    /** Also has regions that have left the map. Their draws can be outdated. */
    private final Map<RenderRegion, RegionDraws> drawsByRegion = new IdentityHashMap<>();
    /** The loaded regions that were on the map when it was last drawn. */
    private final List<RenderRegion> mappedRegions = new ArrayList<>();
    private final BindGroupLayout tintLayout = tintLayout(BindGroupLayout.builder());
    private final BindGroupLayout bindGroupLayout = tintLayout(BindGroupLayout.builder()
            .withUniform("u_ShadowTex", UniformType.COMBINED_IMAGE_SAMPLER)
            .withUniform("u_DynamicShadowTex", UniformType.COMBINED_IMAGE_SAMPLER));

    private @Nullable ShadowMap solid;
    private @Nullable ShadowMap translucent;
    private @Nullable ShadowMap dynamic;
    /** For slimes and other translucent models, created when there is one. */
    private @Nullable ShadowMap dynamicTint;
    private boolean hasTranslucent;
    private boolean hasDynamic;
    /** Whether anything is in {@link #dynamic}, which others may read whether or not there are entities. */
    private boolean isDynamicDrawn;
    private boolean hasDynamicTint;

    private final Matrix4f shadowMatrix = new Matrix4f();
    private final Matrix4f drawnMatrix = new Matrix4f().zero();
    /** Whether terrain in the map isn't where it was placed. */
    private boolean isOutdated;
    private int centerX;
    private int centerY;
    private int centerZ;
    private long drawnTick = Long.MIN_VALUE;
    private long drawnNanoseconds;
    private int updates;

    /** Finishes a layout with what colours the light. */
    private static BindGroupLayout tintLayout(BindGroupLayout.Builder builder) {
        return builder
                .withUniform("u_DynamicTintTex", UniformType.COMBINED_IMAGE_SAMPLER)
                .withUniform("u_DynamicTintDepthTex", UniformType.COMBINED_IMAGE_SAMPLER)
                .withUniform("u_TranslucentColorTex", UniformType.COMBINED_IMAGE_SAMPLER)
                .withUniform("u_TranslucentDepthTex", UniformType.COMBINED_IMAGE_SAMPLER)
                .build();
    }

    public int getUpdates() {
        return updates;
    }

    /** How many regions and sections the map was last drawn with, for tests. */
    public Counts getCounts() {
        int sections = 0;
        int darkSections = 0;

        for (RenderRegion region : mappedRegions) {
            RegionDraws draws = drawsByRegion.get(region);

            if (draws != null) {
                sections += draws.sections;
                darkSections += draws.darkSections.cardinality();
            }
        }

        return new Counts(mappedRegions.size(), loadedRegions().size(), sections, darkSections);
    }

    /** {@code darkSections} are those that were left out. Sections without geometry don't count. */
    public record Counts(int mappedRegions, int loadedRegions, int sections, int darkSections) {
    }

    /** For the debug screen. */
    public @Nullable ShadowMap getSolidMap() {
        return solid;
    }

    @Override
    public String getShaderDefine() {
        return "SHADOW_MAPS";
    }

    @Override
    public BindGroupLayout getBindGroupLayout(boolean isShared) {
        return isShared ? tintLayout : bindGroupLayout;
    }

    @Override
    public Matrix4fc getShadowMatrix() {
        return shadowMatrix;
    }

    @Override
    public ShadowMethod method() {
        return ShadowMethod.REALTIME_MAP;
    }

    @Override
    public boolean hasEntityShadows() {
        return true;
    }

    @Override
    public @Nullable String unavailableReason() {
        return null;
    }

    @Override
    public void place(Matrix4fc skyMatrix, double x, double y, double z) {
        // as Sodium's CameraTransform does it
        int blockX = (int) x;
        int blockY = (int) y;
        int blockZ = (int) z;
        int newX = Math.floorDiv(blockX, CENTER_STEP) * CENTER_STEP;
        int newY = Math.floorDiv(blockY, CENTER_STEP) * CENTER_STEP;
        int newZ = Math.floorDiv(blockZ, CENTER_STEP) * CENTER_STEP;
        boolean moved = newX != centerX || newY != centerY || newZ != centerZ || !skyMatrix.equals(drawnMatrix);

        if (resize() || moved) {
            centerX = newX;
            centerY = newY;
            centerZ = newZ;
            drawnMatrix.set(skyMatrix);
            isOutdated = true;
        }

        shadowMatrix.set(drawnMatrix).translate(blockX - centerX, blockY - centerY, blockZ - centerZ);
    }

    @Override
    public GpuTextureView getSolidDepth() {
        return solid.getDepth();
    }

    @Override
    public @Nullable GpuTextureView getEntityDepth() {
        return VibrancySettings.entityShadowsInSkyLight ? dynamic.getDepth() : null;
    }

    @Override
    public void update(LightFrame frame) {
        ShadowMap.getEmpty(); // has to exist before the render pass that binds it

        long now = System.nanoTime();
        boolean isDue = drawnTick != frame.gameTime || now - drawnNanoseconds > REDRAW_NANOSECONDS;

        // chunks loading in change terrain almost every frame, once per tick is enough for those
        if (isOutdated || (isDue && hasTerrainChanged())) {
            isOutdated = false;
            drawnTick = frame.gameTime;
            drawnNanoseconds = now;
            drawTerrain();
            updates++;
        }

        drawEntities(frame);
    }

    /** Returns whether the maps were created or replaced. */
    private boolean resize() {
        int largest = RenderSystem.getDevice().getDeviceInfo().limits().maxTextureSizeForFormat(GpuFormat.D32_FLOAT);
        int size = Math.clamp(VibrancySettings.skyLightResolution, 512, largest);

        if (solid != null && solid.width == size && (translucent != null) == VibrancySettings.skyLightTranslucentEnabled) {
            return false;
        }

        closeMaps();
        solid = new ShadowMap(size, size, false, "Sky light shadow map");
        dynamic = new ShadowMap(size / 2, size / 2, false, "Sky light entity shadow map");
        isDynamicDrawn = true; // it has never been cleared

        if (VibrancySettings.skyLightTranslucentEnabled) {
            translucent = new ShadowMap(size / 2, size / 2, true, "Sky light tint map");
        }

        return true;
    }

    private static Collection<RenderRegion> loadedRegions() {
        RenderSectionManager sectionManager = Vibrancy.getSectionManager();
        return sectionManager == null ? List.of() : sectionManager.regions.getLoadedRegions();
    }

    private boolean isOnMap(RenderRegion region) {
        return SunMapArea.isTouchedBy(
                drawnMatrix,
                region.getOriginX() - centerX, region.getOriginY() - centerY, region.getOriginZ() - centerZ,
                RenderRegion.REGION_WIDTH_M, RenderRegion.REGION_HEIGHT_M, RenderRegion.REGION_LENGTH_M);
    }

    /** Changes with anything that casts a shadow, or tints one. */
    private static int contentVersion(RenderRegion region) {
        return ((RenderRegionExt) region).vibrancy$getContents().getCasterVersion();
    }

    /** Changes as well when Sodium only moves geometry, after which its draws have to be collected again. */
    private static int geometryVersion(RenderRegion region) {
        return ((RenderRegionExt) region).vibrancy$getGeometryVersion();
    }

    private boolean looksAsDrawn(RenderRegion region) {
        RegionDraws draws = drawsByRegion.get(region);
        return draws != null && draws.contentVersion == contentVersion(region) && draws.isDarkLeftOut == HiddenLight.isLeftOut()
                && (draws.geometryVersion == geometryVersion(region) || draws.darkSections.equals(darkSections(region)));
    }

    private boolean canBeDrawnAgain(RenderRegion region) {
        return looksAsDrawn(region) && drawsByRegion.get(region).geometryVersion == geometryVersion(region);
    }

    /** Whether the map would look different. What isn't on it can change as it likes. */
    private boolean hasTerrainChanged() {
        int onMap = 0;

        for (RenderRegion region : loadedRegions()) {
            if (!isOnMap(region)) {
                continue;
            }

            if (!looksAsDrawn(region)) {
                return true;
            }

            onMap++;
        }

        // regions that were unloaded
        return onMap != mappedRegions.size();
    }

    private void drawTerrain() {
        Collection<RenderRegion> regions = loadedRegions();
        Set<RenderRegion> loaded = Collections.newSetFromMap(new IdentityHashMap<>());
        loaded.addAll(regions);

        drawsByRegion.entrySet().removeIf(entry -> {
            if (loaded.contains(entry.getKey())) {
                return false;
            }

            entry.getValue().close();
            return true;
        });

        mappedRegions.clear();

        for (RenderRegion region : regions) {
            if (!isOnMap(region)) {
                continue;
            }

            mappedRegions.add(region);

            if (canBeDrawnAgain(region)) {
                continue;
            }

            RegionDraws old = drawsByRegion.put(region, collectDraws(region));

            if (old != null) {
                old.close();
            }
        }

        QuadIndices.upload();
        drawTerrain(solid, false);
        hasTranslucent = translucent != null && hasTranslucentDraws();

        if (hasTranslucent) {
            drawTerrain(translucent, true);
        }
    }

    private boolean hasTranslucentDraws() {
        for (RenderRegion region : mappedRegions) {
            if (drawsByRegion.get(region).translucent != null) {
                return true;
            }
        }

        return false;
    }

    private static RegionDraws collectDraws(RenderRegion region) {
        BitSet darkSections = darkSections(region);
        List<RenderSection> sections = new ArrayList<>();

        for (RenderSection section : ((RenderRegionAccessor) region).vibrancy$sections()) {
            if (section != null && hasGeometry(region, section.getSectionIndex()) && !darkSections.get(section.getSectionIndex())) {
                sections.add(section);
            }
        }

        return new RegionDraws(contentVersion(region), geometryVersion(region), HiddenLight.isLeftOut(), sections.size(), darkSections,
                collectDraws(region, sections, Vibrancy.solidPasses), collectDraws(region, sections, TRANSLUCENT_PASSES));
    }

    /** Those with geometry that is left out, as the sky doesn't reach it. A roof that opens changes this without changing what is below. */
    private static BitSet darkSections(RenderRegion region) {
        BitSet dark = new BitSet(RenderRegion.REGION_SIZE);

        if (HiddenLight.isLeftOut()) {
            for (int section = 0; section < RenderRegion.REGION_SIZE; section++) {
                if (!((RenderRegionExt) region).vibrancy$getContents().isSkylit(section) && hasGeometry(region, section)) {
                    dark.set(section);
                }
            }
        }

        return dark;
    }

    private static boolean hasGeometry(RenderRegion region, int section) {
        for (TerrainRenderPass pass : DefaultTerrainRenderPasses.ALL) {
            SectionRenderDataStorage storage = region.getStorage(pass);

            if (storage != null && SectionRenderDataUnsafe.getSliceMask(storage.getDataPointer(section)) != 0) {
                return true;
            }
        }

        return false;
    }

    private static @Nullable DrawList collectDraws(RenderRegion region, List<RenderSection> sections, List<TerrainRenderPass> passes) {
        for (TerrainRenderPass pass : passes) {
            SectionRenderDataStorage storage = region.getStorage(pass);

            if (storage == null) {
                continue;
            }

            for (RenderSection section : sections) {
                long pMeshData = storage.getDataPointer(section.getSectionIndex());
                int mask = SectionRenderDataUnsafe.getSliceMask(pMeshData);

                if (mask != 0) {
                    DrawList.Builder.add(pMeshData, mask);
                }
            }
        }

        return DrawList.Builder.build();
    }

    private void drawTerrain(ShadowMap map, boolean isTranslucent) {
        map.update(() -> "Update sky light " + (isTranslucent ? "translucent" : "solid") + " shadow map", pass -> drawRegions(pass, map.hasColor, isTranslucent));
    }

    private void drawRegions(RenderPass pass, boolean hasColor, boolean isTranslucent) {
        if (!LightPipelines.use(pass, LightPipelines.skyLightShadowMap(hasColor, null))) {
            return;
        }

        pass.setUniform(
                "u_BlockTex",
                Minecraft.getInstance().getTextureManager().getTexture(Vibrancy.transmissionAtlasLocation).textureView(),
                RenderSystem.getSamplerCache().getClampToEdge(FilterMode.NEAREST));
        QuadIndices.bind(pass);

        for (RenderRegion region : mappedRegions) {
            RegionDraws regionDraws = drawsByRegion.get(region);
            DrawList draws = isTranslucent ? regionDraws.translucent : regionDraws.solid;
            RenderRegion.DeviceResources resources = region.getResources();

            if (draws == null || resources == null) {
                continue;
            }

            PushConstants.begin()
                    .mat4(drawnMatrix)
                    .vec4(region.getOriginX() - centerX, region.getOriginY() - centerY, region.getOriginZ() - centerZ, 0.0F)
                    .push(pass);
            pass.setVertexBuffer(0, resources.getGeometryBuffer().slice());
            draws.draw(pass);
        }
    }

    private static boolean castsShadow(EntityGeometry.Entry entry, Vec3 camera, double distance) {
        return entry.hasDraws() && entry.castsInSkyLight() && entry.bounds.distanceToSqr(camera) <= distance * distance;
    }

    private void drawEntities(LightFrame frame) {
        double distance = VibrancySettings.skyLightEntityShadowDistance;
        Vec3 camera = new Vec3(frame.camera.x, frame.camera.y, frame.camera.z);

        hasDynamic = false;
        hasDynamicTint = false;

        for (EntityGeometry.Entry entry : EntityGeometry.getEntries()) {
            if (castsShadow(entry, camera, distance)) {
                hasDynamic = true;
                hasDynamicTint = hasDynamicTint || (translucent != null && entry.castsTint());
            }
        }

        if (!hasDynamic) {
            if (isDynamicDrawn) {
                dynamic.update(() -> "Clear sky light entity shadow map", pass -> {
                });
                isDynamicDrawn = false;
            }

            return;
        }

        isDynamicDrawn = true;

        Matrix4f matrix = drawnMatrix.translate(
                (float) (frame.camera.x - centerX),
                (float) (frame.camera.y - centerY),
                (float) (frame.camera.z - centerZ),
                new Matrix4f());

        drawEntities(dynamic, matrix, camera, distance);

        if (hasDynamicTint) {
            if (dynamicTint == null) {
                dynamicTint = new ShadowMap(solid.width / 4, solid.height / 4, true, "Sky light entity tint map");
            }

            drawEntities(dynamicTint, matrix, camera, distance);
        }
    }

    private void drawEntities(ShadowMap map, Matrix4f matrix, Vec3 camera, double distance) {
        boolean isTint = map.hasColor;

        map.update(() -> isTint ? "Update sky light entity tint map" : "Update sky light entity shadow map", pass -> drawBatches(pass, isTint, matrix, camera, distance));
    }

    private void drawBatches(RenderPass pass, boolean isTint, Matrix4f matrix, Vec3 camera, double distance) {
        VertexFormat format = null;
        boolean isUsable = false;

        for (EntityBatch batch : EntityGeometry.getBatches()) {
            if (isTint && !batch.key.castsTint()) {
                continue;
            }

            if (batch.key.format() != format) {
                format = batch.key.format();
                isUsable = EntityGeometry.usePipeline(pass, LightPipelines.skyLightShadowMap(isTint, format));
            }

            if (!isUsable) {
                continue;
            }

            for (int part = 0; part < batch.size(); part++) {
                if (castsShadow(batch.entry(part), camera, distance)) {
                    batch.collect(part);
                }
            }

            if (!QuadDraws.isEmpty()) {
                PushConstants.begin()
                        .mat4(matrix)
                        .vec4(0.0F, 0.0F, 0.0F, isTint || !hasDynamicTint ? EntityGeometry.CUTOUT : batch.getShadowCutoff())
                        .push(pass);
                batch.bindTexture(pass);
                QuadDraws.draw(pass);
            }
        }
    }

    @Override
    public int bind(RenderPass pass, boolean isShared) {
        GpuSampler sampler = RenderSystem.getSamplerCache().getClampToEdge(FilterMode.NEAREST);
        ShadowMap tint = hasTranslucent && translucent != null ? translucent : ShadowMap.getEmpty();
        ShadowMap entities = hasDynamic && dynamic != null ? dynamic : ShadowMap.getEmpty();
        ShadowMap entityTint = hasDynamicTint && dynamicTint != null ? dynamicTint : ShadowMap.getEmpty();

        if (!isShared) {
            pass.setUniform("u_ShadowTex", solid.getDepth(), sampler);
            pass.setUniform("u_DynamicShadowTex", entities.getDepth(), sampler);
        }

        pass.setUniform("u_DynamicTintTex", entityTint.getColor(), sampler);
        pass.setUniform("u_DynamicTintDepthTex", entityTint.getDepth(), sampler);
        pass.setUniform("u_TranslucentColorTex", tint.getColor(), sampler);
        pass.setUniform("u_TranslucentDepthTex", tint.getDepth(), sampler);

        return (hasDynamic ? FLAG_DYNAMIC : 0)
                | (hasTranslucent ? FLAG_TRANSLUCENT : 0)
                | (hasDynamicTint ? FLAG_DYNAMIC_TINT : 0);
    }

    private void closeMaps() {
        close(solid);
        close(translucent);
        close(dynamic);
        close(dynamicTint);
        solid = null;
        translucent = null;
        dynamic = null;
        dynamicTint = null;
    }

    private static void close(@Nullable ShadowMap map) {
        if (map != null) {
            map.close();
        }
    }

    @Override
    public void close() {
        closeMaps();
        drawsByRegion.values().forEach(RegionDraws::close);
        drawsByRegion.clear();
        mappedRegions.clear();
    }
}
