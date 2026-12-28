package com.thenathe.vibrancyvulkanized.render;

import com.google.common.base.Supplier;
import com.google.common.base.Suppliers;
import com.mojang.blaze3d.pipeline.RenderPipeline;
import com.mojang.blaze3d.pipeline.RenderTarget;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.logging.LogUtils;
import com.mojang.renderpearl.api.GpuFormat;
import com.mojang.renderpearl.api.buffers.GpuBuffer;
import com.mojang.renderpearl.api.commands.RenderPass;
import com.mojang.renderpearl.api.pipeline.BindGroupLayout;
import com.mojang.renderpearl.api.pipeline.UniformType;
import com.mojang.renderpearl.api.textures.GpuTextureView;
import com.thenathe.litelights.api.GridRays;
import com.thenathe.litelights.api.LiteLightsApi;
import com.thenathe.litelights.api.RenderPasses;
import com.thenathe.litelights.api.ScreenTexture;
import java.util.Optional;
import net.typho.vibrancy.Vibrancy;
import net.typho.vibrancy.storage.RaytracedLight;
import org.jspecify.annotations.Nullable;
import org.slf4j.Logger;

/**
 * The shadow rays of the lamps that are drawn together, in a pass of their own over the screen
 * ({@code lamp_rays/answers.fsh}). It runs once the solid world is drawn, from its depth, and the lamps light the
 * terrain and the mobs right after it and read what it found for each pixel. A ray costs a fraction there of what it costs in
 * the shader that draws the terrain.
 *
 * <p>Only for solid terrain and solid mobs under grid rays. Water and glass and lamps that are drawn by themselves send their
 * rays as before. Lamps that move, such as a torch in a hand, have a pass like this of their own ({@link MovingLamps}).
 */
final class LampRays {
    private static final Logger LOGGER = LogUtils.getLogger();
    /** {@code -Dlitelights.gridrays.lampPass=false} has every lamp's shader send its own rays, for comparing. */
    private static final boolean IS_ALLOWED = !"false".equals(System.getProperty("litelights.gridrays.lampPass"));

    private static final Supplier<RenderPipeline> PIPELINE = Suppliers.memoize(() -> pipeline("lamp_rays").build());
    private static final Supplier<RenderPipeline> MOVING_PIPELINE = Suppliers.memoize(() -> pipeline("moving_lamp_rays").withShaderDefine("MOVING").build());

    private static RenderPipeline.Builder pipeline(String name) {
        return LiteLightsApi.passes().fullScreenPipeline(name, Vibrancy.id("lamp_rays/answers"), BindGroupLayout.builder()
                    .withUniform("DepthSampler", UniformType.COMBINED_IMAGE_SAMPLER)
                    .withUniform("BeforeSampler", UniformType.COMBINED_IMAGE_SAMPLER)
                    .withUniform("u_Lamps", UniformType.TEXEL_BUFFER, GpuFormat.RGBA32_UINT)
                    .withUniform("u_LampCells", UniformType.TEXEL_BUFFER, GpuFormat.RG32_UINT)
                    .withUniform("u_LampLists", UniformType.TEXEL_BUFFER, GpuFormat.R32_UINT)
                    .build(),
                LiteLightsApi.passes().halfFloatTarget(), 4 * PushConstants.VEC4);
    }

    private final Supplier<RenderPipeline> pipeline;
    private final String name;
    /** What the rays found in this frame and in the one before: one is read while the other is drawn. */
    private final ScreenTexture[] answers = new ScreenTexture[2];
    private int latest;
    /** Whether the picture of the frame before is of the same lamps in the same slots, somewhere near. */
    private boolean hasBefore;
    private int widthBefore;
    private int heightBefore;
    /** What the player had chosen for the lamps' rays when the picture of the frame before was made. */
    private GridRays.TorchShadows chosenBefore = GridRays.TorchShadows.PLAIN;
    /** Whose turn it is where the lamps' squares take turns half as often as the sun's. */
    private int slowTurn;
    /** As answers.fsh reads them: what "Misc torch optimizations" spares. */
    private static final int SKIPS_UNREAD = 1;
    private static final int PLANTS_KEEP = 2;
    private static final int SHARED_SHIFT = 8;
    /** Above those: which of the last 16 groups of mobs have moved. */
    private static final int MOVED_SHIFT = 16;
    /** The driver doesn't take the shader. */
    private static boolean isBroken;
    private int framesDrawn;
    private int framesWithoutBefore;

    private LampRays(Supplier<RenderPipeline> pipeline, String name) {
        this.pipeline = pipeline;
        this.name = name;
    }

    static LampRays ofLamps() {
        return new LampRays(PIPELINE, "Lamp shadow rays");
    }

    static LampRays ofMovingLamps() {
        return new LampRays(MOVING_PIPELINE, "Moving lamp shadow rays");
    }

    boolean canDraw() {
        return IS_ALLOWED && !isBroken && GridRays.inUse();
    }

    /** After the lamps got other slots, or a frame went by without this pass: what was found before says nothing now. */
    void forget() {
        hasBefore = false;
    }

    /**
     * Sends the rays for what is in the depth of {@code target}, outside of render passes. Returns what was found, or
     * null if the device can't do this, after which the lamps' shaders send their rays themselves. {@code casting} is how
     * many of the lamps cast shadows, where those are the first; the pass of lamps that stay in place goes by their slots.
     */
    @Nullable GpuTextureView draw(RenderTarget target, LightFrame frame, GpuBuffer lamps, GpuBuffer cells, GpuBuffer lists, int gridShift,
                                  int casting, boolean surfacesArePlain) {
        GpuTextureView depth = target.getDepthTextureView();

        if (depth == null) {
            return null;
        }

        try {
            RenderPasses passes = LiteLightsApi.passes();
            int next = 1 - latest;

            for (int i = 0; i < answers.length; i++) {
                if (answers[i] == null) {
                    answers[i] = passes.screenTexture(name + " " + (char) ('A' + i), GpuFormat.RGBA32_UINT, 1);
                }
            }

            GridRays.Refresh refresh = GridRays.refresh();
            GridRays.TorchShadows chosen = GridRays.torchShadows();
            // Torch shadow resolution: a pixel here stands for two or four of the screen along each side
            int width = sizeAfter(target.width, chosen.halvings());
            int height = sizeAfter(target.height, chosen.halvings());
            // only where squares take turns at all
            boolean isSlower = chosen.slowerTurns() && refresh.framesForAll() > 1;
            int framesForAll = refresh.framesForAll() * (isSlower ? 2 : 1);
            slowTurn = (slowTurn + 1) % framesForAll;
            int turn = isSlower ? slowTurn : refresh.turn();
            boolean keeps = hasBefore && framesForAll > 1 && widthBefore == width && heightBefore == height && chosen.equals(chosenBefore);
            framesWithoutBefore += keeps || framesForAll <= 1 ? 0 : 1;
            GpuTextureView found = answers[next].ensure(width, height);
            // nothing is read from it then, and a texture of the right kind has to be there
            GpuTextureView before = keeps ? answers[latest].view() : answers[latest].ensure(width, height);
            // an answer is only left unread where the lamps' shader is the plain one, whose test for that is known here
            int savings = chosen.sparesRays() ? (surfacesArePlain ? SKIPS_UNREAD : 0) | PLANTS_KEEP : 0;
            long moved = GridRays.movedMobs();
            float mostOfALamp = 0.5F + 2.0F * RaytracedLight.specularStrength();

            try (RenderPass pass = passes.open(() -> name, found, Optional.empty())) {
                var compiled = RenderSystem.getCompiledPipelineNullable(pipeline.get(), pass.activeSubpass());

                if (compiled == null) {
                    throw new IllegalStateException("the shader was rejected");
                }

                pass.setPipeline(compiled);
                RenderSystem.bindDefaultUniforms(pass);
                LiteLightsApi.frame().bindWorldUniforms(pass);
                pass.setUniform("DepthSampler", depth, passes.nearestSampler());
                pass.setUniform("BeforeSampler", before, passes.nearestSampler());
                pass.setUniform("u_Lamps", lamps);
                pass.setUniform("u_LampCells", cells);
                pass.setUniform("u_LampLists", lists);
                PushConstants.begin()
                        .ints(frame.camera.intX, frame.camera.intY, frame.camera.intZ, gridShift)
                        .ints(keeps ? turn : -1, framesForAll, GridRays.Refresh.SQUARE | chosen.sharedWithin() << SHARED_SHIFT, (int) moved)
                        .vec4(refresh.changedX(), refresh.changedY(), refresh.changedZ(), refresh.changedReach())
                        .ints(savings | (int) (moved >>> 32) << MOVED_SHIFT, strongestOf(chosen), Float.floatToRawIntBits(mostOfALamp), casting)
                        .push(pass);
                pass.draw(3, 1, 0, 0);
            }

            latest = next;
            hasBefore = true;
            widthBefore = width;
            heightBefore = height;
            chosenBefore = chosen;
            framesDrawn++;
            return found;
        } catch (RuntimeException problem) {
            isBroken = true;
            hasBefore = false;
            LOGGER.error("(Vibrancy) The lamps' shadow rays are sent by the lamps' own shaders until the game restarts, their pass failed", problem);
            return null;
        }
    }

    /** How many pixels the picture has along a side of the screen that has {@code pixels}. */
    static int sizeAfter(int pixels, int halvings) {
        return Math.max(pixels + (1 << halvings) - 1 >> halvings, 1);
    }

    /**
     * How many lamps send a ray at a pixel, or 0 for all of them. A pixel has an answer for {@link LampSlots#MOST}
     * lamps and no more than that reach it while this pass is used, so from there on picking the strongest would
     * pick them all.
     */
    static int strongestOf(GridRays.TorchShadows chosen) {
        return chosen.strongest() >= LampSlots.MOST ? 0 : Math.max(chosen.strongest(), 0);
    }

    /** Until the game restarts or its resources are loaded again. */
    static void giveUp() {
        isBroken = true;
    }

    /** How many frames had their rays sent here, for tests. */
    int framesDrawn() {
        return framesDrawn;
    }

    /** In how many of them every pixel had to send its rays where Shadow refresh would have left most to wait, for tests. */
    int framesWithoutBefore() {
        return framesWithoutBefore;
    }

    /** Resource packs can replace the shaders, so what was rejected before may work now. */
    static void retry() {
        isBroken = false;
    }

    void close() {
        for (int i = 0; i < answers.length; i++) {
            if (answers[i] != null) {
                answers[i].close();
                answers[i] = null;
            }
        }

        hasBefore = false;
    }
}
