package com.thenathe.lightwork.lighting.storage;

import com.thenathe.lightwork.api.ArrivalBudget;
import com.thenathe.lightwork.api.SharedBlocks;
import com.thenathe.lightwork.lighting.BlockLightType;
import com.thenathe.lightwork.lighting.Lighting;
import com.thenathe.lightwork.lighting.LightingSettings;
import com.thenathe.lightwork.lighting.air.HiddenLight;
import com.thenathe.lightwork.lighting.air.LampAir;
import com.thenathe.lightwork.lighting.air.LampReach;
import com.thenathe.lightwork.lighting.air.SectionChange;
import com.thenathe.lightwork.lighting.dynamic.DynamicLight;
import com.thenathe.lightwork.lighting.ext.SpriteContentsExt;
import com.thenathe.lightwork.lighting.mixin.collection.RenderRegionAccessor;
import com.thenathe.lightwork.lighting.render.BlockLightRenderer;
import com.thenathe.lightwork.lighting.render.CubeShadowProjection;
import com.thenathe.lightwork.lighting.render.EntityGeometry;
import com.thenathe.lightwork.lighting.render.EntityShadowMaps;
import com.thenathe.lightwork.lighting.render.LampBox;
import com.thenathe.lightwork.lighting.render.LampGrid;
import com.thenathe.lightwork.lighting.render.LightFrame;
import com.thenathe.lightwork.lighting.render.LightLimit;
import com.thenathe.lightwork.lighting.render.ShadowSpots;
import com.thenathe.lightwork.lighting.rt.RayBudget;
import it.unimi.dsi.fastutil.ints.IntSet;
import it.unimi.dsi.fastutil.ints.IntSets;
import java.util.ArrayList;
import java.util.Collection;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import net.caffeinemc.mods.sodium.client.render.chunk.LocalSectionIndex;
import net.caffeinemc.mods.sodium.client.render.chunk.RenderSection;
import net.caffeinemc.mods.sodium.client.render.chunk.region.RenderRegion;
import net.caffeinemc.mods.sodium.client.render.viewport.CameraTransform;
import net.caffeinemc.mods.sodium.client.render.viewport.Viewport;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import net.minecraft.core.BlockPos;
import net.minecraft.util.Mth;
import net.minecraft.world.level.block.state.BlockState;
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
    private final float level;
    private final boolean castsOnly;
    private final boolean isForLamps;
    private @Nullable SharedShadows sharedShadows;
    private int ownBox = LampBox.WHOLE_BLOCK;

    /** How often it was looked up where its light gets to, see {@link #collect}. */
    public int numCollects;

    // debug info
    public int numUpdates;

    /** Set when sections were added or changed nearby, but not when only their light did. */
    public boolean collectDirty = true;
    /** The frame since which it is {@link #collectDirty}, as {@link ArrivalBudget#frame} counts them. */
    public int waitsSince = ArrivalBudget.shared().frame();
    /** The last frame in which it was among the lights that are asked whether they are. */
    public int lastInLine;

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

    public RaytracedLight(BlockPos pos, BlockState state, BlockLightType.Raytraced.Info info) {
        this.pos = pos;
        this.state = state;
        this.info = info;
        level = state.getLightEmission();
        castsOnly = false;
        isForLamps = false;
        x = pos.getX() + (double) info.offset().x();
        y = pos.getY() + (double) info.offset().y();
        z = pos.getZ() + (double) info.offset().z();
        count++;
    }

    /** For a lamp that is one of several blocks in its space, and shines from where it stands there. */
    public RaytracedLight(BlockPos pos, SharedBlocks.Piece lamp, BlockLightType.Raytraced.Info info) {
        this(pos, lamp.state(), info);
        x += lamp.x();
        y += lamp.y();
        z += lamp.z();
        ownBox = LampBox.of(lamp, info.offset().x(), info.offset().y(), info.offset().z());
    }

    /** The same for the shadows of a light that something else draws. {@code spot} is over the middle of the block that shines. */
    public RaytracedLight(ShadowSpots.Spot spot, SharedBlocks.Piece lamp) {
        this(spot);
        ownBox = LampBox.of(lamp, 0.5, 0.5, 0.5);
    }

    /** For the shadows of a light that something else draws, which adds nothing to the picture itself. See {@link ShadowSpots}. */
    public RaytracedLight(ShadowSpots.Spot spot) {
        this(spot, false);
    }

    /**
     * {@code isForLamps} is for the point that several lamps have their shadows from ({@link SharedShadows}). Its level is how far
     * it reaches, which is a few blocks further than a lamp can.
     */
    public RaytracedLight(ShadowSpots.Spot spot, boolean isForLamps) {
        pos = spot.block();
        state = spot.state();
        info = new BlockLightType.Raytraced.Info(new Vector3f(), isForLamps ? spot.level() : Math.min(spot.level(), MAX_LIGHT_RADIUS), new Vector3f(), 0f);
        level = spot.level();
        castsOnly = true;
        this.isForLamps = isForLamps;
        x = spot.x();
        y = spot.y();
        z = spot.z();
        count++;
    }

    /** The level of the game's light where it is. */
    public final float level() {
        return level;
    }

    /** Whether it only has the shadows of a light, and none to draw. */
    public final boolean castsOnly() {
        return castsOnly;
    }

    /** Whether its shadows are those of lamps, which take them into account themselves. */
    public final boolean isForLamps() {
        return isForLamps;
    }

    /** Where rays to the lamp end, see {@link LampBox}. */
    public final int ownBox() {
        return ownBox;
    }

    /** Null for a lamp with shadows of its own. */
    public final @Nullable SharedShadows getSharedShadows() {
        return sharedShadows;
    }

    final void setSharedShadows(@Nullable SharedShadows sharedShadows) {
        this.sharedShadows = sharedShadows;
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

    /** How many there are at the moment. */
    public static int getCount() {
        return count;
    }

    /**
     * How much of its shadows the light casts: below 1 for the furthest lights when there are more than may cast
     * shadows, and 0 past that number, see {@link LightLimit}. Its light is never less for it.
     */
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

    @Override
    public void close() {
        count--;
        BlockLightRenderer.release(this);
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

    /** Whether {@link #updateLimitFade} was called for that frame. */
    public final boolean isVisibleIn(long frame) {
        return lastVisible == frame;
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
            // one that only casts goes by the side of the block it is on: a ceiling has others on the roof above
            BlockPos inAir = castsOnly ? BlockPos.containing(x, y, z) : pos;
            air = new LampAir(inAir.getX(), inAir.getY(), inAir.getZ(), x, y, z);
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

    /**
     * Whether it is known which sections its light gets to. That still holds well enough when a block has changed and it is
     * {@link #collectDirty}: a lamp that had to wait for its turn without light would blink.
     */
    public boolean isCollected() {
        return numCollects > 0;
    }

    public boolean isCulled(Viewport viewport) {
        for (RenderSection section : allSections) {
            if (Lighting.isVisible(section, viewport)) {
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
        var sectionManager = Lighting.getSectionManager();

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

                    var section = ((RenderRegionAccessor) region).lightwork$sections()[LocalSectionIndex.pack(chunkX, chunkY, chunkZ)];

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
                    if (((SpriteContentsExt) sprite.contents()).lightwork$isMeaningfullyAnimated()) {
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

        var transmissionAtlas = Lighting.getTransmissionAtlas();
        var transmissionSprites = new ArrayList<TextureAtlasSprite>(textures.size());

        for (TextureAtlasSprite sprite : textures.keySet()) {
            transmissionSprites.add(transmissionAtlas.getSprite(sprite.contents().name()));
        }

        animatedTextures = transmissionSprites;
    }

    /** The part of its light in this frame that rays have the shadows of. */
    public final Vector3f tracedColor(LightFrame frame) {
        return color(frame, tracedShare == null ? 0f : tracedShare);
    }

    /** Colour for this frame, flickering lights change it a little over time. */
    public Vector3f color(LightFrame frame, float share) {
        return color(info, frame, share, flickerSeed());
    }

    /** The same for what is no light of its own. Those with another {@code seed} flicker at other times. */
    public static Vector3f color(BlockLightType.Raytraced.Info info, LightFrame frame, float share, int seed) {
        float brightness = LightingSettings.raytracedLightBrightness * share;

        if (info.flicker() > 0f) {
            float time = (frame.gameTime % 24000L + frame.partialTick) / 20f * 4f;
            float step = (float) Math.floor(time);
            float noise = Mth.lerp(time - step, noise(seed, (int) step), noise(seed, (int) step + 1));
            brightness *= 1 + info.flicker() * LightingSettings.flickerStrength * (noise * 2 - 1);
        }

        return info.color().mul(brightness, new Vector3f());
    }

    public static float specularStrength() {
        return LightingSettings.specularEnabled ? LightingSettings.specularStrength : 0f;
    }

    /** Lights with another one flicker at other times. */
    protected int flickerSeed() {
        return pos.hashCode();
    }

    private static float noise(int seed, int step) {
        int hash = Mth.murmurHash3Mixer(seed + step * -0x61c88647);
        return (hash >>> 8) / (float) (1 << 24);
    }
}
