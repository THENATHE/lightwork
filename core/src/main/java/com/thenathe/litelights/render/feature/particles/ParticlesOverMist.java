package com.thenathe.litelights.render.feature.particles;

import com.mojang.blaze3d.pipeline.RenderTarget;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.renderpearl.api.commands.RenderPass;
import com.mojang.renderpearl.api.textures.GpuTextureView;
import com.thenathe.litelights.render.LiteLightsRenderer;
import com.thenathe.litelights.render.api.RenderFeature;
import com.thenathe.litelights.render.api.RenderFeatureStatus;
import com.thenathe.litelights.render.pipeline.GuardedRenderPass;
import com.thenathe.litelights.render.post.LitePostChain;
import com.thenathe.litelights.render.post.PostContext;
import com.thenathe.litelights.render.post.PostSlot;
import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.OptionalDouble;
import java.util.Set;
import net.minecraft.client.Minecraft;
import net.minecraft.client.particle.SingleQuadParticle;
import net.minecraft.client.renderer.StagedVertexBuffer;
import net.minecraft.client.renderer.feature.FeatureFrameContext;
import net.minecraft.client.renderer.feature.QuadParticleFeatureRenderer;
import org.jspecify.annotations.Nullable;

/**
 * Draws LiteLights' rain, splashes, smoke, snow and grains after the mist instead of before it. They write no depth, so the
 * Mist field, which is laid over the picture by the scene's depth, covered a drop three blocks away with all the mist up to
 * whatever stood behind it: in front of a wall it was seen, and in front of the sky, with a hundred blocks of dust between, it was
 * all but gone. The clouds, which the game draws after its particles, went over the drops the same way.
 *
 * <p>So the level's translucent draws leave those layers out. Once the level is finished, and before its prepared draws are let
 * go, the Mist field is drawn and then the particles, each fading by the mist between it and the camera only
 * (particle/soft.fsh). With Improved Transparency the game sorts its particles among everything else that lets light
 * through, and they stay there.
 */
public final class ParticlesOverMist {
    private static final ParticlesOverMist INSTANCE = new ParticlesOverMist();

    /** One of the game's prepared groups of particles, as it was drawn without the layers that wait. */
    private record Waiting(QuadParticleFeatureRenderer renderer, FeatureFrameContext context, int group,
                           List<QuadParticleFeatureRenderer.Submit> submits, boolean strictlyOrdered) {
    }

    private final List<Waiting> waiting = new ArrayList<>();
    private @Nullable Waiting drawing;
    /** The game is drawing the level's translucent things, not a mask or a shadow map from the same draws. */
    private boolean holdingBack;
    private boolean drawingWaiting;
    /** Whether the particles drawn now have mist to fade by. */
    private boolean mistInFront;

    private ParticlesOverMist() {
    }

    public static ParticlesOverMist get() {
        return INSTANCE;
    }

    public void beginTranslucent() {
        waiting.clear();
        holdingBack = RenderFeatureStatus.mayRun(RenderFeature.PARTICLES);
    }

    public void endTranslucent() {
        holdingBack = false;
        drawing = null;
    }

    /** The game starts on a group of particles, whose layers it is about to go through ({@link #layersToDraw}). */
    public void beginGroup(QuadParticleFeatureRenderer renderer, FeatureFrameContext context, int group,
                           List<QuadParticleFeatureRenderer.Submit> submits, boolean strictlyOrdered) {
        drawing = holdingBack ? new Waiting(renderer, context, group, submits, strictlyOrdered) : null;
    }

    /** The layers of a group to draw now: all but those that wait, or only those once the mist is drawn. */
    public Set<Map.Entry<SingleQuadParticle.Layer, StagedVertexBuffer.Draw>> layersToDraw(
        Set<Map.Entry<SingleQuadParticle.Layer, StagedVertexBuffer.Draw>> layers) {
        if (drawing == null && !drawingWaiting) {
            return layers;
        }
        Set<Map.Entry<SingleQuadParticle.Layer, StagedVertexBuffer.Draw>> chosen = new LinkedHashSet<>();
        for (Map.Entry<SingleQuadParticle.Layer, StagedVertexBuffer.Draw> layer : layers) {
            if (ParticleLayers.drawnOverMist(layer.getKey()) == drawingWaiting) {
                chosen.add(layer);
            }
        }
        if (drawing != null && chosen.size() < layers.size()) {
            waiting.add(drawing);
            drawing = null;
        }
        return chosen;
    }

    /** Which pipelines {@link ParticleLayers} draws the waiting layers with. */
    boolean mistInFront() {
        return drawingWaiting && mistInFront;
    }

    /** The level is finished and its prepared draws are still there: the mist, then the particles that waited for it. */
    public void drawWaiting() {
        if (waiting.isEmpty()) {
            return;
        }
        RenderTarget main = Minecraft.getInstance().gameRenderer.mainRenderTarget();
        try {
            if (main.getColorTextureView() == null) {
                return;
            }
            LitePostChain.runEarly(PostSlot.MIST_FIELD, main, LiteLightsRenderer.get().frame());
            GpuTextureView mist = HazeField.get().drawnThisFrame();
            mistInFront = mist != null;
            drawingWaiting = true;
            try (RenderPass pass = GuardedRenderPass.open(() -> "LiteLights particles over the mist", main.getColorTextureView(), Optional.empty(),
                main.getDepthTextureView(), OptionalDouble.empty())) {
                RenderSystem.bindDefaultUniforms(pass);
                if (mist != null) {
                    pass.setUniform("MistField", mist, PostContext.nearestSampler());
                }
                for (Waiting group : waiting) {
                    group.renderer().executeGroup(group.context(), null, pass, group.group(), group.submits(),
                        group.strictlyOrdered());
                }
            }
        } catch (RuntimeException error) {
            RenderFeatureStatus.failed(RenderFeature.PARTICLES, error);
        } finally {
            drawingWaiting = false;
            waiting.clear();
        }
    }
}
