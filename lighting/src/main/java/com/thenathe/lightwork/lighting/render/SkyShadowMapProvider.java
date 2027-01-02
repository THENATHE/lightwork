package com.thenathe.lightwork.lighting.render;

import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.VertexFormat;
import com.mojang.renderpearl.api.GpuFormat;
import com.mojang.renderpearl.api.commands.RenderPass;
import com.mojang.renderpearl.api.pipeline.BindGroupLayout;
import com.mojang.renderpearl.api.pipeline.UniformType;
import com.mojang.renderpearl.api.textures.FilterMode;
import com.mojang.renderpearl.api.textures.GpuSampler;
import com.thenathe.lightwork.api.ShadowMethod;
import com.thenathe.lightwork.api.SunGlide;
import com.thenathe.lightwork.lighting.Lighting;
import com.thenathe.lightwork.lighting.LightingSettings;
import com.thenathe.lightwork.lighting.air.HiddenLight;
import com.thenathe.lightwork.lighting.ext.RenderRegionExt;
import com.thenathe.lightwork.lighting.mixin.collection.RenderRegionAccessor;
import com.thenathe.lightwork.lighting.util.ShadowMap;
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
import org.joml.Matrix4f;
import org.joml.Matrix4fc;
import org.jspecify.annotations.Nullable;

/**
 * One map around the camera that gets coarser with distance. Terrain is only drawn again when the light turned, the camera
 * left the block the map is centred on, or terrain on the map changed; entities are in a map of their own.
 *
 * <p>Where Lightwork has the shadows, only what colours the light is drawn, and while the light turns there are two maps of
 * that side by side, a small step apart, that are blended ({@link SunGlide}).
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
    /** While the light turns, each half of the map is drawn again soon anyway and can be this many blocks off until then. */
    private static final int GLIDING_CENTER_DISTANCE = 4;

    /** At least how often changes to terrain show while the game's time stands still. */
    private static final long REDRAW_NANOSECONDS = 50_000_000L;
    /**
     * The most texels across when only what colours the light is drawn. The setting follows the size of Lightwork's sun map
     * then, which needs far more of them for the same detail: this map gets coarser with distance and has 128 texels on a
     * block near the camera at this size. At the size of the largest sun maps it would take hundreds of megabytes.
     */
    private static final int MOST_TINT_ONLY_SIZE = 4096;
    /** While chunks load in only one half is drawn for each change, until there was none for this long. */
    private static final long LOOK_AHEAD_NANOSECONDS = 100_000_000L;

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

    /** One of the squares that terrain is drawn into, side by side in the same texture. */
    private static final class Half {
        final Matrix4f matrix = new Matrix4f().zero();
        /** The loaded regions that were on it when it was last drawn. */
        final List<RenderRegion> regions = new ArrayList<>();
        int centerX;
        int centerY;
        int centerZ;
        boolean hasTranslucent;
        /** Whether it was drawn without anything that tints light, so that it needn't be again. */
        boolean isTintClear;
        /** Whether terrain in it isn't where it was placed. */
        boolean isOutdated;

        void place(Matrix4fc skyMatrix, int x, int y, int z) {
            matrix.set(skyMatrix);
            centerX = x;
            centerY = y;
            centerZ = z;
            isOutdated = true;
        }

        boolean isAt(int x, int y, int z) {
            return centerX == x && centerY == y && centerZ == z;
        }

        /** From positions relative to a block to the map. */
        Matrix4f from(int blockX, int blockY, int blockZ, Matrix4f result) {
            return matrix.translate(blockX - centerX, blockY - centerY, blockZ - centerZ, result);
        }
    }

    /** Also has regions that have left the map. Their draws can be outdated. */
    private final Map<RenderRegion, RegionDraws> drawsByRegion = new IdentityHashMap<>();
    private final BindGroupLayout tintLayout = tintLayout(BindGroupLayout.builder());
    private final BindGroupLayout bindGroupLayout = tintLayout(BindGroupLayout.builder()
            .withUniform("u_ShadowTex", UniformType.COMBINED_IMAGE_SAMPLER)
            .withUniform("u_DynamicShadowTex", UniformType.COMBINED_IMAGE_SAMPLER)
            .withUniform("u_DynamicTintTex", UniformType.COMBINED_IMAGE_SAMPLER)
            .withUniform("u_DynamicTintDepthTex", UniformType.COMBINED_IMAGE_SAMPLER));

    private @Nullable ShadowMap solid;
    private @Nullable ShadowMap translucent;
    private @Nullable ShadowMap dynamic;
    /** For slimes and other translucent models, created when there is one. */
    private @Nullable ShadowMap dynamicTint;
    private boolean hasDynamic;
    /** Whether anything is in {@link #dynamic}. */
    private boolean isDynamicDrawn;
    private boolean hasDynamicTint;
    /** Whether only {@link #translucent} is drawn. The others don't exist then, and nor does this one while there is nothing for it. */
    private boolean onlyTints;
    /** What the maps are made for, 0 if they have to be made. */
    private int size;
    private boolean hasHalves;
    private boolean canTint;

    private final Matrix4f shadowMatrix = new Matrix4f();
    /** Only the left one is in use while the light stands still. */
    private final Half[] halves = {new Half(), new Half()};
    private final SunGlide glide = new SunGlide(0.1F);
    /** Whether both halves are in use. */
    private boolean isTurning;
    /** Whether a half that was drawn earlier can still show terrain that is gone. */
    private boolean isOtherHalfStale;
    private long terrainChangedNanoseconds;
    private long drawnTick = Long.MIN_VALUE;
    private long drawnNanoseconds;
    private long gameTime;
    private int updates;

    /** Finishes a layout with the map of what stands still and colours the light. */
    private static BindGroupLayout tintLayout(BindGroupLayout.Builder builder) {
        return builder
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

        List<RenderRegion> mappedRegions = halves[SunGlide.LEFT].regions;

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
    public BindGroupLayout getBindGroupLayout() {
        return bindGroupLayout;
    }

    @Override
    public BindGroupLayout getTintLayout() {
        return tintLayout;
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
    public boolean useOnlyTints(boolean onlyTints) {
        if (this.onlyTints != onlyTints) {
            close();
            this.onlyTints = onlyTints;
        }

        return true;
    }

    @Override
    public void place(Matrix4fc skyMatrix, double x, double y, double z) {
        // as Sodium's CameraTransform does it
        int blockX = (int) x;
        int blockY = (int) y;
        int blockZ = (int) z;
        int centerX = centerFor(blockX);
        int centerY = centerFor(blockY);
        int centerZ = centerFor(blockZ);
        Half half = halves[SunGlide.LEFT];

        if (resize(false) || !half.isAt(centerX, centerY, centerZ) || !skyMatrix.equals(half.matrix)) {
            half.place(skyMatrix, centerX, centerY, centerZ);
        }

        isTurning = false;
        glide.forget();
        half.from(blockX, blockY, blockZ, shadowMatrix);
    }

    @Override
    public Glide placeGliding(LightPath path, float angle, boolean isTurning, double x, double y, double z) {
        int blockX = (int) x;
        int blockY = (int) y;
        int blockZ = (int) z;
        int centerX = centerFor(blockX);
        int centerY = centerFor(blockY);
        int centerZ = centerFor(blockZ);

        if (resize(true)) {
            glide.forget();
        }

        this.isTurning = isTurning;
        int half = isTurning ? halfToDraw(angle, centerX, centerY, centerZ)
                : glide.rest(angle) || !halves[SunGlide.LEFT].isAt(centerX, centerY, centerZ) ? SunGlide.LEFT : SunGlide.NONE;

        if (half != SunGlide.NONE) {
            halves[half].place(path.skyMatrix(glide.angleOf(half)), centerX, centerY, centerZ);
        }

        halves[SunGlide.LEFT].from(blockX, blockY, blockZ, shadowMatrix);
        return new Glide(halves[SunGlide.RIGHT].from(blockX, blockY, blockZ, new Matrix4f()), glide.rightShare(angle));
    }

    /** At most one in a frame, the other can wait for the next. */
    private int halfToDraw(float angle, int centerX, int centerY, int centerZ) {
        long now = System.nanoTime();

        if (isOtherHalfStale || isTerrainDue(now) && hasTerrainChanged()) {
            isOtherHalfStale = false;
            terrainChangedNanoseconds = now;
            glide.forget();
        }

        int half = glide.follow(angle, now - terrainChangedNanoseconds > LOOK_AHEAD_NANOSECONDS);
        return half == SunGlide.NONE ? farthestFromCenter(centerX, centerY, centerZ) : half;
    }

    private static int centerFor(int block) {
        return Math.floorDiv(block, CENTER_STEP) * CENTER_STEP;
    }

    /** The half that is too far from the block it should be around, if one is. */
    private int farthestFromCenter(int x, int y, int z) {
        int farthest = SunGlide.NONE;
        int most = GLIDING_CENTER_DISTANCE;

        for (int i = SunGlide.LEFT; i <= SunGlide.RIGHT; i++) {
            Half half = halves[i];
            int distance = Math.max(Math.abs(half.centerX - x), Math.max(Math.abs(half.centerY - y), Math.abs(half.centerZ - z)));

            if (glide.has(i) && distance > most) {
                farthest = i;
                most = distance;
            }
        }

        return farthest;
    }

    @Override
    public void update(LightFrame frame) {
        ShadowMap.getEmpty(); // has to exist before the render pass that binds it

        long now = System.nanoTime();
        gameTime = frame.gameTime;

        // while the light turns this was settled along with where the halves are
        if (!isTurning && isTerrainDue(now) && hasTerrainChanged()) {
            halves[SunGlide.LEFT].isOutdated = true;
        }

        for (int i = SunGlide.LEFT; i <= SunGlide.RIGHT; i++) {
            if (halves[i].isOutdated) {
                halves[i].isOutdated = false;
                drawnTick = gameTime;
                drawnNanoseconds = now;
                drawTerrain(i);
                updates++;
            }
        }

        if (!onlyTints) {
            drawEntities(frame);
        }
    }

    /** Chunks loading in change terrain almost every frame, once per tick is enough for those. */
    private boolean isTerrainDue(long now) {
        return drawnTick != gameTime || now - drawnNanoseconds > REDRAW_NANOSECONDS;
    }

    private static int largestSize() {
        return RenderSystem.getDevice().getDeviceInfo().limits().maxTextureSizeForFormat(GpuFormat.D32_FLOAT);
    }

    /** Returns whether the maps were created or replaced. */
    private boolean resize(boolean needsHalves) {
        int wanted = onlyTints ? Math.min(LightingSettings.skyLightResolution, MOST_TINT_ONLY_SIZE) : LightingSettings.skyLightResolution;
        int size = Math.clamp(wanted, 512, largestSize());

        if (this.size == size && hasHalves == needsHalves && canTint == LightingSettings.skyLightTranslucentEnabled) {
            return false;
        }

        closeMaps();
        this.size = size;
        hasHalves = needsHalves;
        canTint = LightingSettings.skyLightTranslucentEnabled;

        if (onlyTints) {
            return true;
        }

        solid = new ShadowMap(size, size, false, "Sky light shadow map");
        dynamic = new ShadowMap(size / 2, size / 2, false, "Sky light entity shadow map");
        isDynamicDrawn = true; // it has never been cleared

        if (canTint) {
            translucent = createTintMap();
        }

        return true;
    }

    private ShadowMap createTintMap() {
        return new ShadowMap(hasHalves ? size : size / 2, size / 2, true, "Sky light tint map");
    }

    private static Collection<RenderRegion> loadedRegions() {
        RenderSectionManager sectionManager = Lighting.getSectionManager();
        return sectionManager == null ? List.of() : sectionManager.regions.getLoadedRegions();
    }

    private static boolean isOnMap(RenderRegion region, Half half) {
        return SunMapArea.isTouchedBy(
                half.matrix,
                region.getOriginX() - half.centerX, region.getOriginY() - half.centerY, region.getOriginZ() - half.centerZ,
                RenderRegion.REGION_WIDTH_M, RenderRegion.REGION_HEIGHT_M, RenderRegion.REGION_LENGTH_M);
    }

    /** Changes with anything that casts a shadow, or tints one. */
    private static int contentVersion(RenderRegion region) {
        return ((RenderRegionExt) region).lightwork$getContents().getCasterVersion();
    }

    /** Changes as well when Sodium only moves geometry, after which its draws have to be collected again. */
    private static int geometryVersion(RenderRegion region) {
        return ((RenderRegionExt) region).lightwork$getGeometryVersion();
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
        Half half = halves[isTurning && !glide.has(SunGlide.LEFT) ? SunGlide.RIGHT : SunGlide.LEFT];
        int onMap = 0;

        for (RenderRegion region : loadedRegions()) {
            if (!isOnMap(region, half)) {
                continue;
            }

            if (!looksAsDrawn(region)) {
                return true;
            }

            onMap++;
        }

        // regions that were unloaded
        return onMap != half.regions.size();
    }

    private void drawTerrain(int index) {
        Half half = halves[index];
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

        half.regions.clear();

        for (RenderRegion region : regions) {
            if (!isOnMap(region, half)) {
                continue;
            }

            half.regions.add(region);

            if (canBeDrawnAgain(region)) {
                continue;
            }

            // terrain can still change after the halves were placed
            isOtherHalfStale |= isTurning && glide.has(1 - index) && !looksAsDrawn(region);

            RegionDraws old = drawsByRegion.put(region, collectDraws(region));

            if (old != null) {
                old.close();
            }
        }

        QuadIndices.upload();

        if (!onlyTints) {
            drawTerrain(solid, index, false);
        }

        half.hasTranslucent = canTint && hasTranslucentDraws(half);

        if (half.hasTranslucent && translucent == null) {
            translucent = createTintMap();
        }

        if (half.hasTranslucent || !half.isTintClear && translucent != null) {
            drawTerrain(translucent, index, true);
            half.isTintClear = !half.hasTranslucent;
        }
    }

    private boolean hasTranslucentDraws(Half half) {
        for (RenderRegion region : half.regions) {
            if (drawsByRegion.get(region).translucent != null) {
                return true;
            }
        }

        return false;
    }

    private RegionDraws collectDraws(RenderRegion region) {
        BitSet darkSections = darkSections(region);
        List<RenderSection> sections = new ArrayList<>();

        for (RenderSection section : ((RenderRegionAccessor) region).lightwork$sections()) {
            if (section != null && hasGeometry(region, section.getSectionIndex()) && !darkSections.get(section.getSectionIndex())) {
                sections.add(section);
            }
        }

        return new RegionDraws(contentVersion(region), geometryVersion(region), HiddenLight.isLeftOut(), sections.size(), darkSections,
                onlyTints ? null : collectDraws(region, sections, Lighting.solidPasses), collectDraws(region, sections, TRANSLUCENT_PASSES));
    }

    /** Those with geometry that is left out, as the sky doesn't reach it. A roof that opens changes this without changing what is below. */
    private static BitSet darkSections(RenderRegion region) {
        BitSet dark = new BitSet(RenderRegion.REGION_SIZE);

        if (HiddenLight.isLeftOut()) {
            for (int section = 0; section < RenderRegion.REGION_SIZE; section++) {
                if (!((RenderRegionExt) region).lightwork$getContents().isSkylit(section) && hasGeometry(region, section)) {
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

    private void drawTerrain(ShadowMap map, int index, boolean isTranslucent) {
        RenderPass.RenderArea area = new RenderPass.RenderArea(index * map.height, 0, map.height, map.height);
        map.update(() -> "Update sky light " + (isTranslucent ? "translucent" : "solid") + " shadow map", area, pass -> {
            pass.setViewport(area.x(), area.y(), area.width(), area.height());
            drawRegions(pass, halves[index], map.hasColor, isTranslucent);
        });
    }

    private void drawRegions(RenderPass pass, Half half, boolean hasColor, boolean isTranslucent) {
        if (!LightPipelines.use(pass, LightPipelines.skyLightShadowMap(hasColor, null))) {
            return;
        }

        pass.setUniform(
                "u_BlockTex",
                Minecraft.getInstance().getTextureManager().getTexture(Lighting.transmissionAtlasLocation).textureView(),
                RenderSystem.getSamplerCache().getClampToEdge(FilterMode.NEAREST));
        QuadIndices.bind(pass);

        for (RenderRegion region : half.regions) {
            RegionDraws regionDraws = drawsByRegion.get(region);
            DrawList draws = isTranslucent ? regionDraws.translucent : regionDraws.solid;
            RenderRegion.DeviceResources resources = region.getResources();

            if (draws == null || resources == null) {
                continue;
            }

            PushConstants.begin()
                    .mat4(half.matrix)
                    .vec4(region.getOriginX() - half.centerX, region.getOriginY() - half.centerY, region.getOriginZ() - half.centerZ, 0.0F)
                    .push(pass);
            pass.setVertexBuffer(0, resources.getGeometryBuffer().slice());
            draws.draw(pass);
        }
    }

    private static boolean castsShadow(EntityGeometry.Entry entry, Vec3 camera, double distance) {
        return entry.hasDraws() && entry.castsInSkyLight() && entry.bounds.distanceToSqr(camera) <= distance * distance;
    }

    private void drawEntities(LightFrame frame) {
        double distance = LightingSettings.skyLightEntityShadowDistance;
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

        Half around = halves[SunGlide.LEFT];
        Matrix4f matrix = around.matrix.translate(
                (float) (frame.camera.x - around.centerX),
                (float) (frame.camera.y - around.centerY),
                (float) (frame.camera.z - around.centerZ),
                new Matrix4f());

        drawEntities(dynamic, matrix, camera, distance);

        if (hasDynamicTint) {
            if (dynamicTint == null) {
                dynamicTint = new ShadowMap(size / 4, size / 4, true, "Sky light entity tint map");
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
    public int bind(RenderPass pass) {
        GpuSampler sampler = RenderSystem.getSamplerCache().getClampToEdge(FilterMode.NEAREST);
        ShadowMap entities = hasDynamic && dynamic != null ? dynamic : ShadowMap.getEmpty();
        ShadowMap entityTint = hasDynamicTint && dynamicTint != null ? dynamicTint : ShadowMap.getEmpty();

        pass.setUniform("u_ShadowTex", solid.getDepth(), sampler);
        pass.setUniform("u_DynamicShadowTex", entities.getDepth(), sampler);
        pass.setUniform("u_DynamicTintTex", entityTint.getColor(), sampler);
        pass.setUniform("u_DynamicTintDepthTex", entityTint.getDepth(), sampler);
        bindTints(pass);

        return (hasDynamic ? FLAG_DYNAMIC : 0)
                | (hasTints() ? FLAG_TRANSLUCENT : 0)
                | (hasDynamicTint ? FLAG_DYNAMIC_TINT : 0);
    }

    @Override
    public void bindTints(RenderPass pass) {
        GpuSampler sampler = RenderSystem.getSamplerCache().getClampToEdge(FilterMode.NEAREST);
        ShadowMap tint = hasTints() && translucent != null ? translucent : ShadowMap.getEmpty();

        pass.setUniform("u_TranslucentColorTex", tint.getColor(), sampler);
        pass.setUniform("u_TranslucentDepthTex", tint.getDepth(), sampler);
    }

    @Override
    public boolean hasTints() {
        return halves[SunGlide.LEFT].hasTranslucent || glide.has(SunGlide.RIGHT) && halves[SunGlide.RIGHT].hasTranslucent;
    }

    private void closeMaps() {
        close(solid);
        close(translucent);
        close(dynamic);
        close(dynamicTint);
        size = 0;
        solid = null;
        translucent = null;
        halves[SunGlide.LEFT].isTintClear = false;
        halves[SunGlide.RIGHT].isTintClear = false;
        hasDynamic = false;
        hasDynamicTint = false;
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

        for (Half half : halves) {
            half.regions.clear();
            half.hasTranslucent = false;
        }
    }
}
