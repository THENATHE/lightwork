package com.thenathe.litelights.render.feature.lightpost;

import com.mojang.blaze3d.pipeline.RenderPipeline;
import com.mojang.blaze3d.pipeline.RenderTarget;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.renderpearl.api.textures.GpuTextureView;
import com.thenathe.litelights.LiteLightsClient;
import com.thenathe.litelights.api.WorkNames;
import com.thenathe.litelights.render.RenderSettings;
import com.thenathe.litelights.render.api.LiteRenderEvents;
import com.thenathe.litelights.render.api.RenderFeature;
import com.thenathe.litelights.render.api.RenderFeatureStatus;
import com.thenathe.litelights.render.pipeline.PassLayouts;
import com.thenathe.litelights.render.pipeline.PipelineOwners;
import com.thenathe.litelights.render.pipeline.PipelineRecipe;
import com.thenathe.litelights.render.post.LitePostChain;
import com.thenathe.litelights.render.post.PostSlot;
import com.thenathe.litelights.render.post.TemporalResolve;
import com.thenathe.litelights.render.startup.StartupTrace;
import java.util.List;
import java.util.stream.Stream;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.minecraft.client.renderer.feature.FeatureRenderDispatcher;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.block.state.BlockState;

/**
 * The light-post stream: lighting on surfaces (enhanced light, night tone, glint, where light rays
 * land; all in the surface hook), and the post chain's own passes (bloom, light rays, FXAA, the
 * heat shimmer, the tonemap and grade) plus the enchantment outline around items in hand.
 */
public final class LightPost {
    private static final LightPost INSTANCE = new LightPost();

    private final LightPostFrame frame = new LightPostFrame();
    private final BloomPass bloom = new BloomPass(frame);
    private final FxaaPass fxaa = new FxaaPass();
    private final TaaPass taa = new TaaPass();
    private final LightRaysPass rays = new LightRaysPass(frame, fxaa);
    private final ToneGradePass tonemap = new ToneGradePass(frame, bloom);
    private final OutlineMarkers markers = new OutlineMarkers(frame);
    private final EnchantmentOutline outline = new EnchantmentOutline(frame, markers);
    private final MenuOutlines menuOutlines = new MenuOutlines(frame, markers);
    private final HeatShimmer shimmer = new HeatShimmer(frame);
    private boolean rowsChecked;

    private LightPost() {
        fxaa.setRays(rays);
    }

    public static LightPost get() {
        return INSTANCE;
    }

    /** Installs light-post's passes and listeners. Called once from the client entrypoint. */
    public void register() {
        // So a post shader that fails to compile shows on its own row.
        PipelineOwners.claim(RenderFeature.BLOOM, BloomPass.pipelines());
        PipelineOwners.claim(RenderFeature.LIGHT_RAYS, LightRaysPass.pipelines());
        PipelineOwners.claim(RenderFeature.LIGHT_SHAFTS, LightShaftsPass.pipelines());
        PipelineOwners.claim(RenderFeature.COLOUR_GRADING, ToneGradePass.pipeline());
        PipelineOwners.claim(RenderFeature.FXAA, FxaaPass.pipeline());
        PipelineOwners.claim(RenderFeature.TAA, TaaPass.pipelines());
        PipelineOwners.claim(RenderFeature.ENCHANTMENT_OUTLINES, EnchantmentOutline.pipelines());
        PipelineOwners.claim(RenderFeature.MENU_OUTLINES, MenuOutlines.pipelines());
        PipelineOwners.claim(RenderFeature.HEAT_SHIMMER, HeatShimmer.pipeline());
        LiteRenderEvents.FRAME_UPDATE.register((frameState, settings) -> WorkNames.run("sunbeams and bloom", () -> frame.onFrameUpdate(frameState, settings)));
        LiteRenderEvents.FRAME_UPDATE.register((frameState, settings) -> checkRowsOnce());
        LitePostChain.register(PostSlot.BLOOM, bloom);
        LitePostChain.register(PostSlot.LIGHT_RAYS, rays);
        LitePostChain.register(PostSlot.ANTI_ALIASING, fxaa);
        LitePostChain.register(PostSlot.ANTI_ALIASING, taa);
        TemporalResolve.register(taa::wanted);
        // After anti-aliasing, like the held items' glow (drawn before the hand), so it stays soft.
        LitePostChain.register(PostSlot.ANTI_ALIASING, outline::drawLevelGlow);
        LitePostChain.register(PostSlot.HEAT_SHIMMER, shimmer);
        LitePostChain.register(PostSlot.TONEMAP, tonemap);
        ClientTickEvents.END_CLIENT_TICK.register(client -> WorkNames.run("Lightwork heat shimmer", () -> shimmer.tick(client)));
    }

    /** The world was left: nothing of it is kept. */
    public void onWorldLeft() {
        taa.onWorldLeft();
        rays.onWorldLeft();
    }

    /** The graphics device is about to close: lets go of what isn't a PostTexture (those close together). */
    public void closeDeviceResources() {
        shimmer.closeDeviceResources();
    }

    /** For the debug screen: whether there are sunbeams to see now. */
    public boolean drawsSunbeams(RenderSettings settings) {
        return rays.drawsSunbeams(settings.lighting());
    }

    /** For the debug screen: whether sunbeams and the light around lamps come from rays now. */
    public boolean tracesSunbeams(RenderSettings settings) {
        return rays.areRayTraced(settings.lighting());
    }

    /** For the debug screen: the anti-aliasing that runs, which isn't always the chosen one. FSR 3 does without either. */
    public RenderSettings.AntiAliasing antiAliasing(RenderSettings settings) {
        if (taa.wanted(settings)) {
            return RenderSettings.AntiAliasing.TAA;
        }
        return fxaa.willRun(settings) ? RenderSettings.AntiAliasing.FXAA : RenderSettings.AntiAliasing.OFF;
    }

    /** A block changed in the client's level: the heat shimmer's sources may have too. */
    public void onBlockChanged(BlockPos position, BlockState oldState, BlockState newState) {
        shimmer.blockChanged(position, oldState, newState);
    }

    /** For QA: whether the heat shimmer has heat near the camera, and open desert ground. */
    public boolean heatNear() {
        return shimmer.heatNear();
    }

    public boolean hotGroundNear() {
        return shimmer.hotGroundNear();
    }

    /** For QA: the heat map's average client-thread time per tick since the last reset, in milliseconds. */
    public double averageHeatTickMillis() {
        return shimmer.averageTickMillis();
    }

    public void resetHeatTickTimings() {
        shimmer.resetTickTimings();
    }

    /** Whether TAA wants the opaque world's depth copied before translucent surfaces this frame. */
    public boolean wantsPassBeforeTranslucents() {
        return taa.wantsOpaqueDepth();
    }

    /** After the solid world, before translucent surfaces; no render pass is open. */
    public void beforeTranslucents(RenderTarget mainTarget) {
        if (taa.wantsOpaqueDepth()) {
            taa.beforeTranslucents(mainTarget);
        }
    }

    /** The hand's draws are prepared; its pass, drawn with {@code handDepth}, comes next. */
    public void beforeHand(FeatureRenderDispatcher.PreparedFrame handFrame, GpuTextureView handDepth) {
        bloom.handDrawn(handDepth);
        outline.beforeHand(handFrame);
    }

    public void afterLevelFeaturesPrepared(FeatureRenderDispatcher.PreparedFrame levelFrame) {
        outline.afterLevelFeaturesPrepared(levelFrame);
    }

    /** The enchantment outline's markers, for the mixins that submit them. */
    public OutlineMarkers markers() {
        return markers;
    }

    /** The same outline around items in the hotbar and on screens. */
    public MenuOutlines menuOutlines() {
        return menuOutlines;
    }

    /** For QA: frames in which something in the level (worn armour, items in hand) was outlined. */
    public long levelOutlineFrames() {
        return outline.levelFrames();
    }

    /** For QA: frames in which an item in the first-person hand was outlined. */
    public long handOutlineFrames() {
        return outline.handFrames();
    }

    /**
     * Marks the stream's settings rows ready once their pipelines compile, so the
     * options that are off by default (FXAA, TAA, colour grading, terrain glint) can be switched on.
     * A pipeline that fails here shows its reason on its row instead.
     */
    private void checkRowsOnce() {
        if (rowsChecked) {
            return;
        }
        rowsChecked = true;
        String outerStep = StartupTrace.beginStep("compiling Lightwork's post pipelines");
        long started = System.nanoTime();
        int compiledBefore = StartupTrace.firstUseCompiles();
        RenderPipeline[] rayPipelines = LightRaysPass.pipelines();
        readyIf(RenderFeature.BLOOM, "bloom", BloomPass.pipelines());
        readyIf(RenderFeature.LIGHT_RAYS, "light_rays", rayPipelines);
        readyIf(RenderFeature.UNDERWATER_RAYS, "underwater_rays", rayPipelines);
        readyIf(RenderFeature.COLOUR_GRADING, "colour_grading", ToneGradePass.pipeline());
        readyIf(RenderFeature.FXAA, "fxaa", FxaaPass.pipeline());
        readyIf(RenderFeature.TAA, "taa", TaaPass.pipelines());
        readyIf(RenderFeature.ENCHANTMENT_OUTLINES, "outlines", EnchantmentOutline.pipelines());
        readyIf(RenderFeature.MENU_OUTLINES, "menu_outlines", MenuOutlines.pipelines());
        readyIf(RenderFeature.HEAT_SHIMMER, "heat_shimmer", HeatShimmer.pipeline());
        StartupTrace.postPipelinesReady(StartupTrace.firstUseCompiles() - compiledBefore, System.nanoTime() - started);
        StartupTrace.endStep(outerStep);
    }

    /** Everything {@link #checkRowsOnce} asks for, to compile it while the world loads. */
    public static List<PipelineRecipe> recipes() {
        return Stream.of(BloomPass.pipelines(), LightRaysPass.pipelines(), new RenderPipeline[] {FxaaPass.pipeline(), HeatShimmer.pipeline()},
                TaaPass.pipelines(), EnchantmentOutline.pipelines(), MenuOutlines.pipelines())
            .flatMap(Stream::of)
            .distinct()
            .map(pipeline -> new PipelineRecipe(pipeline, PassLayouts.precompile(pipeline)))
            .toList();
    }

    private static void readyIf(RenderFeature feature, String settingsFeature, RenderPipeline... pipelines) {
        try {
            for (RenderPipeline pipeline : pipelines) {
                RenderSystem.getCompiledPipeline(pipeline, PassLayouts.precompile(pipeline));
            }
            RenderFeatureStatus.markReady(settingsFeature);
        } catch (RuntimeException error) {
            LiteLightsClient.LOG.error("The {} pipelines didn't compile", settingsFeature, error);
            RenderFeatureStatus.failed(feature, error);
        }
    }
}
