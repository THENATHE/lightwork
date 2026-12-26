package com.thenathe.litelights.render.shadow;

import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.renderpearl.api.GpuFormat;
import com.mojang.renderpearl.api.textures.GpuTexture;
import com.mojang.renderpearl.api.textures.GpuTextureView;
import com.thenathe.litelights.api.SunGlide;
import com.thenathe.litelights.render.frame.CelestialLight;
import it.unimi.dsi.fastutil.longs.LongArrayList;
import net.minecraft.core.SectionPos;
import org.joml.Matrix4f;
import org.joml.Vector3d;
import org.joml.Vector3f;
import org.joml.Vector3fc;
import org.jspecify.annotations.Nullable;

/**
 * The cached sun (or moon) shadow map: two depth textures, the one shaders read (front) and the one
 * a redraw goes into (back).
 *
 * <p>A redraw is spread over at least {@link #MIN_REDRAW_FRAMES} frames, and over more when there
 * are many casters (about {@link #SECTIONS_PER_FRAME} sections a frame, at most
 * {@link #MAX_REDRAW_FRAMES} frames), so no single frame pays for the whole map. When it is done the two swap, and for a quarter of a
 * second shaders blend the old map into the new one ({@link #fadeWeight}); after that only one map
 * is read again.
 *
 * <p>In Realtime the map never falls behind the light. The two textures are then for two places of the light with the
 * real one in between, and shadows are blended from one to the other as it moves ({@link #placeForGlide}). With
 * Gliding shadows off there is only one texture, which is drawn in every frame in which the light moved
 * ({@link #placeForFrame}).
 */
public final class SunShadowMap implements AutoCloseable {
    private static final int MIN_REDRAW_FRAMES = 3;
    private static final int MAX_REDRAW_FRAMES = 10;
    private static final int SECTIONS_PER_FRAME = 700;
    private static final long FADE_NANOS = 250_000_000L;
    /** The edge of what is 40 blocks away moves by about a texel in this, and the sun takes two thirds of a second for it. */
    private static final float GLIDE_STEP_DEGREES = 0.2f;
    /** Longer than the pause between two draws for casters that change far away, or many a map for later would be drawn for nothing. */
    private static final long LOOK_AHEAD_NANOS = 300_000_000L;
    /** How far casters can sit above or below the map's centre along the light, in blocks. */
    private static final float DEPTH_RADIUS_EXTRA = 448.0f;
    /** A section's farthest point from its centre is about 13.9 blocks. */
    private static final double SECTION_RADIUS = 14.0;

    private final LongArrayList batch = new LongArrayList();
    private final int size;
    private final int shadowDistance;
    private GpuTexture front;
    private GpuTextureView frontView;
    private GpuTexture back;
    private GpuTextureView backView;

    private final LightSpace frontSpace = new LightSpace();
    private final LightSpace previousSpace = new LightSpace();
    private final LightSpace drawingSpace = new LightSpace();
    private boolean hasFront;
    private boolean hasPrevious;
    private long fadeStartNanos;
    private boolean smoothFade;
    /** The redraw under way was started in a hurry: drawn in one frame and swapped in without a fade. */
    private boolean hurriedRedraw;

    /** Sections still to be drawn into the back map, and how many frames the redraw has left. */
    private final LongArrayList drawQueue = new LongArrayList();
    private int drawFramesLeft;
    private int redrawFrames;
    private int drawPosition;

    /** Where the texels lie if this map keeps pace with the light, or null if it is kept for a while. */
    private final @Nullable SteadyTexels steadyTexels;

    /** For which two places of the light the two textures are, or null if they aren't used that way. */
    private final @Nullable SunGlide glide;
    private final LightSpace[] halfSpaces = {new LightSpace(), new LightSpace()};
    private GpuTexture @Nullable [] halfTextures;
    private GpuTextureView @Nullable [] halfViews;
    private int drawingHalf;
    private float frontShare = 1.0f;
    private long outdatedNanos;
    private final Vector3f drawingLight = new Vector3f();

    private final SectionsInView sectionsInView = new SectionsInView();
    /** The view that the map was drawn for, and whether casters that it can't show shadows of are in it. */
    private final Matrix4f drawnView = new Matrix4f();
    private final Vector3d drawnCamera = new Vector3d();
    private boolean isWhole;

    /**
     * @param keepsPace whether the map is always of where the light is, instead of being drawn now and then
     * @param glides    whether that is done with two of them, see {@link #placeForGlide}
     */
    public SunShadowMap(int size, int shadowDistance, boolean keepsPace, boolean glides) {
        this.size = size;
        this.shadowDistance = shadowDistance;
        steadyTexels = keepsPace ? new SteadyTexels() : null;
        glide = keepsPace && glides ? new SunGlide(GLIDE_STEP_DEGREES) : null;
        var device = RenderSystem.getDevice();
        int usage = GpuTexture.USAGE_TEXTURE_BINDING | GpuTexture.USAGE_RENDER_ATTACHMENT | GpuTexture.USAGE_COPY_DST;
        front = device.createTexture("LiteLights sun shadow A", usage, GpuFormat.D32_FLOAT, size, size, 1, 1);
        frontView = device.createTextureView(front);
        if (keepsPace && !glides) {
            back = front;
            backView = frontView;
            return;
        }
        try {
            back = device.createTexture("LiteLights sun shadow B", usage, GpuFormat.D32_FLOAT, size, size, 1, 1);
        } catch (RuntimeException error) {
            // Out of video memory for the second texture: free the first, so a smaller tier can try.
            frontView.close();
            front.close();
            throw error;
        }
        backView = device.createTextureView(back);
        halfTextures = new GpuTexture[] {front, back};
        halfViews = new GpuTextureView[] {frontView, backView};
    }

    public int size() {
        return size;
    }

    public boolean keepsPace() {
        return steadyTexels != null;
    }

    public boolean glides() {
        return glide != null;
    }

    /** The video memory of its textures. */
    public long bytes() {
        return (front == back ? 1L : 2L) * size * size * Float.BYTES;
    }

    public int shadowDistance() {
        return shadowDistance;
    }

    public double coverageRadius() {
        return ShadowRedrawRules.coverageRadius(shadowDistance);
    }

    public double blocksPerTexel() {
        return coverageRadius() * 2.0 / size;
    }

    public boolean isDrawing() {
        return drawFramesLeft > 0;
    }

    public boolean hasMap() {
        return hasFront;
    }

    /** The light direction the front map was drawn with, or null before the first draw. */
    public @Nullable Vector3fc drawnLightDirection() {
        return hasFront ? frontSpace.lightDirection() : null;
    }

    public Vector3d frontAnchor() {
        return frontSpace.anchor();
    }

    public LightSpace frontSpace() {
        return frontSpace;
    }

    public LightSpace previousSpace() {
        return previousSpace;
    }

    public LightSpace drawingSpace() {
        return drawingSpace;
    }

    public @Nullable GpuTextureView frontView() {
        return hasFront ? frontView : null;
    }

    public @Nullable GpuTextureView previousView() {
        return isFading() ? backView : null;
    }

    public GpuTextureView drawTarget() {
        return glide != null ? halfViews[drawingHalf] : backView;
    }

    /** QA: the texture shaders read, for reading the map back. */
    public GpuTexture frontTexture() {
        return front;
    }

    /** QA: frames the last redraw was spread over, and how many sections it drew. */
    public int lastRedrawFrames() {
        return redrawFrames;
    }

    /** QA: every redraw is drawn in one frame while set, to tell a redraw spread over frames from one that isn't. */
    public static volatile boolean oneFrameForQa;

    /** QA: a map that is drawn in every frame always holds all casters while set, not only what the view needs. */
    public static volatile boolean wholeForQa;

    /** Ends a fade at once: the front map alone is read from now on. */
    public void endFade() {
        smoothFade = false;
    }

    /** Whether the front map is still being blended in from the previous one. */
    public boolean isFading() {
        return frontShare < 1.0f || hasPrevious && smoothFade && System.nanoTime() - fadeStartNanos < FADE_NANOS;
    }

    /** Weight of the front map while fading: 0 right after the swap, 1 once the fade is over. */
    public float fadeWeight() {
        if (glide != null) {
            return frontShare;
        }
        if (!isFading()) {
            return 1.0f;
        }
        float t = (System.nanoTime() - fadeStartNanos) / (float) FADE_NANOS;
        return Math.clamp(t, 0.0f, 1.0f);
    }

    /**
     * Starts a redraw centred on the camera with the current light. Picks the sections whose
     * casters can land inside the map: the shadow pass culls its own sections and never asks
     * Sodium or vanilla which sections are visible. A hurried redraw (the time of day jumped or
     * races) is drawn in one frame and swapped in without a fade, so the shadows snap to the sun;
     * starting one while another is under way starts over with the new light.
     */
    public void beginRedraw(Vector3f light, Vector3d camera, ShadowCasterStore store, boolean zeroToOneDepth, boolean hurried) {
        double radius = coverageRadius();
        drawingSpace.set(light, camera, radius, size, (float) radius + DEPTH_RADIUS_EXTRA, zeroToOneDepth);
        drawQueue.clear();
        double reach = radius + SECTION_RADIUS;
        // Group by group, so that the sections one draw call can take follow each other in every frame's share.
        for (CasterGroups.Group group : store.groups().all()) {
            for (ShadowCasterStore.SectionCasters casters : group.sections) {
                long key = casters.sectionKey();
                double x = SectionPos.sectionToBlockCoord(SectionPos.x(key)) + 8.0;
                double y = SectionPos.sectionToBlockCoord(SectionPos.y(key)) + 8.0;
                double z = SectionPos.sectionToBlockCoord(SectionPos.z(key)) + 8.0;
                if (Math.abs(drawingSpace.lightRight(x, y, z)) <= reach && Math.abs(drawingSpace.lightUp(x, y, z)) <= reach) {
                    drawQueue.add(key);
                }
            }
        }
        drawPosition = 0;
        redrawFrames = hurried || oneFrameForQa ? 1
            : Math.clamp((drawQueue.size() + SECTIONS_PER_FRAME - 1) / SECTIONS_PER_FRAME, MIN_REDRAW_FRAMES, MAX_REDRAW_FRAMES);
        drawFramesLeft = redrawFrames;
        hurriedRedraw = hurried;
        // The old map is what is drawn over now.
    }

    /**
     * Places a map that is drawn in every frame, for a light that has moved or casters that have changed.
     *
     * @param onlyInView leave out what can't cast a shadow into this view. That does as long as the map is drawn
     *                   again in the next frame, and otherwise {@link #lacksCasters} says when it has to be
     */
    public void placeForFrame(Vector3f light, Vector3d camera, Matrix4f viewProjection, boolean zeroToOneDepth, boolean onlyInView) {
        double radius = coverageRadius();
        float depthRadius = (float) radius + DEPTH_RADIUS_EXTRA;
        drawingSpace.set(light, camera, radius, size, depthRadius, zeroToOneDepth, steadyTexels);
        drawnView.set(viewProjection);
        drawnCamera.set(camera);
        isWhole = !onlyInView;
        if (onlyInView) {
            sectionsInView.look(viewProjection, camera, light, 2.0 * depthRadius);
        }
        redrawFrames = 1;
    }

    /**
     * Places the next map for a light that shadows glide along with, if one is due: at most one in a frame, and while the
     * light moves at its usual speed one every two thirds of a second. All casters are in it, as it is in use for a while.
     *
     * @param angle      where the light is, in radians along its way, see {@link CelestialLight#directionFromAngle}
     * @param isOutdated whether casters changed or the camera left the area
     * @param hasChanges whether casters changed at all, also if the map isn't drawn again for them just yet
     * @return whether it has to be drawn
     */
    public boolean placeForGlide(float angle, Vector3d camera, boolean isOutdated, boolean hasChanges, boolean zeroToOneDepth, long now) {
        if (isOutdated) {
            glide.forget();
            outdatedNanos = now;
        }
        int half = SunGlide.NONE;
        if (glide.isTurning(angle, now)) {
            // While chunks load both maps are outdated within a quarter of a second, so the one for later waits. It would also
            // have casters in it that the other one lacks.
            half = glide.follow(angle, !hasChanges && now - outdatedNanos > LOOK_AHEAD_NANOS);
        } else if (glide.rest(angle)) {
            half = SunGlide.LEFT;
        }
        if (half == SunGlide.NONE) {
            return false;
        }
        drawingHalf = half;
        CelestialLight.directionFromAngle(glide.angleOf(half), drawingLight);
        double radius = coverageRadius();
        drawingSpace.set(drawingLight, camera, radius, size, (float) radius + DEPTH_RADIUS_EXTRA, zeroToOneDepth, steadyTexels);
        isWhole = true;
        redrawFrames = 1;
        return true;
    }

    /** The map that was placed is drawn. */
    public void finishHalf() {
        halfSpaces[drawingHalf].copyFrom(drawingSpace);
        hasFront = true;
    }

    /** Settles how the two are blended in this frame. The one that is closer to the light is in front, for what only reads that one. */
    public void blendHalves(float angle) {
        float rightShare = glide.rightShare(angle);
        int inFront = rightShare > 0.5f ? SunGlide.RIGHT : SunGlide.LEFT;
        frontShare = inFront == SunGlide.RIGHT ? rightShare : 1.0f - rightShare;
        front = halfTextures[inFront];
        frontView = halfViews[inFront];
        back = halfTextures[1 - inFront];
        backView = halfViews[1 - inFront];
        frontSpace.copyFrom(halfSpaces[inFront]);
        previousSpace.copyFrom(halfSpaces[1 - inFront]);
    }

    /** Whether something with this section's casters belongs in the map as it was placed for this frame. */
    boolean holds(double middleX, double middleY, double middleZ) {
        double reach = coverageRadius() + SECTION_RADIUS;
        return Math.abs(drawingSpace.lightRight(middleX, middleY, middleZ)) <= reach
            && Math.abs(drawingSpace.lightUp(middleX, middleY, middleZ)) <= reach
            && (isWhole || sectionsInView.seesShadowOf(middleX, middleY, middleZ));
    }

    /** Whether this view could show shadows of casters that were left out when the map was drawn. */
    public boolean lacksCasters(Vector3d camera, Matrix4f viewProjection) {
        return !isWhole && !(drawnCamera.equals(camera) && drawnView.equals(viewProjection));
    }

    /** The map is drawn, and is what shaders read from now on. */
    public void finishFrame() {
        frontSpace.copyFrom(drawingSpace);
        hasFront = true;
    }

    /** The sections to draw this frame; empty once the redraw is complete. The list is reused next frame. */
    public LongArrayList takeThisFramesSections() {
        batch.clear();
        if (drawFramesLeft <= 0) {
            return batch;
        }
        int remaining = drawQueue.size() - drawPosition;
        int count = (remaining + drawFramesLeft - 1) / drawFramesLeft;
        for (int i = 0; i < count; i++) {
            batch.add(drawQueue.getLong(drawPosition + i));
        }
        drawPosition += count;
        drawFramesLeft--;
        return batch;
    }

    /** Whether this frame's batch is the first of the redraw, so the back map must be cleared. */
    public boolean isFirstRedrawFrame() {
        return drawFramesLeft == redrawFrames;
    }

    /** Ends the redraw: the back map becomes the front one and the old front fades out. */
    public void finishRedraw(boolean smooth) {
        previousSpace.copyFrom(frontSpace);
        hasPrevious = hasFront;
        frontSpace.copyFrom(drawingSpace);
        hasFront = true;

        GpuTexture texture = front;
        GpuTextureView view = frontView;
        front = back;
        frontView = backView;
        back = texture;
        backView = view;

        smoothFade = smooth && !hurriedRedraw;
        fadeStartNanos = System.nanoTime();
        drawQueue.clear();
    }

    @Override
    public void close() {
        frontView.close();
        front.close();
        if (back != front) {
            backView.close();
            back.close();
        }
    }
}
