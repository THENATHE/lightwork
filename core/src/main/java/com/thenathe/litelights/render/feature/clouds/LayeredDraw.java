package com.thenathe.litelights.render.feature.clouds;

import com.mojang.blaze3d.buffers.Std140Builder;
import com.mojang.blaze3d.buffers.Std140SizeCalculator;
import com.mojang.blaze3d.pipeline.RenderPipeline;
import com.mojang.blaze3d.pipeline.RenderTarget;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.renderpearl.api.GpuFormat;
import com.mojang.renderpearl.api.buffers.GpuBuffer;
import com.mojang.renderpearl.api.buffers.GpuBufferSlice;
import com.mojang.renderpearl.api.commands.RenderPass;
import com.mojang.renderpearl.api.pipeline.BindGroupLayout;
import com.mojang.renderpearl.api.pipeline.BlendFactor;
import com.mojang.renderpearl.api.pipeline.BlendFunction;
import com.mojang.renderpearl.api.pipeline.ColorTargetState;
import com.mojang.renderpearl.api.pipeline.CompareOp;
import com.mojang.renderpearl.api.pipeline.DepthStencilState;
import com.mojang.renderpearl.api.pipeline.PrimitiveTopology;
import com.mojang.renderpearl.api.pipeline.UniformType;
import com.mojang.renderpearl.api.textures.FilterMode;
import com.mojang.renderpearl.api.textures.GpuTexture;
import com.mojang.renderpearl.api.textures.GpuTextureView;
import com.thenathe.layeredclouds.LayeredBuild;
import com.thenathe.layeredclouds.LayeredFaces;
import com.thenathe.layeredclouds.LayeredLevels;
import com.thenathe.litelights.LiteLightsClient;
import com.thenathe.litelights.config.LiteLightsOptions;
import com.thenathe.litelights.render.LiteLightsRenderer;
import com.thenathe.litelights.render.pipeline.GuardedRenderPass;
import com.thenathe.litelights.render.pipeline.PassLayouts;
import com.thenathe.litelights.render.post.PostPipelines;
import it.unimi.dsi.fastutil.ints.IntList;
import java.nio.ByteBuffer;
import java.util.Optional;
import java.util.OptionalDouble;
import net.minecraft.client.renderer.BindGroupLayouts;
import net.minecraft.client.renderer.MappableRingBuffer;
import org.joml.Matrix4fc;
import org.joml.Vector3fc;
import org.jspecify.annotations.Nullable;
import org.lwjgl.system.MemoryStack;
import org.lwjgl.system.MemoryUtil;

/**
 * The Layered clouds on the GPU: the faces of the shown build and the next one in two texel
 * buffers (the next going up a slice a frame), the uniform, the shadow map, and the draw. While a
 * build made afresh fades in over the one it replaced, the second buffer holds the old one, drawn
 * fading out on the other pixels (Layered Clouds' LayeredFade), and nothing new goes up until it
 * has gone.
 *
 * <p>The clouds are drawn in two passes over the same faces with the same shader. The first writes
 * only depth, so each pixel keeps the nearest face of any cloud; the second blends the colour of
 * exactly that face over the picture. That is how vanilla's Fancy clouds look (one translucent
 * surface, the far side of a cloud never showing through its near side) without having to sort
 * every face, and boxes of different levels that overlap still show only their outer surface.
 * Back faces are always culled.
 *
 * <p>Round the camera a cloud is something to be in ({@link NearClouds}): faces close to the eye are left out of both passes
 * and drawn by a third, in which they give way to the depth of cloud behind them, and while the camera is in a cloud a last
 * full-screen draw lays the cloud between the eye and each pixel over the picture. Render thread only.
 */
final class LayeredDraw implements AutoCloseable {
    /** How much of a build goes up in one frame. */
    private static final int SLICE_BYTES = 1024 * 1024;
    private static final long SMALLEST_BUFFER_BYTES = 64L * 1024L;
    /** The land's colour times the shadow; alpha (bloom's mask) kept. */
    private static final BlendFunction MULTIPLY = new BlendFunction(BlendFactor.ZERO, BlendFactor.SRC_COLOR, BlendFactor.ZERO, BlendFactor.ONE);
    /** The deepest a cloud's shadow darkens the land, against its colour in full sun. */
    static final float DEEPEST_SHADE = 0.42f;
    /** Each level's opacity, from the low one up: the high thin levels are fainter. */
    private static final float[] OPACITY = {0.88f, 0.82f, 0.74f, 0.62f};

    static final BindGroupLayout LAYOUT = BindGroupLayout.builder()
        .withUniform("LayeredCloudInfo", UniformType.UNIFORM_BUFFER)
        .withUniform("LayeredCloudFaces", UniformType.TEXEL_BUFFER, GpuFormat.RG32_UINT)
        .build();
    private static final ColorTargetState NO_COLOUR = new ColorTargetState(Optional.empty(), ColorTargetState.WRITE_NONE);
    static final RenderPipeline DEPTH = pipeline("depth", NO_COLOUR, DepthStencilState.DEFAULT).build();
    // Only the face that the depth pass kept: reversed depth, so nearer is greater.
    private static final DepthStencilState KEPT_FACE = new DepthStencilState(CompareOp.GREATER_THAN_OR_EQUAL, false);
    private static final ColorTargetState OVER_THE_PICTURE = new ColorTargetState(Optional.of(BlendFunction.TRANSLUCENT), ColorTargetState.WRITE_COLOR);
    static final RenderPipeline COLOUR = pipeline("colour", OVER_THE_PICTURE, KEPT_FACE).build();
    /** The faces close to the eye, which those two leave out: first the depth of the ones with thick cloud behind them. */
    static final RenderPipeline NEAR_DEPTH = pipeline("near_depth", NO_COLOUR, DepthStencilState.DEFAULT).withShaderDefine("LITE_CLOUD_NEAR")
        .withShaderDefine("LITE_CLOUD_DEPTH").withBindGroupLayout(NearClouds.LAYOUT).build();
    static final RenderPipeline NEAR = pipeline("near", OVER_THE_PICTURE, KEPT_FACE).withShaderDefine("LITE_CLOUD_NEAR")
        .withBindGroupLayout(NearClouds.LAYOUT).build();
    /** The cloud that the camera is in. */
    static final RenderPipeline INSIDE = PostPipelines.fullScreen("layered_clouds_inside", LiteLightsClient.id("clouds/layered_inside"),
            PostPipelines.samplers("SceneDepth"), new ColorTargetState(Optional.of(BlendFunction.TRANSLUCENT), PostPipelines.WRITE_RGB), 0)
        .withBindGroupLayout(NearClouds.LAYOUT)
        .build();
    // Vanilla's fog block: where vanilla's fog stands in for LiteLights', the fogged share of a pixel takes no shadow.
    static final RenderPipeline SHADOWS = PostPipelines.fullScreen("layered_cloud_shadows", LiteLightsClient.id("clouds/layered_shadow"),
            PostPipelines.samplers("SceneDepth", "ShadowMap"),
            new ColorTargetState(Optional.of(MULTIPLY), PostPipelines.WRITE_RGB), 32)
        .withBindGroupLayout(BindGroupLayouts.FOG)
        .build();
    /** The shade for water and whatever else is drawn after the clouds (LiteCloudShadow). */
    static final RenderPipeline SHADE_MAP = PassLayouts.drawnInto(PostPipelines.fullScreen("layered_cloud_shade_map", LiteLightsClient.id("clouds/layered_shade_map"),
            PostPipelines.samplers("ShadowMap"), new ColorTargetState(Optional.empty(), PostPipelines.WRITE_RGBA), 32)
        .build(), GpuFormat.RGBA8_UNORM);
    /** The rain under Almanac's distant storms, over the picture after the clouds; alpha kept. */
    private static final BlendFunction OVER_KEEP_ALPHA = new BlendFunction(BlendFactor.ONE, BlendFactor.ONE_MINUS_SRC_ALPHA, BlendFactor.ZERO,
        BlendFactor.ONE);
    static final RenderPipeline RAIN = PostPipelines.fullScreen("layered_rain_curtains", LiteLightsClient.id("clouds/layered_rain"),
            BindGroupLayout.builder().withUniform("SceneDepth", UniformType.COMBINED_IMAGE_SAMPLER)
                .withUniform("LayeredRain", UniformType.UNIFORM_BUFFER).build(),
            new ColorTargetState(Optional.of(OVER_KEEP_ALPHA), PostPipelines.WRITE_RGB), 0)
        .build();
    private static final int RAIN_INFO_SIZE = 16 * (1 + RainCurtains.MOST * 2);
    private static final int INFO_SIZE = new Std140SizeCalculator().putVec4().putVec4().putVec4().putVec4().putVec4().putVec4().putVec4()
        .putVec4().get();

    private final MappableRingBuffer info = new MappableRingBuffer(() -> "LiteLights layered clouds info",
        GpuBuffer.USAGE_UNIFORM | GpuBuffer.USAGE_MAP_WRITE, INFO_SIZE);
    private final MappableRingBuffer leavingInfo = new MappableRingBuffer(() -> "LiteLights layered clouds info, leaving",
        GpuBuffer.USAGE_UNIFORM | GpuBuffer.USAGE_MAP_WRITE, INFO_SIZE);
    private final MappableRingBuffer rainInfo = new MappableRingBuffer(() -> "LiteLights layered rain curtains",
        GpuBuffer.USAGE_UNIFORM | GpuBuffer.USAGE_MAP_WRITE, RAIN_INFO_SIZE);
    private @Nullable GpuBuffer front;
    private @Nullable GpuBuffer back;
    private int frontFaces;
    /** How many faces the back buffer holds of the build being faded out, or 0 when it holds none. */
    private int leavingFaces;
    private @Nullable ByteBuffer staging;
    private @Nullable LayeredBuild pending;
    private int uploadedFaces;
    private final LayeredView frontView = new LayeredView();
    private final LayeredView leavingView = new LayeredView();
    private final LayeredView frontNearView = new LayeredView();
    private final LayeredView leavingNearView = new LayeredView();
    private final NearClouds near = new NearClouds();
    /** This frame's, from {@link #prepare} to {@link #drawClouds}. */
    private IntList frontRuns = IntList.of();
    private IntList leavingRuns = IntList.of();
    /** Of those, the ones that may have faces close to the eye. */
    private IntList frontNearRuns = IntList.of();
    private IntList leavingNearRuns = IntList.of();
    private boolean isInside;
    private @Nullable GpuBuffer indexBuffer;
    private @Nullable GpuTexture shadowTexture;
    private @Nullable GpuTextureView shadowView;
    private LayeredBuild.@Nullable ShadowMap shownShadow;
    private @Nullable GpuTexture shadeTexture;
    private @Nullable GpuTextureView shadeView;

    private static RenderPipeline.Builder pipeline(String name, ColorTargetState target, DepthStencilState depth) {
        return RenderPipeline.builder()
            .withLocation(LiteLightsClient.id("pipeline/layered_clouds_" + name))
            .withBindGroupLayout(BindGroupLayouts.PROJECTION)
            .withBindGroupLayout(BindGroupLayouts.DYNAMIC_TRANSFORMS)
            // Vanilla's fog: under water the clouds take the water's (layered.vsh).
            .withBindGroupLayout(BindGroupLayouts.FOG)
            .withBindGroupLayout(LAYOUT)
            .withVertexShader(LiteLightsClient.id("clouds/layered"))
            .withFragmentShader(LiteLightsClient.id("clouds/layered"))
            .withPrimitiveTopology(PrimitiveTopology.QUADS)
            .withCull(true)
            .withColorTargetState(target)
            .withDepthStencilState(depth);
    }

    /** Starts uploading a build's faces into the back buffer; a build still fading out there is let go. */
    void begin(LayeredBuild build) {
        leavingFaces = 0;
        pending = build;
        uploadedFaces = 0;
        // Asked for here, in the frame's prepare: the game grows its shared index buffer once a frame, after every
        // prepare and before the first pass, so by the time this build is drawn the buffer reaches its last face.
        RenderSystem.getSequentialBuffer(PrimitiveTopology.QUADS).requestIndexCount(indexCount(build.faceCount()));
        long needed = (long) build.faceCount() * LayeredFaces.BYTES;
        if (back == null || back.size() < needed) {
            if (back != null) {
                back.close();
            }
            long size = bufferSize(build.faceCount());
            back = RenderSystem.getDevice().createBuffer(() -> "LiteLights layered cloud faces",
                GpuBuffer.USAGE_UNIFORM_TEXEL_BUFFER | GpuBuffer.USAGE_COPY_DST, size);
        }
    }

    /**
     * The size of a buffer made for this many faces, in bytes: room for half as many again, so a sky filling in
     * doesn't reallocate every build. Always whole faces, as a texel buffer's view must be whole texels.
     */
    static long bufferSize(int faceCount) {
        long faces = faceCount + faceCount / 2L;
        return Math.max(faces * LayeredFaces.BYTES, SMALLEST_BUFFER_BYTES);
    }

    /** How many indices this many faces are drawn with: two triangles each. */
    private static int indexCount(int faceCount) {
        return 6 * faceCount;
    }

    boolean uploading() {
        return pending != null;
    }

    /**
     * Uploads the next slice of the pending build; true once all of it is in the back buffer.
     *
     * @param all the rest at once (the first build, or after a jump, when nothing else is drawn)
     */
    boolean uploadSome(boolean all) {
        LayeredBuild build = pending;
        GpuBuffer target = back;
        if (build == null || target == null) {
            return true;
        }
        if (staging == null) {
            staging = MemoryUtil.memAlloc(SLICE_BYTES);
        }
        int facesPerSlice = SLICE_BYTES / LayeredFaces.BYTES;
        int[] faces = build.faces();
        while (uploadedFaces < build.faceCount()) {
            int count = Math.min(facesPerSlice, build.faceCount() - uploadedFaces);
            staging.clear();
            staging.asIntBuffer().put(faces, uploadedFaces * LayeredFaces.WORDS, count * LayeredFaces.WORDS);
            staging.limit(count * LayeredFaces.BYTES);
            RenderSystem.getDevice().createCommandEncoder().writeToBuffer(
                target.slice((long) uploadedFaces * LayeredFaces.BYTES, (long) count * LayeredFaces.BYTES), staging);
            uploadedFaces += count;
            if (!all) {
                break;
            }
        }
        return uploadedFaces >= build.faceCount();
    }

    /**
     * Draws the uploaded build from now on (its shadow map too); the old buffer takes the next build, or, when
     * {@code keepLeaving}, keeps the old build to be drawn fading out until {@link #endLeaving}.
     */
    void swap(boolean keepLeaving) {
        LayeredBuild build = pending;
        if (build == null) {
            return;
        }
        GpuBuffer old = front;
        leavingFaces = keepLeaving && old != null ? frontFaces : 0;
        front = back;
        back = old;
        frontFaces = build.faceCount();
        pending = null;
        uploadedFaces = 0;
        if (build.shadow() != null) {
            uploadShadow(build.shadow());
        }
        shownShadow = build.shadow();
    }

    /** Lets go of an upload that won't be shown (a jump made it stale). */
    void dropPending() {
        pending = null;
        uploadedFaces = 0;
    }

    /** Whether the back buffer still holds a build fading out. */
    boolean holdsLeaving() {
        return leavingFaces > 0;
    }

    /** The build fading out has gone: the back buffer is free for the next. */
    void endLeaving() {
        leavingFaces = 0;
    }

    private void uploadShadow(LayeredBuild.ShadowMap map) {
        int size = LayeredBuild.ShadowMap.SIZE;
        if (shadowTexture == null) {
            var device = RenderSystem.getDevice();
            shadowTexture = device.createTexture("LiteLights layered cloud shadows", GpuTexture.USAGE_TEXTURE_BINDING | GpuTexture.USAGE_COPY_DST,
                GpuFormat.R8_UNORM, size, size, 1, 1);
            shadowView = device.createTextureView(shadowTexture);
        }
        ByteBuffer texels = MemoryUtil.memAlloc(size * size);
        try {
            texels.put(map.light()).flip();
            RenderSystem.getDevice().createCommandEncoder().writeToTexture(shadowTexture, texels, 0, 0, 0, 0, size, size);
        } finally {
            MemoryUtil.memFree(texels);
        }
    }

    /**
     * What the shader needs this frame.
     *
     * @param originX   the shown build's origin, camera-relative (the wind's drift included)
     * @param floorY    the floor, camera-relative
     * @param progress  the shown change's progress, 0..1
     * @param fadeFrom  where the reach's fade starts, in blocks from the camera across the ground
     * @param shownUnder the build shows on pixels whose dither is under this (1: all of them)
     * @param shownFrom  and at or over this (0: all of them)
     */
    record Frame(double originX, double floorY, double originZ, float red, float green, float blue, float moonlight, float progress,
                 float fadeFrom, float fadeTo, float shownUnder, float shownFrom) {
    }

    /**
     * Draws the shadows (when asked for), before translucent terrain, and gets the clouds ready for {@link #drawClouds}
     * later in the frame. False when there are none.
     *
     * @param shown         the build {@code frame} is for, and {@code old} the one {@code leaving} is for
     * @param viewProjection to leave out the faces that aren't in view, or null to draw them all
     * @param waterOverEye  how far the water's surface lies over the eye while the camera is under
     *                      water (CameraWaterBody.waterOverEye), 0 in the air
     * @param eye           where the picture is seen from, camera-relative: view bobbing moves it
     */
    boolean prepare(RenderTarget mainTarget, LayeredBuild shown, Frame frame, @Nullable LayeredBuild old, @Nullable Frame leaving,
                    @Nullable ShadowPlace shadows, @Nullable Matrix4fc viewProjection, float waterOverEye, Vector3fc eye) {
        isInside = false;
        if (front == null || frontFaces == 0 || mainTarget.getDepthTextureView() == null) {
            return false;
        }
        if (shadows != null && shadowView != null && shownShadow != null) {
            drawShadows(mainTarget, shadows);
            drawShadeMap(shadows);
        }
        boolean givesWay = near.isNear() && waterOverEye <= 0.0f;
        float givesWayWithin = givesWay ? NearClouds.FACES_GIVE_WAY : 0.0f;
        isInside = givesWay && near.isAround();
        writeInfo(info, frame, waterOverEye, eye, givesWayWithin);
        frontRuns = runs(frontView, shown, frame, viewProjection, frontFaces);
        frontNearRuns = givesWay ? frontNearView.near(shown, frame.originX(), frame.floorY(), frame.originZ(), NearClouds.FACES_REACH) : IntList.of();
        leavingRuns = IntList.of();
        leavingNearRuns = IntList.of();
        if (old != null && leaving != null && leavingFaces > 0 && back != null) {
            writeInfo(leavingInfo, leaving, waterOverEye, eye, givesWayWithin);
            leavingRuns = runs(leavingView, old, leaving, viewProjection, leavingFaces);
            if (givesWay) {
                leavingNearRuns = leavingNearView.near(old, leaving.originX(), leaving.floorY(), leaving.originZ(), NearClouds.FACES_REACH);
            }
        }
        // Large enough since begin; this makes sure of it before a pass opens, as a buffer can't be replaced in one.
        indexBuffer = RenderSystem.getSequentialBuffer(PrimitiveTopology.QUADS).getBuffer(indexCount(Math.max(frontFaces, leavingFaces)));
        return true;
    }

    private static IntList runs(LayeredView view, LayeredBuild build, Frame frame, @Nullable Matrix4fc viewProjection, int faceCount) {
        return viewProjection == null ? view.all(faceCount)
            : view.inView(build, viewProjection, frame.originX(), frame.floorY(), frame.originZ());
    }

    /** Draws the clouds {@link #prepare} got ready in a pass of their own. */
    void drawClouds(RenderTarget mainTarget) {
        try (RenderPass pass = GuardedRenderPass.open(() -> "LiteLights layered clouds", mainTarget.getColorTextureView(), Optional.empty(),
                mainTarget.getDepthTextureView(), OptionalDouble.empty())) {
            RenderSystem.bindDefaultUniforms(pass);
            drawClouds(pass);
        }
    }

    /** The same in a pass that is open already, which has the picture and its depth. */
    void drawClouds(RenderPass pass) {
        pass.pushDebugGroup(() -> "LiteLights layered clouds");
        LiteLightsRenderer.get().bindWorldUniforms(pass);
        GpuBufferSlice transforms = RenderSystem.getDynamicUniforms().writeTransform(RenderSystem.getModelViewMatrixCopy());
        // The two builds show on complementary pixels, so neither covers the other and the order doesn't matter.
        drawBuilds(pass, DEPTH, transforms, leavingRuns, frontRuns);
        drawBuilds(pass, NEAR_DEPTH, transforms, leavingNearRuns, frontNearRuns);
        drawBuilds(pass, COLOUR, transforms, leavingRuns, frontRuns);
        drawBuilds(pass, NEAR, transforms, leavingNearRuns, frontNearRuns);
        pass.popDebugGroup();
    }

    private void drawBuilds(RenderPass pass, RenderPipeline pipeline, GpuBufferSlice transforms, IntList ofLeaving, IntList ofFront) {
        drawFaces(pass, pipeline, transforms, leavingInfo, back, ofLeaving);
        drawFaces(pass, pipeline, transforms, info, front, ofFront);
    }

    /** Whether {@link #drawInside} is still to come, once the clouds are drawn. */
    boolean isInside() {
        return isInside;
    }

    /** The cloud that the camera is in, over everything that {@link #drawClouds} and the passes before it have drawn. */
    void drawInside(RenderTarget mainTarget) {
        GpuTextureView depthView = mainTarget.getDepthTextureView();
        GpuTextureView colourView = mainTarget.getColorTextureView();
        if (!isInside || depthView == null || colourView == null) {
            return;
        }
        isInside = false;
        try (RenderPass pass = GuardedRenderPass.open(() -> "LiteLights inside a layered cloud", colourView, Optional.empty())) {
            RenderSystem.bindDefaultUniforms(pass);
            LiteLightsRenderer.get().bindWorldUniforms(pass);
            pass.setPipeline(RenderSystem.getCompiledPipeline(INSIDE, pass.activeSubpass()));
            pass.setUniform("SceneDepth", depthView, RenderSystem.getSamplerCache().getClampToEdge(FilterMode.NEAREST));
            near.bind(pass);
            pass.draw(3, 1, 0, 0);
        }
    }

    /** The clouds round the camera, to be updated before {@link #prepare}. */
    NearClouds near() {
        return near;
    }

    private void writeInfo(MappableRingBuffer ring, Frame frame, float waterOverEye, Vector3fc eye, float givesWayWithin) {
        ring.rotate();
        try (GpuBufferSlice.MappedView view = ring.currentBuffer().map(false, true)) {
            Std140Builder builder = Std140Builder.intoBuffer(view.data())
                .putVec4((float) frame.originX(), (float) frame.floorY(), (float) frame.originZ(), LayeredLevels.STEP);
            builder.putVec4(cell(0), cell(1), cell(2), cell(3));
            builder.putVec4(bottom(0), bottom(1), bottom(2), bottom(3));
            builder.putVec4(opacity(0), opacity(1), opacity(2), opacity(3));
            builder.putVec4(frame.red(), frame.green(), frame.blue(), frame.moonlight());
            builder.putVec4(frame.progress(), frame.fadeFrom(), frame.fadeTo(), waterOverEye);
            builder.putVec4(frame.shownUnder(), frame.shownFrom(), 0.0f, 0.0f);
            builder.putVec4(eye.x(), eye.y(), eye.z(), givesWayWithin);
        }
    }

    private static float opacity(int level) {
        return Math.min(OPACITY[level] * LiteLightsOptions.CLOUD_OPACITY.value(), 1.0f);
    }

    private void drawFaces(RenderPass pass, RenderPipeline pipeline, GpuBufferSlice transforms, MappableRingBuffer ring, @Nullable GpuBuffer faces,
                           IntList runs) {
        if (faces == null || indexBuffer == null || runs.isEmpty()) {
            return;
        }
        pass.setPipeline(RenderSystem.getCompiledPipeline(pipeline, pass.activeSubpass()));
        pass.setUniform("DynamicTransforms", transforms);
        pass.setIndexBuffer(indexBuffer, RenderSystem.getSequentialBuffer(PrimitiveTopology.QUADS).type());
        pass.setVertexBuffer(0, null);
        pass.setUniform("LayeredCloudInfo", ring.currentBuffer());
        pass.setUniform("LayeredCloudFaces", faces);
        if (pipeline == NEAR || pipeline == NEAR_DEPTH) {
            near.bind(pass);
        }
        for (int run = 0; run < runs.size(); run += 2) {
            pass.drawIndexed(indexCount(runs.getInt(run + 1)), 1, indexCount(runs.getInt(run)), 0, 0);
        }
    }

    /** The rain under distant storms, over the clouds. */
    void drawRain(RenderTarget mainTarget, RainCurtains rain, float reach) {
        GpuTextureView depthView = mainTarget.getDepthTextureView();
        GpuTextureView colourView = mainTarget.getColorTextureView();
        if (depthView == null || colourView == null) {
            return;
        }
        rainInfo.rotate();
        try (GpuBufferSlice.MappedView view = rainInfo.currentBuffer().map(false, true)) {
            Std140Builder builder = Std140Builder.intoBuffer(view.data())
                .putVec4(rain.count(), RainCurtains.RAIN_EXTINCTION, RainCurtains.RAIN_NEAR, reach);
            float[] areas = rain.areas();
            for (int i = 0; i < RainCurtains.MOST * 2; i++) {
                int at = i * 4;
                builder.putVec4(areas[at], areas[at + 1], areas[at + 2], areas[at + 3]);
            }
        }
        try (RenderPass pass = GuardedRenderPass.open(() -> "LiteLights layered rain curtains", colourView, Optional.empty())) {
            RenderSystem.bindDefaultUniforms(pass);
            LiteLightsRenderer.get().bindWorldUniforms(pass);
            pass.setPipeline(RenderSystem.getCompiledPipeline(RAIN, pass.activeSubpass()));
            pass.setUniform("SceneDepth", depthView, RenderSystem.getSamplerCache().getClampToEdge(FilterMode.NEAREST));
            pass.setUniform("LayeredRain", rainInfo.currentBuffer());
            pass.draw(3, 1, 0, 0);
        }
    }

    /**
     * Where the shadow map lies this frame.
     *
     * @param cornerX the map's corner, camera-relative
     * @param castY   the height the shadows are cast from, camera-relative
     * @param reach   how far the shadows reach, in blocks
     * @param shown   how much of their depth the shadows have: less while the first clouds fade in
     */
    record ShadowPlace(double cornerX, double cornerZ, float castY, float reach, float shown) {
    }

    /** The shown shadow map's corner in cloud space, or null with none. */
    LayeredBuild.@Nullable ShadowMap shownShadow() {
        return shownShadow;
    }

    @Nullable GpuTextureView shadowView() {
        return shadowView;
    }

    private void drawShadows(RenderTarget mainTarget, ShadowPlace place) {
        GpuTextureView depthView = mainTarget.getDepthTextureView();
        GpuTextureView colourView = mainTarget.getColorTextureView();
        if (depthView == null || colourView == null || shadowView == null) {
            return;
        }
        try (RenderPass pass = GuardedRenderPass.open(() -> "LiteLights layered cloud shadows", colourView, Optional.empty());
             MemoryStack stack = MemoryStack.stackPush()) {
            RenderSystem.bindDefaultUniforms(pass);
            LiteLightsRenderer.get().bindWorldUniforms(pass);
            pass.setPipeline(RenderSystem.getCompiledPipeline(SHADOWS, pass.activeSubpass()));
            pass.setUniform("SceneDepth", depthView, RenderSystem.getSamplerCache().getClampToEdge(FilterMode.NEAREST));
            pass.setUniform("ShadowMap", shadowView, RenderSystem.getSamplerCache().getClampToEdge(FilterMode.LINEAR));
            pass.pushConstants(shadowValues(stack, place));
            pass.draw(3, 1, 0, 0);
        }
    }

    /**
     * The shade map for what is drawn after the clouds (water, near and far), bound as
     * LiteCloudShadow from here to the frame's end.
     */
    private void drawShadeMap(ShadowPlace place) {
        int size = 512;
        var device = RenderSystem.getDevice();
        if (shadeTexture == null) {
            shadeTexture = device.createTexture("LiteLights layered cloud shade", GpuTexture.USAGE_TEXTURE_BINDING | GpuTexture.USAGE_RENDER_ATTACHMENT,
                GpuFormat.RGBA8_UNORM, size, size, 1, 1);
            shadeView = device.createTextureView(shadeTexture);
        }
        try (RenderPass pass = GuardedRenderPass.open(() -> "LiteLights layered cloud shade map", shadeView, Optional.empty());
             MemoryStack stack = MemoryStack.stackPush()) {
            RenderSystem.bindDefaultUniforms(pass);
            LiteLightsRenderer.get().bindWorldUniforms(pass);
            pass.setPipeline(RenderSystem.getCompiledPipeline(SHADE_MAP, pass.activeSubpass()));
            pass.setUniform("ShadowMap", shadowView, RenderSystem.getSamplerCache().getClampToEdge(FilterMode.LINEAR));
            pass.pushConstants(shadowValues(stack, place));
            pass.draw(3, 1, 0, 0);
        }
        LiteLightsRenderer.get().setCloudShade(shadeView);
    }

    private static ByteBuffer shadowValues(MemoryStack stack, ShadowPlace place) {
        ByteBuffer push = stack.malloc(32);
        float width = LayeredBuild.ShadowMap.SIZE * LayeredBuild.ShadowMap.TEXEL;
        push.putFloat(0, (float) place.cornerX()).putFloat(4, (float) place.cornerZ()).putFloat(8, width).putFloat(12, place.reach());
        push.putFloat(16, place.castY()).putFloat(20, DEEPEST_SHADE * place.shown()).putFloat(24, 0.0f).putFloat(28, 0.0f);
        return push;
    }

    private static float cell(int grid) {
        return LayeredLevels.grid(grid).cell();
    }

    private static float bottom(int grid) {
        return LayeredLevels.grid(grid).bottom();
    }

    int faces() {
        return (front != null ? frontFaces : 0) + leavingFaces;
    }

    /** How many of them the last frame drew. */
    int facesInView() {
        return LayeredView.faces(frontRuns) + LayeredView.faces(leavingRuns);
    }

    @Override
    public void close() {
        info.close();
        leavingInfo.close();
        rainInfo.close();
        near.close();
        if (front != null) {
            front.close();
        }
        if (back != null) {
            back.close();
        }
        front = null;
        back = null;
        frontFaces = 0;
        leavingFaces = 0;
        dropPending();
        if (staging != null) {
            MemoryUtil.memFree(staging);
            staging = null;
        }
        if (shadowView != null) {
            shadowView.close();
            shadowTexture.close();
            shadowView = null;
            shadowTexture = null;
        }
        shownShadow = null;
        if (shadeView != null) {
            LiteLightsRenderer.get().setCloudShade(null);
            shadeView.close();
            shadeTexture.close();
            shadeView = null;
            shadeTexture = null;
        }
    }
}
