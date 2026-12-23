package com.thenathe.headroom.entity;

import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.renderpearl.api.buffers.GpuBuffer;
import com.mojang.renderpearl.api.pipeline.PrimitiveTopology;
import com.mojang.renderpearl.backend.vulkan.VulkanGpuBuffer;
import com.mojang.renderpearl.backend.vulkan.VulkanFeatureSets;
import com.mojang.renderpearl.backend.vulkan.init.FeatureSet;
import com.mojang.renderpearl.backend.vulkan.init.VulkanFeature;
import com.thenathe.headroom.core.Counter;
import com.thenathe.headroom.core.Optimization;
import com.thenathe.headroom.vulkan.OptionalFeatures;
import java.util.Set;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientLifecycleEvents;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.StagedVertexBuffer;
import net.minecraft.client.renderer.feature.ModelFeatureRenderer;
import net.minecraft.client.renderer.rendertype.PreparedRenderType;
import net.minecraft.client.renderer.rendertype.RenderType;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import org.jspecify.annotations.Nullable;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * Has the graphics card work out the vertices of mobs, all of a frame in one go. The game keeps its own draws, in which the
 * places of those vertices are left empty until just before the first render pass. So everything that draws mobs again, such as
 * the shadows of both mods, finds them where it always did, with the shaders it always had.
 *
 * <p>A mob is done like this as a whole or not at all. Layers such as eyes are drawn at exactly the depth of the body below, and
 * the last digits only match if both were worked out in the same place. Only on the render thread.
 */
public final class MobInstancing {
    /** What is submitted for one mob, and whether all of its models can be done here. */
    public static final class Mob {
        private boolean canBeDone = true;

        private Mob() {
        }
    }

    /** A model the game submitted. */
    public interface Submit {
        @Nullable Mob headroom$mob();
    }

    /** The draws of one group of models. */
    public interface Group {
        /** A draw for this kind of model without vertices from the processor, or null if the order of the group matters. */
        StagedVertexBuffer.@Nullable Draw headroom$drawFor(RenderType renderType);

        PreparedRenderType headroom$preparedTypeOf(StagedVertexBuffer.Draw draw);
    }

    /** The numbers of a draw. */
    public interface OpenDraw {
        int headroom$vertices();

        void headroom$addVertices(int count, int bytes, int indices);

        int headroom$byteOffset();

        void headroom$empty();
    }

    private static final Logger LOGGER = LoggerFactory.getLogger("Headroom");
    private static final Optimization ROW = EntityRows.INSTANCING;
    /** For tests: {@code headroom.pose.disable} and {@code headroom.pose.simulateMissing}, see {@link OptionalFeatures}. */
    private static final OptionalFeatures FEATURES = new OptionalFeatures("models on the graphics card", "headroom.pose",
            MobInstancing::createFeatureSet, ROW::isActive);

    private static final Counter MODELS = Counter.of("entities.instancing.models");
    private static final Counter PARTS = Counter.of("entities.instancing.parts");
    private static final Counter VERTICES = Counter.of("entities.instancing.vertices");
    private static final Counter DRAWS = Counter.of("entities.instancing.draws");
    private static final Counter LEFT_TO_GAME = Counter.of("entities.instancing.models_left_to_game");

    private static final PosedModels models = new PosedModels();
    private static ModelMeshes meshes = new ModelMeshes();
    private static @Nullable PosePass pass;

    private static @Nullable Mob submitting;
    private static @Nullable Group group;

    private MobInstancing() {
    }

    private static FeatureSet createFeatureSet() {
        // which DeviceMemory needs for every buffer
        return new FeatureSet("Headroom models", Set.of(), Set.of(new VulkanFeature(VulkanFeatureSets.VK12_FEATURES_STRUCT, "bufferDeviceAddress")));
    }

    /** Before the game makes its graphics device. */
    public static void register() {
        FEATURES.register();
        ClientLifecycleEvents.CLIENT_STARTED.register(client -> {
            followForBlockEntities();
            if (ROW.isActive() && !FEATURES.isAvailable()) {
                LOGGER.warn("The game builds all mobs itself: {}", FEATURES.unavailableReason());
                ROW.setUnavailable(FEATURES.unavailableReason());
            }
        });
        // it can change on any thread, and in the middle of a frame when an error turns it off
        ROW.onActiveChange(() -> Minecraft.getInstance().execute(() -> {
            followForBlockEntities();
            if (!ROW.isActive()) {
                release();
            }
        }));
    }

    /** Their row only says that they are done too. All it takes belongs to the row for mobs. */
    private static void followForBlockEntities() {
        EntityRows.BLOCK_ENTITY_INSTANCING.setUnavailable(ROW.isActive() ? null : "needs Draw mobs of a kind together");
    }

    public static void release() {
        if (pass != null) {
            pass.release();
            pass = null;
        }
        meshes = new ModelMeshes();
    }

    /** The next models belong to this mob. {@code isWanted} is for the kinds that have a row of their own. */
    public static void startMob(Object renderState, boolean isWanted) {
        submitting = isWanted && ROW.isActive() && !DrawnModels.isReadInMainMemory(renderState) ? new Mob() : null;
    }

    public static void endMob() {
        submitting = null;
    }

    /** Called for every model the game submits. */
    public static @Nullable Mob onSubmit(ModelFeatureRenderer.Submit<?> submit) {
        // outlines are drawn into a picture of their own
        if (submitting != null && submitting.canBeDone && !submit.renderType().isOutline() && !canBeDone(submit)) {
            submitting.canBeDone = false;
        }
        return submitting;
    }

    private static boolean canBeDone(ModelFeatureRenderer.Submit<?> submit) {
        RenderType renderType = submit.renderType();
        return renderType.format() == DefaultVertexFormat.ENTITY && renderType.primitiveTopology() == PrimitiveTopology.QUADS
                && submit.sheetedDecalPose() == null
                && (submit.uvMapping() == null || submit.uvMapping().getClass() == TextureAtlasSprite.class)
                // the game sorts these by where their vertices are
                && (!renderType.sortOnUpload() || Minecraft.getInstance().gameRenderer.useImprovedTransparency())
                && meshes.canHold(submit.model());
    }

    public static void startGroup(Group group) {
        MobInstancing.group = group;
    }

    /** Leaves room for a model that was just animated. False if the game has to build it. */
    public static boolean build(ModelFeatureRenderer.Submit<?> submit, PoseStack pose) {
        Mob mob = ((Submit) (Object) submit).headroom$mob();
        if (mob == null || group == null) {
            return false;
        }
        StagedVertexBuffer.Draw draw = mob.canBeDone && !submit.renderType().isOutline() && isReady() ? group.headroom$drawFor(submit.renderType()) : null;
        if (draw == null) {
            LEFT_TO_GAME.add();
            return false;
        }
        OpenDraw open = (OpenDraw) draw;
        int first = open.headroom$vertices();
        int count = models.add(meshes, submit.model().root(), pose, draw, first, submit.lightCoords(), submit.overlayCoords(), submit.tintedColor(),
                (TextureAtlasSprite) submit.uvMapping());
        open.headroom$addVertices(count, count * PosedModels.VERTEX_BYTES, PrimitiveTopology.QUADS.indexCount(count));
        DrawnModels.addPosed(group.headroom$preparedTypeOf(draw), draw, first, count);
        MODELS.add();
        if (first == 0) {
            DRAWS.add();
        }
        return true;
    }

    private static boolean isReady() {
        if (!ROW.isActive()) {
            return false;
        }
        if (pass == null) {
            try {
                pass = new PosePass(FEATURES.device());
            } catch (RuntimeException | LinkageError problem) {
                LOGGER.error("The game builds all mobs itself from now on", problem);
                ROW.fail(problem.toString());
                return false;
            }
        }
        return true;
    }

    /** Fills the room that was left. After the game's upload and before its first render pass. */
    public static void afterUpload(@Nullable GpuBuffer target) {
        group = null;
        if (models.parts() == 0) {
            models.clear();
            return;
        }
        PARTS.add(models.parts());
        VERTICES.add(models.vertices());
        try {
            if (pass == null) {
                throw new IllegalStateException("turned off in the middle of a frame");
            }
            pass.run(models, meshes, ((VulkanGpuBuffer) target).vkBuffer(),
                    run -> ((OpenDraw) run.draw).headroom$byteOffset() + (long) run.firstInDraw * PosedModels.VERTEX_BYTES);
        } catch (RuntimeException | LinkageError problem) {
            // one frame without these mobs, as what is in their places would be drawn as anything
            models.runs().forEach(run -> ((OpenDraw) run.draw).headroom$empty());
            LOGGER.error("The game builds all mobs itself from now on", problem);
            ROW.fail(problem.toString());
        }
        models.clear();
        if (meshes.isFull()) {
            meshes = new ModelMeshes();
        }
    }
}
