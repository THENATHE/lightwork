package net.typho.vibrancy.storage;

import com.mojang.blaze3d.pipeline.RenderPipeline;
import com.mojang.blaze3d.vertex.VertexFormat;
import com.mojang.renderpearl.api.commands.RenderPass;
import com.thenathe.vibrancyvulkanized.VibrancySettings;
import com.thenathe.vibrancyvulkanized.air.HiddenLight;
import com.thenathe.vibrancyvulkanized.air.LampAir;
import com.thenathe.vibrancyvulkanized.air.LampReach;
import com.thenathe.vibrancyvulkanized.air.SectionChange;
import com.thenathe.vibrancyvulkanized.dynamic.DynamicLight;
import com.thenathe.vibrancyvulkanized.render.BlockLightRenderer;
import com.thenathe.vibrancyvulkanized.render.CubeShadowProjection;
import com.thenathe.vibrancyvulkanized.render.DrawList;
import com.thenathe.vibrancyvulkanized.render.EntityBatch;
import com.thenathe.vibrancyvulkanized.render.EntityGeometry;
import com.thenathe.vibrancyvulkanized.render.EntityShadowMaps;
import com.thenathe.vibrancyvulkanized.render.LampGrid;
import com.thenathe.vibrancyvulkanized.render.LightFrame;
import com.thenathe.vibrancyvulkanized.render.LightLimit;
import com.thenathe.vibrancyvulkanized.render.LightPipelines;
import com.thenathe.vibrancyvulkanized.render.LightShadowProvider;
import com.thenathe.vibrancyvulkanized.render.PushConstants;
import com.thenathe.vibrancyvulkanized.render.QuadDraws;
import com.thenathe.vibrancyvulkanized.render.ScissorRect;
import com.thenathe.vibrancyvulkanized.rt.RayBudget;
import it.unimi.dsi.fastutil.ints.IntSet;
import it.unimi.dsi.fastutil.ints.IntSets;
import java.util.ArrayList;
import java.util.Collection;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import net.caffeinemc.mods.sodium.client.model.quad.properties.ModelQuadFacing;
import net.caffeinemc.mods.sodium.client.render.chunk.DefaultChunkRenderer;
import net.caffeinemc.mods.sodium.client.render.chunk.LocalSectionIndex;
import net.caffeinemc.mods.sodium.client.render.chunk.RenderSection;
import net.caffeinemc.mods.sodium.client.render.chunk.data.SectionRenderDataUnsafe;
import net.caffeinemc.mods.sodium.client.render.chunk.region.RenderRegion;
import net.caffeinemc.mods.sodium.client.render.chunk.terrain.TerrainRenderPass;
import net.caffeinemc.mods.sodium.client.render.viewport.CameraTransform;
import net.caffeinemc.mods.sodium.client.render.viewport.Viewport;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import net.minecraft.core.BlockPos;
import net.minecraft.util.Mth;
import net.minecraft.world.level.block.state.BlockState;
import net.typho.vibrancy.BlockLightType;
import net.typho.vibrancy.Vibrancy;
import net.typho.vibrancy.ext.RenderRegionExt;
import net.typho.vibrancy.ext.SpriteContentsExt;
import net.typho.vibrancy.mixin.collection.RenderRegionAccessor;
import org.joml.Vector3f;
import org.jspecify.annotations.Nullable;

public class RaytracedLight implements AutoCloseable {
    /**
     * The farthest a light can be set to reach, in blocks. That is the width of a section, so a light only ever touches its
     * own section and those next to it, and nothing further away is searched for geometry, entities or changed blocks.
     */
    public static final int MAX_LIGHT_RADIUS = 16;

    private static int count;

    /** Always the same but for a {@link DynamicLight}, and so is where exactly it is. */
    public BlockPos pos;
    public final BlockState state;
    public final BlockLightType.Raytraced.Info info;

    // debug info
    public int numCollects;
    public int numUpdates;

    /** Set when sections were added or changed nearby, but not when only their light did. */
    public boolean collectDirty = true;

    private boolean isChangedByPlayer;

    public double x;
    public double y;
    public double z;

    public double distanceSquared;
    private int moves;
    private int @Nullable [] lampCells;

    private @Nullable LampAir air;
    private boolean isConnected = true;
    private boolean isOnlySeenThroughBlocks;
    private boolean needsMapAtOnce;
    /** Whether its light gets to anything that colours it. */
    private boolean isTinted = true;

    private float limitFade = 1f;
    private long lastVisible = Long.MIN_VALUE;

    private boolean wantsRays;
    private @Nullable Float tracedShare;
    private EntityShadowMaps.@Nullable Row entityShadows;

    private Collection<TextureAtlasSprite> animatedTextures = List.of();
    private boolean animatedCutout;
    private Map<RenderRegion, List<RenderSection>> sections = Map.of();
    /** The same as {@link #sections}, for going through all of them. */
    private List<RenderSection> allSections = List.of();
    private final List<RegionDraws> draws = new ArrayList<>();
    private boolean hasTranslucentDraws;

    public RaytracedLight(BlockPos pos, BlockState state, BlockLightType.Raytraced.Info info) {
        this.pos = pos;
        this.state = state;
        this.info = info;
        x = pos.getX() + (double) info.offset().x();
        y = pos.getY() + (double) info.offset().y();
        z = pos.getZ() + (double) info.offset().z();
        count++;
    }

    /** See {@link LampGrid#cellsOf}. Only for lights that don't move. */
    public final int[] getLampCells() {
        if (lampCells == null) {
            lampCells = LampGrid.cellsOf(x, y, z, info.radius());
        }

        return lampCells;
    }

    /** Goes up whenever the light is somewhere else, for those that keep something about where it is. */
    public final int getMoves() {
        return moves;
    }

    protected final void moveTo(double x, double y, double z) {
        moves++;
        this.x = x;
        this.y = y;
        this.z = z;
        pos = BlockPos.containing(x, y, z);
    }

    /** How much further than it reaches, in blocks, sections are looked for. */
    public float margin() {
        return 0f;
    }

    /** Whether it is also drawn on faces that point away from it. */
    protected boolean drawsEveryFace() {
        return false;
    }

    /** Whether water, glass and the like are drawn with it. */
    protected boolean drawsTranslucent() {
        return true;
    }

    /** Whether it is where it is for good, so that it can be worked out where its light gets to. */
    protected boolean staysInPlace() {
        return true;
    }

    /** The entities that are out of this light altogether, so that they neither cast a shadow nor have any on them. */
    public IntSet hiddenEntities() {
        return IntSets.EMPTY_SET;
    }

    public final boolean isHidden(int entityId) {
        return entityId != EntityGeometry.NO_ENTITY && hiddenEntities().contains(entityId);
    }

    private record RegionDraws(RenderRegion region, int version, @Nullable DrawList solid, @Nullable DrawList translucent) {
    }

    /** How many there are at the moment. */
    public static int getCount() {
        return count;
    }

    /** Below 1 for the furthest lights when there are too many, see {@link LightLimit}. */
    public float getLimitFade() {
        return limitFade;
    }

    /** Set every frame, see {@link RayBudget}. */
    public boolean wantsRays() {
        return wantsRays;
    }

    public void setWantsRays(boolean wantsRays) {
        this.wantsRays = wantsRays;
    }

    /** How much of the light has ray traced shadows, the rest uses its shadow map. Null if it just came into view. */
    public @Nullable Float getTracedShare() {
        return tracedShare;
    }

    public void setTracedShare(@Nullable Float tracedShare) {
        this.tracedShare = tracedShare;
    }

    /** Null while no entity casts a shadow from this light. */
    public EntityShadowMaps.@Nullable Row getEntityShadows() {
        return entityShadows;
    }

    public void setEntityShadows(EntityShadowMaps.@Nullable Row entityShadows) {
        this.entityShadows = entityShadows;
    }

    public Collection<TextureAtlasSprite> getAnimatedTextures() {
        return animatedTextures;
    }

    public boolean getAnimatedCutout() {
        return animatedCutout;
    }

    public Map<RenderRegion, List<RenderSection>> getSections() {
        return sections;
    }

    public boolean hasTranslucentDraws() {
        return hasTranslucentDraws;
    }

    @Override
    public void close() {
        count--;
        BlockLightRenderer.release(this);
        closeDraws();
    }

    /** For when terrain isn't drawn just for this light. What the lists point to can be gone the next time they are needed. */
    public void closeDraws() {
        for (RegionDraws inRegion : draws) {
            if (inRegion.solid != null) {
                inRegion.solid.close();
            }

            if (inRegion.translucent != null) {
                inRegion.translucent.close();
            }
        }

        draws.clear();
        hasTranslucentDraws = false;
    }

    public void updateDistance(CameraTransform camera) {
        distanceSquared = Mth.square(x - camera.x) + Mth.square(y - camera.y) + Mth.square(z - camera.z);
    }

    /** {@code frame} counts up by one with every frame. A light that just came into view doesn't have to fade in. */
    public void updateLimitFade(float target, long frame, float seconds) {
        if (lastVisible == frame - 1) {
            limitFade = LightLimit.approach(limitFade, target, seconds);
        } else {
            limitFade = target;
            tracedShare = null;
        }

        lastVisible = frame;
    }

    /**
     * Finds out whether there is any way through the air from it to the camera. Without one nothing it shines on can be seen,
     * wherever the camera looks. Returns false if there is none.
     */
    public boolean updateConnection() {
        boolean wasConnected = isConnected && !isOnlySeenThroughBlocks;
        boolean wasSeen = isConnected;
        isConnected = !HiddenLight.isLeftOut() || !staysInPlace() || air().isConnected(HiddenLight.air());

        // out of a block all lamps are in sight, and that is no reason to draw hundreds of maps in one frame
        isOnlySeenThroughBlocks = isConnected && !wasConnected && HiddenLight.isLeftOut() && HiddenLight.air().isCameraInBlock();

        if (isConnected && !wasConnected && !isOnlySeenThroughBlocks) {
            // somebody opened a wall, and what is behind it has to be lit by the time it is seen
            needsMapAtOnce = true;
        } else if (!isConnected && wasSeen) {
            BlockLightRenderer.release(this);
        }

        return isConnected;
    }

    private LampAir air() {
        if (air == null) {
            air = new LampAir(pos.getX(), pos.getY(), pos.getZ(), x, y, z);
        }

        return air;
    }

    /** Whether it had to do without a shadow map until now for being out of sight, and can't wait for one once it isn't. */
    public boolean needsMapAtOnce() {
        return needsMapAtOnce;
    }

    public void setNeedsMapAtOnce(boolean needsMapAtOnce) {
        this.needsMapAtOnce = needsMapAtOnce;
    }

    /** Whether the player changed a block near it that its shadows don't have yet. */
    public boolean isChangedByPlayer() {
        return isChangedByPlayer;
    }

    /** When its maps are drawn again. */
    public void onMapsUpdated() {
        numUpdates++;
        isChangedByPlayer = false;
    }

    /** Whether water, glass or the like is anywhere its light gets to. */
    public boolean isTinted() {
        return isTinted;
    }

    public boolean isCulled(Viewport viewport) {
        for (RenderSection section : allSections) {
            if (Vibrancy.isVisible(section, viewport)) {
                return false;
            }
        }

        return true;
    }

    /** Whether any part of a section can be lit. Sections keep a block of slack for models that reach out of them. */
    public boolean reaches(RenderSection section) {
        return CubeShadowProjection.isInRadius(
                info.radius() + margin(),
                section.getOriginX() - 1 - x,
                section.getOriginY() - 1 - y,
                section.getOriginZ() - 1 - z,
                section.getOriginX() + 17 - x,
                section.getOriginY() + 17 - y,
                section.getOriginZ() + 17 - z
        );
    }

    /** For a section that it {@link #reaches}. */
    public void onSectionChanged(RenderSection section, SectionChange change) {
        collectDirty = true;
        isChangedByPlayer = isChangedByPlayer || change.isByPlayer();
        int solidFaces = facesWith(section, change.solid());
        int translucentFaces = facesWith(section, change.translucent());

        if ((solidFaces | translucentFaces) != 0) {
            BlockLightRenderer.invalidate(this, solidFaces, translucentFaces);
        }
    }

    /** Which of its six views anything in some eighths of a section can be in, one bit each. */
    private int facesWith(RenderSection section, int cells) {
        FacesOfBoxes faces = new FacesOfBoxes();
        SectionChange.forEachBox(section, cells, faces);
        return faces.found;
    }

    /** The views of the sections in {@code sections} that aren't in {@code known}. */
    private int facesWithout(List<RenderSection> known, List<RenderSection> sections) {
        int faces = 0;

        for (RenderSection section : sections) {
            if (!known.contains(section)) {
                faces |= facesWith(section, SectionChange.EVERYTHING.solid());
            }
        }

        return faces;
    }

    private final class FacesOfBoxes implements SectionChange.BoxConsumer {
        private int found;

        @Override
        public void accept(double minX, double minY, double minZ, double maxX, double maxY, double maxZ) {
            if (CubeShadowProjection.isInRadius(info.radius(), minX - x, minY - y, minZ - z, maxX - x, maxY - y, maxZ - z)) {
                found |= CubeShadowProjection.facesOf(minX - x, minY - y, minZ - z, maxX - x, maxY - y, maxZ - z);
            }
        }
    }

    public void collect() {
        var sectionManager = Vibrancy.getSectionManager();

        if (sectionManager == null) {
            return;
        }

        var regions = sectionManager.regions;
        var found = new LinkedHashMap<RenderRegion, List<RenderSection>>();
        int radius = (int) Math.ceil(info.radius() + margin()) + 1;
        LampReach reach = HiddenLight.isLeftOut() && staysInPlace() ? air().follow(HiddenLight.air(), info.radius()) : null;
        boolean wasTinted = isTinted;
        isTinted = reach == null;

        for (int chunkX = (pos.getX() - radius) >> 4; chunkX <= (pos.getX() + radius) >> 4; chunkX++) {
            for (int chunkY = (pos.getY() - radius) >> 4; chunkY <= (pos.getY() + radius) >> 4; chunkY++) {
                for (int chunkZ = (pos.getZ() - radius) >> 4; chunkZ <= (pos.getZ() + radius) >> 4; chunkZ++) {
                    var region = regions.getForChunk(chunkX, chunkY, chunkZ);

                    if (region == null) {
                        continue;
                    }

                    var section = ((RenderRegionAccessor) region).vibrancy$sections()[LocalSectionIndex.pack(chunkX, chunkY, chunkZ)];

                    if (section != null && reaches(section) && (reach == null || reach.touches(chunkX, chunkY, chunkZ))) {
                        found.computeIfAbsent(region, key -> new ArrayList<>()).add(section);
                        isTinted = isTinted || reach.touchesTint(chunkX, chunkY, chunkZ);
                    }
                }
            }
        }

        List<RenderSection> before = allSections;
        sections = found;
        allSections = new ArrayList<>();
        found.values().forEach(allSections::addAll);

        if (!allSections.equals(before)) {
            // its light gets to somewhere else now, where nothing has to have changed
            int faces = facesWithout(before, allSections) | facesWithout(allSections, before);
            BlockLightRenderer.invalidate(this, faces, faces);
        }

        if (isTinted != wasTinted) {
            BlockLightRenderer.invalidate(this, 0, CubeShadowProjection.ALL_FACES);
        }

        collectAnimatedTextures();
        closeDraws();
        collectDirty = false;
        numCollects++;
    }

    private void collectAnimatedTextures() {
        // whether each of them has translucent parts
        var textures = new LinkedHashMap<TextureAtlasSprite, Boolean>();

        sections.forEach((region, sections) -> {
            for (RenderSection section : sections) {
                var sprites = region.getAnimatedSprites(section.getSectionIndex());

                if (sprites == null) {
                    continue;
                }

                for (TextureAtlasSprite sprite : sprites) {
                    if (((SpriteContentsExt) sprite.contents()).vibrancy$isMeaningfullyAnimated()) {
                        textures.put(sprite, sprite.contents().transparency().hasTranslucent());
                    }
                }
            }
        });

        animatedCutout = textures.containsValue(false);

        if (textures.isEmpty()) {
            animatedTextures = List.of();
            return;
        }

        var transmissionAtlas = Vibrancy.getTransmissionAtlas();
        var transmissionSprites = new ArrayList<TextureAtlasSprite>(textures.size());

        for (TextureAtlasSprite sprite : textures.keySet()) {
            transmissionSprites.add(transmissionAtlas.getSprite(sprite.contents().name()));
        }

        animatedTextures = transmissionSprites;
    }

    /** Draw lists point into Sodium's buffers, so they are rebuilt whenever something in those moved. */
    public void prepareDraws() {
        if (areDrawsCurrent()) {
            return;
        }

        closeDraws();

        sections.forEach((region, sections) -> {
            // faces pointing away from the light can't be lit, unless it shines through them
            DrawList solid = collectDraws(region, sections, Vibrancy.solidPasses, !drawsEveryFace());
            DrawList translucent = drawsTranslucent() ? collectDraws(region, sections, Vibrancy.translucentPasses, false) : null;

            draws.add(new RegionDraws(region, ((RenderRegionExt) region).vibrancy$getGeometryVersion(), solid, translucent));
            hasTranslucentDraws = hasTranslucentDraws || translucent != null;
        });
    }

    private boolean areDrawsCurrent() {
        if (draws.size() != sections.size()) {
            return false;
        }

        for (RegionDraws inRegion : draws) {
            if (inRegion.version != ((RenderRegionExt) inRegion.region).vibrancy$getGeometryVersion()) {
                return false;
            }
        }

        return true;
    }

    private @Nullable DrawList collectDraws(RenderRegion region, List<RenderSection> sections, List<TerrainRenderPass> passes, boolean onlyFacingLight) {
        for (TerrainRenderPass pass : passes) {
            var storage = region.getStorage(pass);

            if (storage == null) {
                continue;
            }

            for (RenderSection section : sections) {
                long pMeshData = storage.getDataPointer(section.getSectionIndex());
                int facings = onlyFacingLight
                        ? DefaultChunkRenderer.getVisibleFaces(pos.getX(), pos.getY(), pos.getZ(), section.getChunkX(), section.getChunkY(), section.getChunkZ())
                        : ModelQuadFacing.ALL;
                int mask = SectionRenderDataUnsafe.getSliceMask(pMeshData) & facings;

                if (mask != 0) {
                    DrawList.Builder.add(pMeshData, mask);
                }
            }
        }

        return DrawList.Builder.build();
    }

    /** The part of its light in this frame that rays have the shadows of. */
    public final Vector3f tracedColor(LightFrame frame) {
        return color(frame, tracedShare == null ? 0f : tracedShare);
    }

    /** Colour for this frame, flickering lights change it a little over time. */
    public Vector3f color(LightFrame frame, float share) {
        float brightness = VibrancySettings.raytracedLightBrightness * limitFade * share;

        if (info.flicker() > 0f) {
            float time = (frame.gameTime % 24000L + frame.partialTick) / 20f * 4f;
            float step = (float) Math.floor(time);
            float noise = Mth.lerp(time - step, noise((int) step), noise((int) step + 1));
            brightness *= 1 + info.flicker() * VibrancySettings.flickerStrength * (noise * 2 - 1);
        }

        return info.color().mul(brightness, new Vector3f());
    }

    /** Where the shadows of entities are, and those of translucent blocks above that. The flags have the place of all others. */
    public final int shadowPlaces() {
        return (entityShadows == null ? 0 : entityShadows.index()) | BlockLightRenderer.getShadowMaps().tintPlace(this) << 8;
    }

    public static float specularStrength() {
        return VibrancySettings.specularEnabled ? VibrancySettings.specularStrength : 0f;
    }

    /** Lights with another one flicker at other times. */
    protected int flickerSeed() {
        return pos.hashCode();
    }

    private float noise(int step) {
        int hash = Mth.murmurHash3Mixer(flickerSeed() + step * -0x61c88647);
        return (hash >>> 8) / (float) (1 << 24);
    }

    private boolean setScissor(RenderPass pass, LightFrame frame) {
        var rect = ScissorRect.aroundCube(
                frame.viewProjection,
                (float) (x - frame.camera.x),
                (float) (y - frame.camera.y),
                (float) (z - frame.camera.z),
                info.radius(),
                frame.screenWidth,
                frame.screenHeight
        );

        if (rect == null) {
            return false;
        }

        pass.enableScissor(rect.x(), rect.y(), rect.width(), rect.height());
        return true;
    }

    /** {@code share} is how much of the light to add, the rest comes from drawing it with another provider. */
    public boolean render(RenderPass pass, LightFrame frame, LightShadowProvider shadows, float share, boolean translucent) {
        if (!setScissor(pass, frame)) {
            return false;
        }

        int flags = BlockLightRenderer.bindShadows(pass, this, shadows);

        for (RegionDraws inRegion : draws) {
            RenderRegion region = inRegion.region;
            DrawList list = translucent ? inRegion.translucent : inRegion.solid;
            var resources = region.getResources();

            if (list == null || resources == null) {
                continue;
            }

            PushConstants constants = terrainConstants(region, frame, flags, share);
            shadows.writeShadowData(constants, this);
            constants.push(pass);
            BlockLightRenderer.bindGeometry(pass, resources.getGeometryBuffer());
            list.draw(pass);
        }

        return true;
    }

    /** What the shader needs to know for a region, without the data of the shadow provider. */
    protected PushConstants terrainConstants(RenderRegion region, LightFrame frame, int flags, float share) {
        Vector3f color = color(frame, share);

        return PushConstants.begin()
                .vec4(
                        region.getOriginX() - frame.camera.intX,
                        region.getOriginY() - frame.camera.intY,
                        region.getOriginZ() - frame.camera.intZ,
                        info.radius()
                )
                .vec4(
                        (float) (x - region.getOriginX()),
                        (float) (y - region.getOriginY()),
                        (float) (z - region.getOriginZ()),
                        flags
                )
                .vec4(color.x, color.y, color.z, specularStrength())
                .vec4(frame.ageOf(region), region.getId(), VibrancySettings.specularExponent, shadowPlaces());
    }

    /** The same for entities, whose vertices are relative to the camera. {@code layers} is that of the {@link EntityBatch}. */
    protected PushConstants entityConstants(LightFrame frame, int flags, float share, float layers) {
        Vector3f color = color(frame, share);

        return PushConstants.begin()
                .vec4(0f, 0f, 0f, info.radius())
                .vec4(
                        (float) (x - frame.camera.x),
                        (float) (y - frame.camera.y),
                        (float) (z - frame.camera.z),
                        flags
                )
                .vec4(color.x, color.y, color.z, specularStrength())
                .vec4(0f, layers, VibrancySettings.specularExponent, shadowPlaces());
    }

    protected RenderPipeline entityPipeline(LightShadowProvider shadows, VertexFormat format, boolean translucent) {
        return LightPipelines.blockLight(shadows, format, translucent);
    }

    /** Whether models of this kind have all that the shader reads. */
    protected boolean canDraw(EntityBatch batch) {
        return true;
    }

    public void renderDynamic(RenderPass pass, LightFrame frame, LightShadowProvider shadows, float share, boolean translucent, boolean darkens) {
        if (!isAnyLit(translucent) || !setScissor(pass, frame)) {
            return;
        }

        int flags = BlockLightRenderer.bindShadows(pass, this, shadows);
        VertexFormat format = null;
        boolean isUsable = false;

        for (EntityBatch batch : EntityGeometry.getBatches()) {
            if (batch.key.isTranslucent() != translucent || !canDraw(batch) || darkens && !batch.hasLightLevel()) {
                continue;
            }

            if (batch.key.format() != format) {
                format = batch.key.format();
                isUsable = EntityGeometry.usePipeline(pass, darkens
                        ? LightPipelines.blockLightDarkness(shadows, format)
                        : entityPipeline(shadows, format, translucent));

                if (!isUsable && shadows != BlockLightRenderer.getShadowMaps()) {
                    // frees what the shader reads, so the rest has to come from the shadow map, which is drawn with next
                    BlockLightRenderer.giveUpRays();
                    return;
                }
            }

            if (isUsable && collectLit(batch, translucent)) {
                PushConstants constants = entityConstants(frame, flags, share, batch.getLayers());
                shadows.writeShadowData(constants, this);
                constants.push(pass);
                batch.bindTexture(pass);
                batch.bindMaterial(pass);
                QuadDraws.draw(pass);
            }
        }
    }

    /** Adds the parts of all lit entities to {@link QuadDraws}. Returns false if there are none. */
    private boolean collectLit(EntityBatch batch, boolean translucent) {
        for (int part = 0; part < batch.size(); part++) {
            if (isLit(batch.entry(part), translucent)) {
                batch.collect(part);
            }
        }

        return !QuadDraws.isEmpty();
    }

    private boolean isAnyLit(boolean translucent) {
        for (EntityGeometry.Entry entity : EntityGeometry.getEntries()) {
            if (isLit(entity, translucent)) {
                return true;
            }
        }

        return false;
    }

    private boolean isLit(EntityGeometry.Entry entity, boolean translucent) {
        return entity.isVisible && entity.hasDraws(translucent) && !isHidden(entity.entityId) && entity.isReachedBy(this);
    }
}
