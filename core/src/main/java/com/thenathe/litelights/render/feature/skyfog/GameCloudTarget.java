package com.thenathe.litelights.render.feature.skyfog;

import com.mojang.blaze3d.pipeline.RenderTarget;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.renderpearl.api.commands.RenderPass;
import com.mojang.renderpearl.api.pipeline.CompiledRenderPipeline;
import com.mojang.renderpearl.api.textures.GpuTexture;
import com.thenathe.litelights.render.pipeline.AttachmentAwarePass;
import java.util.function.BooleanSupplier;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.oit.OitStage;
import net.minecraft.client.renderer.pipeline.RenderPipelines;
import net.minecraft.resources.Identifier;
import net.minecraft.server.packs.resources.Resource;
import org.joml.Vector4fc;
import org.jspecify.annotations.Nullable;

/**
 * The target that the game draws its clouds into with Improved Transparency, and whether it is empty. The Layered clouds
 * draw into the main target instead, but the game goes on emptying this one in every frame and blending it over the
 * picture in three full-screen steps. While it is known to be empty, the game's pass keeps what is there instead of
 * clearing it, and the steps are left out, which would discard every pixel.
 *
 * <p>The target itself stays as it would be, all zeros: land that fades into the sky with Improved Fog reads its colour
 * and depth, and so may other mods. It counts as empty from the game's own pass on if nothing was drawn in there, until
 * anything at all opens a pass on it, clears it or copies into it. So a mod that draws into it gets today's frame.
 *
 * <p>Render thread only.
 */
public final class GameCloudTarget {
    private static final GameCloudTarget INSTANCE = new GameCloudTarget();
    private static final Identifier BLEND_SHADER = Identifier.withDefaultNamespace("shaders/core/blit_clouds.fsh");
    private static final String VANILLA_PACK = "vanilla";

    /** What the game's last pass emptied, or null once something else has written to it. */
    private @Nullable GpuTexture colour;
    private @Nullable GpuTexture depth;
    private BooleanSupplier drewNothing = () -> false;

    /** The pipelines that were looked at, one for each step. */
    private final @Nullable CompiledRenderPipeline[] blends = new CompiledRenderPipeline[OitStage.values().length];
    private boolean vanillaBlend;

    GameCloudTarget() {
    }

    public static GameCloudTarget get() {
        return INSTANCE;
    }

    /** Whether these are the values that the game empties the target with. Others are left alone. */
    public static boolean isGamesClear(Vector4fc colour, double depth) {
        return colour.x() == 0.0f && colour.y() == 0.0f && colour.z() == 0.0f && colour.w() == 0.0f && depth == 0.0;
    }

    /** The game's pass for its clouds has begun on a target that is empty so far. */
    public void passBegan(GpuTexture colour, GpuTexture depth, RenderPass pass) {
        began(colour, depth, () -> pass instanceof AttachmentAwarePass aware && aware.litelights$drewNothing());
    }

    void began(GpuTexture colour, GpuTexture depth, BooleanSupplier drewNothing) {
        this.colour = colour;
        this.depth = depth;
        this.drewNothing = drewNothing;
    }

    /** Something is about to write to this texture (mixin.skyfog.CloudTargetWritesMixin). */
    public void written(@Nullable GpuTexture texture) {
        if (texture != null && (texture == colour || texture == depth)) {
            colour = null;
            depth = null;
            drewNothing = () -> false;
        }
    }

    public boolean isEmpty(@Nullable GpuTexture colour, @Nullable GpuTexture depth) {
        return colour != null && depth != null && colour == this.colour && depth == this.depth && drewNothing.getAsBoolean();
    }

    /** Whether this step of blending the target over the picture would leave every pixel as it is. */
    public boolean blendsNothing(RenderTarget target, OitStage stage, RenderPass pass) {
        return isEmpty(target.getColorTexture(), target.getDepthTexture())
            && isVanilla(stage, RenderSystem.getCompiledPipeline(RenderPipelines.blitClouds(stage), pass.activeSubpass()));
    }

    /** A resource pack's shader may draw clouds without looking at the target. Each reload makes new pipelines. */
    private boolean isVanilla(OitStage stage, CompiledRenderPipeline blend) {
        if (blend != blends[stage.ordinal()]) {
            blends[stage.ordinal()] = blend;
            vanillaBlend = Minecraft.getInstance().getResourceManager().getResource(BLEND_SHADER).map(Resource::sourcePackId)
                .filter(VANILLA_PACK::equals).isPresent();
        }
        return vanillaBlend;
    }
}
