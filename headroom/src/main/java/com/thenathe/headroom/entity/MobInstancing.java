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
import com.thenathe.litelights.api.ModelShapes;
import com.thenathe.litelights.api.WorkNames;
import net.minecraft.util.profiling.Zone;
import java.util.IdentityHashMap;
import java.util.Map;
import java.util.Set;
import java.util.function.Predicate;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientLifecycleEvents;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.StagedVertexBuffer;
import net.minecraft.client.renderer.feature.ModelFeatureRenderer;
import net.minecraft.client.renderer.rendertype.PreparedRenderType;
import net.minecraft.client.renderer.rendertype.RenderType;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import net.minecraft.client.renderer.texture.TextureResources;
import net.minecraft.resources.Identifier;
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
        /** Whether all of its textures are on the sheet. Layers would come in the wrong order if only some were. */
        private boolean isOnSheet;
        /** The draw that the model before went to, as this one's layers must not be drawn earlier. */
        private @Nullable Group lastGroup;
        private int lastDraw;
        /** What it wears that has thickness. That stands clear of the body, so each piece can be done here or not by itself. */
        private @Nullable Map<ModelShapes.Thick, Mob> pieces;

        private Mob() {
        }

        /** All layers of a piece are at the same depth, and go by the same shape. */
        private Mob piece(ModelShapes.Thick shape) {
            if (pieces == null) {
                pieces = new IdentityHashMap<>();
            }
            return pieces.computeIfAbsent(shape, key -> new Mob());
        }
    }

    /** A model the game submitted. */
    public interface Submit {
        @Nullable Mob headroom$mob();

        ModelShapes.@Nullable Thick headroom$shape();
    }

    /** The draws of one group of models. */
    public interface Group {
        /**
         * The number of a draw for this kind of model without vertices from the processor, at least {@code from}. Below 0 if
         * the order of the group matters.
         */
        int headroom$drawFor(RenderType renderType, int from);

        boolean headroom$canReorder();

        StagedVertexBuffer.Draw headroom$draw(int index);

        PreparedRenderType headroom$preparedType(int index);
    }

    /** The numbers of a draw. */
    public interface OpenDraw {
        int headroom$vertices();

        void headroom$addVertices(int count, int bytes, int indices);

        int headroom$byteOffset();

        int headroom$bytes();

        /** Whether all that is in it is room for models of ours: the game never writes in the same draws. */
        boolean headroom$isRoom();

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
    private static final Counter ON_SHEET = Counter.of("entities.texture_atlas.models");

    private static final PosedModels models = new PosedModels();
    private static ModelMeshes meshes = new ModelMeshes();
    private static @Nullable PosePass pass;
    private static final MobSheet sheet = new MobSheet();
    private static boolean isFrameStarted;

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
            followForOthers();
            if (ROW.isActive() && !FEATURES.isAvailable()) {
                LOGGER.warn("The game builds all mobs itself: {}", FEATURES.unavailableReason());
                ROW.setUnavailable(FEATURES.unavailableReason());
            }
        });
        // it can change on any thread, and in the middle of a frame when an error turns it off
        ROW.onActiveChange(() -> Minecraft.getInstance().execute(() -> {
            followForOthers();
            if (!ROW.isActive()) {
                release();
            }
        }));
        EntityRows.TEXTURE_ATLAS.onActiveChange(() -> Minecraft.getInstance().execute(() -> {
            if (!EntityRows.TEXTURE_ATLAS.isActive()) {
                sheet.close();
            }
        }));
    }

    /** These rows only add to what the one for mobs does. */
    private static void followForOthers() {
        String reason = ROW.isActive() ? null : "needs Draw mobs of a kind together";
        EntityRows.BLOCK_ENTITY_INSTANCING.setUnavailable(reason);
        EntityRows.TEXTURE_ATLAS.setUnavailable(reason);
    }

    /** For whoever knows more about a texture than what is in it, and finds that by which one is bound. */
    public static void keepOffSheet(Predicate<Identifier> textures) {
        MobSheet.keepOff(textures);
    }

    public static void onTextureFromFile(TextureResources texture) {
        MobSheet.onTextureFromFile(texture);
    }

    public static void release() {
        if (pass != null) {
            pass.release();
            pass = null;
        }
        meshes = new ModelMeshes();
        sheet.close();
    }

    /** The next models belong to this mob. {@code isWanted} is for the kinds that have a row of their own. */
    public static void startMob(Object renderState, boolean isWanted) {
        submitting = isWanted && ROW.isActive() && !DrawnModels.isReadInMainMemory(renderState) ? new Mob() : null;
        if (submitting == null || !EntityRows.TEXTURE_ATLAS.isActive()) {
            return;
        }
        submitting.isOnSheet = true;
        if (!isFrameStarted) {
            isFrameStarted = true;
            sheet.startFrame();
        }
    }

    public static void endMob() {
        submitting = null;
    }

    /** Called for every model the game submits. {@code shape} is what it gets if it has thick layers. */
    public static @Nullable Mob onSubmit(ModelFeatureRenderer.Submit<?> submit, ModelShapes.@Nullable Thick shape) {
        if (submitting == null) {
            return null;
        }
        if (shape != null && !shape.isWithBody()) {
            Mob piece = submitting.piece(shape);
            piece.canBeDone = piece.canBeDone && (submit.renderType().isOutline() || canBeDone(submit, shape));
            return piece;
        }
        if (shape != null) {
            submitting.canBeDone = false;
            submitting.isOnSheet = false;
        }
        // outlines are drawn into a picture of their own
        if (submitting.canBeDone && !submit.renderType().isOutline()) {
            submitting.canBeDone = canBeDone(submit, null);
            // what looks into render types is only there with the row for the sheet
            submitting.isOnSheet = submitting.isOnSheet && submitting.canBeDone && canBeOnSheet(submit);
        }
        return submitting;
    }

    private static boolean canBeDone(ModelFeatureRenderer.Submit<?> submit, ModelShapes.@Nullable Thick shape) {
        RenderType renderType = submit.renderType();
        return renderType.format() == DefaultVertexFormat.ENTITY && renderType.primitiveTopology() == PrimitiveTopology.QUADS
                && submit.sheetedDecalPose() == null
                && (submit.uvMapping() == null || submit.uvMapping().getClass() == TextureAtlasSprite.class)
                // the game sorts these by where their vertices are
                && (!renderType.sortOnUpload() || Minecraft.getInstance().gameRenderer.useImprovedTransparency())
                && meshes.canHold(submit.model(), shape);
    }

    /** What has a texture of an atlas already is as good as on the sheet. */
    private static boolean canBeOnSheet(ModelFeatureRenderer.Submit<?> submit) {
        return submit.uvMapping() != null || meshes.isInsideTexture(submit.model()) && sheet.choose(submit.renderType()) != null;
    }

    public static void startGroup(Group group) {
        MobInstancing.group = group;
    }

    /** Whether {@link #build} is going to do it, so that the game needs no draw of its own for the model. */
    public static boolean isGoingToBuild(ModelFeatureRenderer.Submit<?> submit) {
        Mob mob = ((Submit) (Object) submit).headroom$mob();
        return mob != null && mob.canBeDone && group != null && group.headroom$canReorder() && !submit.renderType().isOutline() && isReady();
    }

    /** Leaves room for a model that was just animated. False if the game has to build it. */
    public static boolean build(ModelFeatureRenderer.Submit<?> submit, PoseStack pose) {
        Mob mob = ((Submit) (Object) submit).headroom$mob();
        if (mob == null || group == null) {
            return false;
        }
        if (!mob.canBeDone || submit.renderType().isOutline() || !isReady()) {
            LEFT_TO_GAME.add();
            return false;
        }
        MobSheet.Choice onSheet = mob.isOnSheet && submit.uvMapping() == null ? sheet.choose(submit.renderType()) : null;
        int from = mob.isOnSheet && mob.lastGroup == group ? mob.lastDraw : 0;
        int index = group.headroom$drawFor(onSheet == null ? submit.renderType() : onSheet.renderType(), from);
        if (index < 0) {
            LEFT_TO_GAME.add();
            return false;
        }
        mob.lastGroup = group;
        mob.lastDraw = index;
        StagedVertexBuffer.Draw draw = group.headroom$draw(index);
        OpenDraw open = (OpenDraw) draw;
        int first = open.headroom$vertices();
        int count = models.add(meshes, submit.model().root(), ((Submit) (Object) submit).headroom$shape(), pose, draw, first, submit.lightCoords(), submit.overlayCoords(), submit.tintedColor(),
                onSheet == null ? TextureArea.of((TextureAtlasSprite) submit.uvMapping()) : onSheet.tile().area());
        open.headroom$addVertices(count, count * PosedModels.VERTEX_BYTES, PrimitiveTopology.QUADS.indexCount(count));
        DrawnModels.addPosed(group.headroom$preparedType(index), draw, first, count, onSheet == null ? null : onSheet.tile());
        MODELS.add();
        if (onSheet != null) {
            ON_SHEET.add();
        }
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
        isFrameStarted = false;
        sheet.copyNew();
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
            try (Zone ignored = WorkNames.zone("Lightwork mobs of a kind")) {
                pass.run(models, meshes, ((VulkanGpuBuffer) target).vkBuffer(),
                        run -> ((OpenDraw) run.draw).headroom$byteOffset() + (long) run.firstInDraw * PosedModels.VERTEX_BYTES);
            }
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
