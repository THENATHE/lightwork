package com.thenathe.vibrancyvulkanized.dynamic;

import com.mojang.blaze3d.pipeline.RenderPipeline;
import com.mojang.blaze3d.vertex.VertexFormat;
import com.thenathe.vibrancyvulkanized.render.EntityBatch;
import com.thenathe.vibrancyvulkanized.render.EntityGeometry;
import com.thenathe.vibrancyvulkanized.render.LightFrame;
import com.thenathe.vibrancyvulkanized.render.LightLimit;
import com.thenathe.vibrancyvulkanized.render.LightPipelines;
import com.thenathe.vibrancyvulkanized.render.LightShadowProvider;
import com.thenathe.vibrancyvulkanized.render.PushConstants;
import it.unimi.dsi.fastutil.ints.IntOpenHashSet;
import it.unimi.dsi.fastutil.ints.IntSet;
import net.caffeinemc.mods.sodium.client.render.chunk.region.RenderRegion;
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
import net.typho.vibrancy.BlockLightType;
import net.typho.vibrancy.storage.RaytracedLight;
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
    /** What glows beside it and has no light of its own for that reason. */
    final IntSet neighbors = new IntOpenHashSet();
    private final boolean isOwn;
    /** Which one it is in the list of {@link OwnLights}. */
    int number;
    private final Sight entitySight = new Sight();
    private final Sight blockSight = new Sight();
    private final Sight cameraSight = new Sight();
    private float strength;
    private int framesBehind;
    private double collectedX;
    private double collectedY;
    private double collectedZ;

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

    /** What it gives the place it is at in this frame, in levels. */
    float shownLevel() {
        return glow.luminance() * strength * getLimitFade();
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
    float goingAround() {
        Vec3 camera = Minecraft.getInstance().gameRenderer.mainCamera().position();
        return cameraSight.to(0L, camera, partialTick(), to -> isClear(Minecraft.getInstance().level, to, null));
    }

    void tickSight(Level level) {
        cameraSight.tick(to -> isClear(level, to, null));
        entitySight.tick(to -> isClear(level, to, null));
        blockSight.tick(to -> isClear(level, to, BlockPos.containing(to)));
    }

    private static float partialTick() {
        return Minecraft.getInstance().getDeltaTracker().getGameTimeDeltaPartialTick(true);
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
    }

    @Override
    public float margin() {
        return MARGIN;
    }

    @Override
    protected boolean staysInPlace() {
        return false;
    }

    /** The game's light around a lamp also gets to faces that are turned away from it. */
    @Override
    protected boolean drawsEveryFace() {
        return true;
    }

    @Override
    protected boolean drawsTranslucent() {
        return isOwn;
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

    @Override
    protected PushConstants terrainConstants(RenderRegion region, LightFrame frame, int flags, float share) {
        if (isOwn) {
            return super.terrainConstants(region, frame, flags, share).vec4(number, share, goingAround(), 0.0F);
        }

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

    @Override
    protected PushConstants entityConstants(LightFrame frame, int flags, float share, float layers) {
        if (isOwn) {
            return super.entityConstants(frame, flags, share, layers);
        }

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
                .vec4((float) (glow.x() - x), (float) (glow.y() - y), (float) (glow.z() - z), glow.luminance() + goingAround() * 0.5F)
                .vec4(regionAge, regionId, row, shadowPlaces())
                .vec4(
                        (float) (floor.cornerX - x),
                        (float) (floor.cornerY - y),
                        (float) (floor.cornerZ - z),
                        strength * getLimitFade() * share
                );
    }

    @Override
    protected RenderPipeline entityPipeline(LightShadowProvider shadows, VertexFormat format, boolean translucent) {
        return isOwn ? super.entityPipeline(shadows, format, translucent) : LightPipelines.dynamicLight(shadows, format);
    }

    @Override
    protected boolean canDraw(EntityBatch batch) {
        return isOwn || batch.hasLightLevel();
    }
}
