package com.thenathe.lightwork.lighting.dynamic;

import com.mojang.blaze3d.vertex.VertexFormat;
import com.mojang.renderpearl.api.commands.RenderPass;
import com.thenathe.lightwork.lighting.BlockLightType;
import com.thenathe.lightwork.lighting.Lighting;
import com.thenathe.lightwork.lighting.ext.RenderRegionExt;
import com.thenathe.lightwork.lighting.render.BlockLightRenderer;
import com.thenathe.lightwork.lighting.render.DrawList;
import com.thenathe.lightwork.lighting.render.EntityBatch;
import com.thenathe.lightwork.lighting.render.EntityGeometry;
import com.thenathe.lightwork.lighting.render.EntityShadowMaps;
import com.thenathe.lightwork.lighting.render.LightFrame;
import com.thenathe.lightwork.lighting.render.LightLimit;
import com.thenathe.lightwork.lighting.render.LightPipelines;
import com.thenathe.lightwork.lighting.render.LightShadowProvider;
import com.thenathe.lightwork.lighting.render.PushConstants;
import com.thenathe.lightwork.lighting.render.QuadDraws;
import com.thenathe.lightwork.lighting.render.ScissorRect;
import com.thenathe.lightwork.lighting.storage.RaytracedLight;
import it.unimi.dsi.fastutil.ints.IntOpenHashSet;
import it.unimi.dsi.fastutil.ints.IntSet;
import java.util.ArrayList;
import java.util.List;
import net.caffeinemc.mods.sodium.client.render.chunk.RenderSection;
import net.caffeinemc.mods.sodium.client.render.chunk.data.SectionRenderDataUnsafe;
import net.caffeinemc.mods.sodium.client.render.chunk.region.RenderRegion;
import net.caffeinemc.mods.sodium.client.render.chunk.terrain.TerrainRenderPass;
import net.minecraft.client.Minecraft;
import net.minecraft.core.BlockPos;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.phys.shapes.CollisionContext;
import org.joml.Vector3f;
import org.jspecify.annotations.Nullable;

/**
 * The light of something that moves. Either another mod adds it to the game's own, so that it is on screen already and nothing
 * is added here: drawing this takes the light away again where something is in its way, down to what the place has without it.
 * Or that mod draws none, and this is a lamp that moves, see {@link #isOwn}.
 */
public final class DynamicLight extends RaytracedLight {
    /** The hand with a torch is not where the light is brightest, which is at the eyes. */
    private static final float MOST_OFFSET = 1.0F;
    private static final BlockLightType.Raytraced.Info INFO =
            new BlockLightType.Raytraced.Info(new Vector3f(1.0F), Glow.REACH + MOST_OFFSET, new Vector3f(), 0.0F);
    /** How far it can move, in blocks, before its surroundings are collected again. */
    private static final float MARGIN = 1.0F;
    /** Less than this can't be seen, even where a shadow is much larger than what casts it. */
    private static final double LEAST_MOVEMENT = 0.002;
    /** Added to the level that the shader of another mod's light gets, which is 15 at most. */
    private static final float HIDES_CARRIER = 16.0F;

    final int entityId;
    /** Its place in the texture with everyone's {@link LightFloor}. */
    final int row;
    final LightFloor floor = new LightFloor();
    boolean hasFloor;
    boolean isFloorNew;
    int ticksSinceFloor;

    /** Where it is in this frame. Shadows can be a frame or two behind if many of them move. */
    private Glow glow;
    private final IntSet hiddenEntities = new IntOpenHashSet();
    /** Whether whoever carries it casts no shadow from it: a mob that glows itself, or the player with a torch. */
    private boolean hidesCarrier;
    /** What glows beside it and has no light of its own for that reason. */
    final IntSet neighbors = new IntOpenHashSet();
    private final boolean isOwn;
    private final Sight entitySight = new Sight();
    private final Sight blockSight = new Sight();
    private final Sight cameraSight = new Sight();
    private float strength;
    private int framesBehind;
    private double collectedX;
    private double collectedY;
    private double collectedZ;
    private final List<RegionDraws> draws = new ArrayList<>();

    private record RegionDraws(RenderRegion region, int version, @Nullable DrawList solid) {
    }

    /** The light of another mod. */
    DynamicLight(int entityId, int row, Glow glow) {
        this(entityId, row, glow, INFO, false);
    }

    /** One that is drawn here, and looks like {@code info}. */
    DynamicLight(int entityId, int row, Glow glow, BlockLightType.Raytraced.Info info) {
        this(entityId, row, glow, info, true);
    }

    private DynamicLight(int entityId, int row, Glow glow, BlockLightType.Raytraced.Info info, boolean isOwn) {
        super(BlockPos.ZERO, Blocks.AIR.defaultBlockState(), info);
        this.entityId = entityId;
        this.isOwn = isOwn;
        this.row = row;
        this.glow = glow;
        moveTo(glow.fromX(), glow.fromY(), glow.fromZ());
    }

    /** Whether it is drawn like a lamp, instead of only taking away from what another mod draws. */
    public boolean isOwn() {
        return isOwn;
    }

    /** For one that takes the place of another, so that it doesn't fade in again. */
    void startAt(DynamicLight before) {
        strength = before.strength;
    }

    /** Which part of what the rays of moving lamps find is its own. No other light has the same one. */
    public int slot() {
        return row;
    }

    /** How much of it is there, from 0 to 1, while it comes or goes. */
    float strength() {
        return strength;
    }

    /** What it gives the place it is at in this frame, in levels. */
    float shownLevel() {
        return glow.luminance() * strength;
    }

    /** How bright it makes a place that nothing keeps it from. */
    float shownLevelAt(Vec3 place) {
        double distance = Math.sqrt(place.distanceToSqr(glow.fromX(), glow.fromY(), glow.fromZ()));
        return Math.max(shownLevel() - (float) distance * Glow.FALLOFF, 0.0F);
    }

    /** Whether it gets to an entity, from 0 to 1. */
    float sightOf(Entity entity, Vec3 place) {
        return entitySight.to(entity.getId(), place, partialTick(), to -> isClear(entity.level(), to, null));
    }

    float sightOf(Level level, BlockPos pos, Vec3 place) {
        return blockSight.to(pos.asLong(), place, partialTick(), to -> isClear(level, to, pos));
    }

    /**
     * How much of what it gives places in its shadow is there, from 0 to 1. That of a lamp in the world goes around things but
     * not through walls. There is nothing to tell the two apart by here, so it takes a light that is in sight.
     */
    public float goingAround() {
        Vec3 camera = Minecraft.getInstance().gameRenderer.mainCamera().position();
        return cameraSight.to(0L, camera, partialTick(), to -> isOpen(Minecraft.getInstance().level, to));
    }

    void tickSight(Level level) {
        cameraSight.tick(to -> isOpen(level, to));
        entitySight.tick(to -> isClear(level, to, null));
        blockSight.tick(to -> isClear(level, to, BlockPos.containing(to)));
    }

    private static float partialTick() {
        return Minecraft.getInstance().getDeltaTracker().getGameTimeDeltaPartialTick(true);
    }

    private boolean isOpen(Level level, Vec3 to) {
        return LampWalls.isOpen(new Vec3(glow.fromX(), glow.fromY(), glow.fromZ()), to, new DynamicLights.LevelBlocks(level)::isSolid);
    }

    /** {@code target} isn't in its own way. */
    private boolean isClear(Level level, Vec3 to, @Nullable BlockPos target) {
        Vec3 from = new Vec3(glow.fromX(), glow.fromY(), glow.fromZ());
        BlockHitResult hit = level.clip(new ClipContext(from, to, ClipContext.Block.VISUAL, ClipContext.Fluid.NONE, CollisionContext.empty()));
        return hit.getType() == HitResult.Type.MISS || hit.getBlockPos().equals(target);
    }

    Glow glow() {
        return glow;
    }

    public double glowX() {
        return glow.x();
    }

    public double glowY() {
        return glow.y();
    }

    public double glowZ() {
        return glow.z();
    }

    public int luminance() {
        return glow.luminance();
    }

    /** How much light it gives a place where nothing is in its way. */
    public float levelAt(double x, double y, double z) {
        return glow.levelAt(x, y, z);
    }

    /** {@code hiddenEntity} casts no shadow from it. */
    void follow(Glow glow, int hiddenEntity) {
        this.glow = glow;
        hiddenEntities.clear();
        hiddenEntities.addAll(neighbors);
        hidesCarrier = hiddenEntity != EntityGeometry.NO_ENTITY;

        if (hiddenEntity != EntityGeometry.NO_ENTITY) {
            hiddenEntities.add(hiddenEntity);
        }
    }

    /** Fades in as it is chosen and out when others are. Returns false once nothing is left of it. */
    boolean fade(boolean isChosen, float seconds) {
        strength = LightLimit.approach(strength, isChosen ? 1.0F : 0.0F, seconds);
        return isChosen || strength > 0.0F;
    }

    boolean isBehind() {
        return distanceBehind() > LEAST_MOVEMENT;
    }

    /** Greater the longer it has waited, and the closer it is. */
    double urgency() {
        framesBehind++;
        return framesBehind * 4 - Math.sqrt(distanceSquared);
    }

    /** Brings the shadows to where the light is. The shadow map has to be drawn again in the same frame. */
    void catchUp() {
        framesBehind = 0;
        moveTo(glow.fromX(), glow.fromY(), glow.fromZ());

        if (Math.max(Math.abs(x - collectedX), Math.max(Math.abs(y - collectedY), Math.abs(z - collectedZ))) > MARGIN) {
            collect();
        }
    }

    /** How far its shadows are from where they should come from, in blocks. */
    public double distanceBehind() {
        return Math.max(Math.abs(glow.fromX() - x), Math.max(Math.abs(glow.fromY() - y), Math.abs(glow.fromZ() - z)));
    }

    @Override
    public void collect() {
        super.collect();
        collectedX = x;
        collectedY = y;
        collectedZ = z;
        closeDraws();
    }

    @Override
    public void close() {
        super.close();
        closeDraws();
    }

    @Override
    public float margin() {
        return MARGIN;
    }

    @Override
    protected boolean staysInPlace() {
        return false;
    }

    /** It keeps its rhythm while it moves. */
    @Override
    protected int flickerSeed() {
        return entityId;
    }

    @Override
    public Vector3f color(LightFrame frame, float share) {
        return isOwn ? super.color(frame, share * strength) : super.color(frame, share);
    }

    @Override
    public IntSet hiddenEntities() {
        return hiddenEntities;
    }

    /** Whether there is anything to draw. Without a floor nobody knows how dark the shadows of another mod's light are. */
    public boolean isShown() {
        return (isOwn || hasFloor) && strength > 0.0F;
    }

    /**
     * For the light of another mod, whose shadows are drawn one light at a time. Draw lists point into Sodium's buffers, so they
     * are rebuilt whenever something in those moved. The game's light around a lamp also gets to faces that are turned away from it.
     */
    public void prepareDraws() {
        if (areDrawsCurrent()) {
            return;
        }

        closeDraws();
        getSections().forEach((region, sections) ->
                draws.add(new RegionDraws(region, ((RenderRegionExt) region).lightwork$getGeometryVersion(), collectDraws(region, sections))));
    }

    private void closeDraws() {
        for (RegionDraws inRegion : draws) {
            if (inRegion.solid != null) {
                inRegion.solid.close();
            }
        }

        draws.clear();
    }

    private boolean areDrawsCurrent() {
        if (draws.size() != getSections().size()) {
            return false;
        }

        for (RegionDraws inRegion : draws) {
            if (inRegion.version != ((RenderRegionExt) inRegion.region).lightwork$getGeometryVersion()) {
                return false;
            }
        }

        return true;
    }

    private static @Nullable DrawList collectDraws(RenderRegion region, List<RenderSection> sections) {
        for (TerrainRenderPass pass : Lighting.solidPasses) {
            var storage = region.getStorage(pass);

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

    /** {@code share} is how much of its shadows to draw, the rest comes from drawing it with another provider. */
    public void shadeTerrain(RenderPass pass, LightFrame frame, LightShadowProvider shadows, float share) {
        if (!setScissor(pass, frame)) {
            return;
        }

        int flags = BlockLightRenderer.bindShadows(pass, this, shadows);

        for (RegionDraws inRegion : draws) {
            RenderRegion region = inRegion.region;
            var resources = region.getResources();

            if (inRegion.solid == null || resources == null) {
                continue;
            }

            PushConstants constants = terrainConstants(region, frame, flags, share);
            shadows.writeShadowData(constants, this);
            constants.push(pass);
            BlockLightRenderer.bindGeometry(pass, resources.getGeometryBuffer());
            inRegion.solid.draw(pass);
        }
    }

    /** What the shader needs to know for a region, without the data of the shadow provider. */
    private PushConstants terrainConstants(RenderRegion region, LightFrame frame, int flags, float share) {
        PushConstants constants = PushConstants.begin()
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
                );
        return writeGlow(constants, frame.ageOf(region), region.getId(), share);
    }

    /** The same for entities, whose vertices are relative to the camera. {@code layers} is that of the {@link EntityBatch}. */
    private PushConstants entityConstants(LightFrame frame, int flags, float share, float layers) {
        PushConstants constants = PushConstants.begin()
                .vec4(0.0F, 0.0F, 0.0F, info.radius())
                .vec4(
                        (float) (x - frame.camera.x),
                        (float) (y - frame.camera.y),
                        (float) (z - frame.camera.z),
                        flags
                );
        return writeGlow(constants, 0.0F, layers, share);
    }

    /** Everything in here is relative to where its shadows come from. Entities have their layers in place of the region's id. */
    private PushConstants writeGlow(PushConstants constants, float regionAge, float regionId, float share) {
        return constants
                .vec4((float) (glow.x() - x), (float) (glow.y() - y), (float) (glow.z() - z), glow.luminance() + (hidesCarrier ? HIDES_CARRIER : 0.0F) + goingAround() * 0.5F)
                .vec4(regionAge, regionId, row, shadowPlaces())
                .vec4(
                        (float) (floor.cornerX - x),
                        (float) (floor.cornerY - y),
                        (float) (floor.cornerZ - z),
                        strength * getLimitFade() * share
                );
    }

    /** Where the shadows of entities are, and those of translucent blocks above that. The flags have the place of all others. */
    private int shadowPlaces() {
        EntityShadowMaps.Row entityShadows = getEntityShadows();
        return (entityShadows == null ? 0 : entityShadows.index()) | BlockLightRenderer.getShadowMaps().tintPlace(this) << 8;
    }

    /**
     * What a ray through the block grid has to know of it: 1 for a light that something carries, 2 where whoever carries it
     * casts no shadow from it.
     */
    public int carried() {
        return hidesCarrier ? 2 : 1;
    }

    /** The same as {@link #shadeTerrain} for solid entities. */
    public void shadeEntities(RenderPass pass, LightFrame frame, LightShadowProvider shadows, float share) {
        if (!isAnyLit() || !setScissor(pass, frame)) {
            return;
        }

        int flags = BlockLightRenderer.bindShadows(pass, this, shadows);
        VertexFormat format = null;
        boolean isUsable = false;

        for (EntityBatch batch : EntityGeometry.getBatches()) {
            if (batch.key.isTranslucent() || !batch.hasLightLevel()) {
                continue;
            }

            if (batch.key.format() != format) {
                format = batch.key.format();
                isUsable = EntityGeometry.usePipeline(pass, LightPipelines.dynamicLight(shadows, format));

                if (!isUsable && shadows != BlockLightRenderer.getShadowMaps()) {
                    // frees what the shader reads, so the rest has to come from the shadow map, which is drawn with next
                    BlockLightRenderer.giveUpRays();
                    return;
                }
            }

            if (isUsable && collectLit(batch)) {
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
    private boolean collectLit(EntityBatch batch) {
        for (int part = 0; part < batch.size(); part++) {
            if (isLit(batch.entry(part))) {
                batch.collect(part);
            }
        }

        return !QuadDraws.isEmpty();
    }

    private boolean isAnyLit() {
        for (EntityGeometry.Entry entity : EntityGeometry.getEntries()) {
            if (isLit(entity)) {
                return true;
            }
        }

        return false;
    }

    private boolean isLit(EntityGeometry.Entry entity) {
        return entity.isVisible && entity.hasDraws(false) && !isHidden(entity.entityId) && entity.isReachedBy(this);
    }
}
