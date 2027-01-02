package com.thenathe.lightwork.lighting.render;

import com.mojang.blaze3d.pipeline.RenderPipeline;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.renderpearl.api.buffers.GpuBuffer;
import com.mojang.renderpearl.api.commands.RenderPass;
import com.mojang.renderpearl.api.pipeline.ColorTargetState;
import com.mojang.renderpearl.api.pipeline.PrimitiveTopology;
import com.thenathe.lightwork.api.EntityVisibility;
import com.thenathe.lightwork.engine.core.CheckMode;
import com.thenathe.lightwork.engine.core.Counter;
import com.thenathe.lightwork.engine.entity.DrawnModels;
import com.thenathe.lightwork.engine.entity.EntityRows;
import com.thenathe.lightwork.lighting.LightingSettings;
import com.thenathe.lightwork.lighting.compat.Offenders;
import com.thenathe.lightwork.lighting.ext.EntityRenderStateExt;
import com.thenathe.lightwork.lighting.storage.RaytracedLight;
import it.unimi.dsi.fastutil.ints.IntOpenHashSet;
import it.unimi.dsi.fastutil.longs.LongOpenHashSet;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Comparator;
import java.util.HashMap;
import java.util.IdentityHashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.function.BiConsumer;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.StagedVertexBuffer;
import net.minecraft.client.renderer.SubmitNodeStorage;
import net.minecraft.client.renderer.blockentity.BlockEntityRenderDispatcher;
import net.minecraft.client.renderer.blockentity.BlockEntityRenderer;
import net.minecraft.client.renderer.blockentity.state.BlockEntityRenderState;
import net.minecraft.client.renderer.entity.EntityRenderDispatcher;
import net.minecraft.client.renderer.entity.state.AvatarRenderState;
import net.minecraft.client.renderer.entity.state.EntityRenderState;
import net.minecraft.client.renderer.feature.BlockModelFeatureRenderer;
import net.minecraft.client.renderer.feature.CustomFeatureRenderer;
import net.minecraft.client.renderer.feature.FeatureFrameContext;
import net.minecraft.client.renderer.feature.FeatureRendererType;
import net.minecraft.client.renderer.feature.ItemFeatureRenderer;
import net.minecraft.client.renderer.feature.ModelFeatureRenderer;
import net.minecraft.client.renderer.feature.MovingBlockFeatureRenderer;
import net.minecraft.client.renderer.feature.RenderTypeFeatureRenderer;
import net.minecraft.client.renderer.feature.submit.SubmitNode;
import net.minecraft.client.renderer.rendertype.PreparedRenderType;
import net.minecraft.client.renderer.state.level.LevelRenderState;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.world.TickRateManager;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import org.jspecify.annotations.Nullable;

/**
 * Models of entities and block entities for this frame. Those on screen are the game's own ({@link DrawnModels}), and the rest
 * is built into a vertex buffer that is separate from the game's. Vertices are relative to the camera and not rotated.
 */
public final class EntityGeometry {
    private static final int MAX_ENTRIES = 256;
    /** What is on screen comes first, so that nothing behind the camera takes the light from something in view. */
    private static final Comparator<Entry> BY_IMPORTANCE = Comparator.comparing((Entry entry) -> !entry.isVisible)
            .thenComparingDouble(entry -> entry.distanceSquared);
    /** Same as the game's own models. */
    public static final float CUTOUT = 0.1F;
    public static final float TINT_CUTOFF = 0.95F;
    public static final int NO_ENTITY = -1;
    private static final boolean IS_ENTITY_CULLING_LOADED = FabricLoader.getInstance().isModLoaded("entityculling");

    // parts of render type names that are effects rather than something light falls on
    private static final List<String> IGNORED_RENDER_TYPES = List.of(
            "beacon_beam", "lightning", "end_portal", "end_gateway", "leash", "crumbling", "water_mask", "outline", "text",
            "lines", "entity_shadow", "energy_swirl", "breeze_wind", "end_crystal_beam", "eyes");
    /** The patterns of shields and banners. The game draws them right after the solid models they are on, blended or not. */
    private static final String PAINTED_RENDER_TYPE = "banner_pattern";
    /** Flat items, dropped, in frames and on shelves. All of their layers are in one part. */
    private static final String ITEM_RENDER_TYPE = "item_cutout";
    /** Enchanted things are drawn together with their shimmer, which then has a texture of its own. */
    private static final String SHIMMER_TEXTURE = "GlintSampler";

    /** Tells for a box whether anything needs what is in it. */
    @FunctionalInterface
    public interface Reach {
        /** What isn't visible is only needed if its shadow can be in the picture. */
        boolean reaches(AABB box, boolean isVisible);
    }

    public static final class Entry {
        public final AABB bounds;
        private final double distanceSquared;
        /** False for what is only there because its shadow might be on screen, whether or not the game draws it for its own maps. */
        public final boolean isVisible;
        private final boolean isDrawnByGame;
        private final boolean canCastTint;
        /** {@link #NO_ENTITY} for block entities. */
        public final int entityId;
        /** An {@link EntityType} or {@link BlockEntityType}. */
        private final Object type;
        /** What the game draws it from. */
        private final Object renderState;
        private final BiConsumer<PoseStack, SubmitNodeStorage> submit;

        /** Where this is in {@link #getEntries}. */
        int index;
        private boolean hasSolidDraws;
        private boolean hasTranslucentDraws;
        private boolean castsTint;

        private Entry(AABB bounds, boolean isVisible, boolean isDrawnByGame, boolean canCastTint, int entityId, Object type, Object renderState, BiConsumer<PoseStack, SubmitNodeStorage> submit) {
            this.bounds = bounds;
            distanceSquared = bounds.distanceToSqr(camera);
            this.isVisible = isVisible;
            this.isDrawnByGame = isDrawnByGame;
            this.canCastTint = canCastTint;
            this.entityId = entityId;
            this.type = type;
            this.renderState = renderState;
            this.submit = submit;
        }

        public boolean castsTint() {
            return castsTint;
        }

        public boolean hasDraws() {
            return hasSolidDraws || hasTranslucentDraws;
        }

        public boolean hasDraws(boolean translucent) {
            return translucent ? hasTranslucentDraws : hasSolidDraws;
        }

        private void onDrawAdded(EntityBatch batch) {
            if (batch.key.isTranslucent()) {
                hasTranslucentDraws = true;
            } else {
                hasSolidDraws = true;
            }

            castsTint = castsTint || batch.key.castsTint();
        }

        /** Block entities have a switch of their own, which decides whether they are here at all. */
        public boolean castsInSkyLight() {
            return entityId == NO_ENTITY || LightingSettings.entityShadowsInSkyLight;
        }

        public boolean castsInBlockLight() {
            return entityId == NO_ENTITY || LightingSettings.entityShadowsInBlockLight;
        }

        public boolean isReachedBy(RaytracedLight light) {
            return CubeShadowProjection.isInRadius(
                    light.info.radius(),
                    bounds.minX - light.x,
                    bounds.minY - light.y,
                    bounds.minZ - light.z,
                    bounds.maxX - light.x,
                    bounds.maxY - light.y,
                    bounds.maxZ - light.z);
        }

        /** See {@link CubeShadowProjection#facesOf}. */
        public int facesSeenFrom(RaytracedLight light) {
            return CubeShadowProjection.facesOf(
                    bounds.minX - light.x,
                    bounds.minY - light.y,
                    bounds.minZ - light.z,
                    bounds.maxX - light.x,
                    bounds.maxY - light.y,
                    bounds.maxZ - light.z);
        }
    }

    /** Reads the models of a frame while they are still in main memory. */
    @FunctionalInterface
    public interface ModelReader {
        /** Some of the {@code batches} can be empty. Vertices are relative to {@code camera}. */
        void read(Collection<EntityBatch> batches, Vec3 camera);
    }

    /** One of the game's feature renderers, with what it has to build for the current entry. */
    private static final class ModelBuilder {
        final RenderTypeFeatureRenderer<?> renderer;
        final List<SubmitNode> submits = new ArrayList<>();

        ModelBuilder(RenderTypeFeatureRenderer<?> renderer) {
            this.renderer = renderer;
        }
    }

    /** One of several parts that can be in the same place, with where it is in its batch. */
    record StackedPart(EntityBatch batch, int part) {
    }

    /** The game has drawn most of these before in this frame, but not all, and never twice. */
    private static final Offenders<Object> offenders = new Offenders<>(
            "nothing of its kind casts shadows or is lit by the mod until resources are reloaded", EntityGeometry::describe);

    private static @Nullable StagedVertexBuffer stagedVertices;
    private static SubmitNodeStorage storage = new SubmitNodeStorage();
    private static final Map<FeatureRendererType<?>, ModelBuilder> buildersByType = new LinkedHashMap<>();
    private static final List<ModelBuilder> builders;

    static {
        buildersByType.put(ModelFeatureRenderer.TYPE, new ModelBuilder(new ModelFeatureRenderer()));
        buildersByType.put(BlockModelFeatureRenderer.TYPE, new ModelBuilder(new BlockModelFeatureRenderer()));
        buildersByType.put(ItemFeatureRenderer.TYPE, new ModelBuilder(new ItemFeatureRenderer()));
        buildersByType.put(MovingBlockFeatureRenderer.TYPE, new ModelBuilder(new MovingBlockFeatureRenderer()));
        buildersByType.put(CustomFeatureRenderer.TYPE, new ModelBuilder(new CustomFeatureRenderer()));
        builders = List.copyOf(buildersByType.values());
    }

    private static final Counter MODELS_BUILT = Counter.of("entities.shared_geometry.built_again");
    private static final Counter MODELS_SHARED = Counter.of("entities.shared_geometry.taken_from_game");

    static {
        DrawnModels.readWith(EntityGeometry::buildBeside);
    }

    private static boolean isBuilt;
    private static boolean hasVertices;
    /** Whether anything built here, and not by the game, has vertices to upload. */
    private static boolean hasOwnVertices;
    private static boolean isUploaded;
    /** The game's own models of this frame, and what they are in on the graphics card, which the game forgets once it has drawn them. */
    private static @Nullable StagedVertexBuffer gameBuffer;
    private static @Nullable GpuBuffer gameVertices;
    private static @Nullable ModelReader reader;
    private static Vec3 camera = Vec3.ZERO;

    private static List<Entry> entries = List.of();

    private static final Map<EntityBatch.Key, EntityBatch> batchesByKey = new HashMap<>();
    private static final Comparator<EntityBatch> BY_FORMAT = Comparator.comparingInt(batch -> System.identityHashCode(batch.key.format()));
    private static List<EntityBatch> batches = List.of();
    private static final List<StackedPart> stackedParts = new ArrayList<>();

    // what is known about render types and pipelines, of which there are only as many as the game and mods define
    private static final Map<String, Boolean> litRenderTypes = new HashMap<>();
    private static final Map<RenderPipeline, Boolean> blendedPipelines = new IdentityHashMap<>();

    // kept for the next frame
    private static final IntOpenHashSet extractedEntities = new IntOpenHashSet();
    private static final LongOpenHashSet extractedBlockEntities = new LongOpenHashSet();

    // debug info
    private static int lastEntryCount;

    private EntityGeometry() {
    }

    public static List<Entry> getEntries() {
        return entries;
    }

    /**
     * Everything there is to draw of {@link #getEntries}, those with the same vertex format next to each other. A pipeline
     * only fits one format, so whoever draws them asks for another with {@link #usePipeline} whenever the format changes.
     */
    public static List<EntityBatch> getBatches() {
        return batches;
    }

    /** Of everything on screen, in the order that the game draws them in, so that later ones are on top. */
    static List<StackedPart> getStackedParts() {
        return stackedParts;
    }

    public static int getLastEntryCount() {
        return lastEntryCount;
    }

    /** Sets who gets to see all models from now on. Null for nobody. */
    public static void readWith(@Nullable ModelReader reader) {
        EntityGeometry.reader = reader;
        DrawnModels.readInMainMemory(reader != null);
    }

    private static String describe(Object type) {
        return switch (type) {
            case EntityType<?> entityType -> "The renderer of the entity " + EntityType.getKey(entityType);
            case BlockEntityType<?> blockEntityType -> "The renderer of the block entity " + BuiltInRegistries.BLOCK_ENTITY_TYPE.getKey(blockEntityType);
            default -> type.toString();
        };
    }

    private static StagedVertexBuffer vertices() {
        if (stagedVertices == null) {
            stagedVertices = new StagedVertexBuffer(() -> "Lightwork lighting entities", 1 << 20);
        }

        return stagedVertices;
    }

    /**
     * Takes over what the game extracted, and adds what is close enough to cast a shadow into view but isn't on screen
     * itself. What isn't drawn wherever the camera turns has no shadow either, see {@link EntityVisibility}. {@code reach} tells
     * for a box if any light that casts entity shadows could reach it, with a shadow that can be seen. Entities on screen that are closer than
     * {@code litDistance} are wanted anyway.
     */
    public static void extract(Vec3 camera, int searchDistance, int litDistance, Reach reach) {
        entries = List.of();
        isBuilt = false;
        DrawnModels.endFrame();
        EntityGeometry.camera = camera;

        if (searchDistance <= 0 && litDistance <= 0) {
            return;
        }

        List<Entry> found = new ArrayList<>();

        if (LightingSettings.entityShadowsEnabled) {
            extractEntities(camera, searchDistance, litDistance, reach, found);
        }

        if (LightingSettings.blockEntityShadowsEnabled) {
            extractBlockEntities(camera, searchDistance, reach, found);
        }

        if (found.size() > MAX_ENTRIES) {
            found.sort(BY_IMPORTANCE);
            found = new ArrayList<>(found.subList(0, MAX_ENTRIES));
        }

        entries = found;

        for (int index = 0; index < entries.size(); index++) {
            Entry entry = entries.get(index);
            entry.index = index;

            if (entry.isDrawnByGame) {
                DrawnModels.ask(entry.renderState);
            }
        }
    }

    private static void extractEntities(Vec3 camera, int searchDistance, int litDistance, Reach reach, List<Entry> output) {
        Minecraft minecraft = Minecraft.getInstance();
        ClientLevel level = minecraft.level;

        if (level == null) {
            return;
        }

        EntityRenderDispatcher dispatcher = minecraft.levelRenderer.entityRenderDispatcher();
        extractedEntities.clear();

        for (EntityRenderState state : levelRenderState(minecraft).entityRenderStates) {
            int entityId = ((EntityRenderStateExt) state).lightwork$getEntityId();
            extractedEntities.add(entityId);
            addEntity(state, !EntityVisibility.isDrawnForShadow(entityId), true, camera, litDistance, reach, output);
        }

        TickRateManager tickRateManager = level.tickRateManager();

        for (Entity entity : level.entitiesForRendering()) {
            if (extractedEntities.contains(entity.getId())
                    || entity.isSpectator()
                    || !EntityVisibility.castsShadowUnseen(entity, camera)
                    || entity.distanceToSqr(camera) > searchDistance * searchDistance
                    || !reach.reaches(entity.getBoundingBox().inflate(0.5), false)) {
                continue;
            }

            float partialTick = minecraft.getDeltaTracker().getGameTimeDeltaPartialTick(!tickRateManager.isEntityFrozen(entity));

            if (offenders.contains(entity.getType())) {
                continue;
            }

            try {
                addEntity(dispatcher.extractEntity(entity, partialTick), false, false, camera, litDistance, reach, output);
            } catch (Throwable problem) {
                offenders.onFailure(entity.getType(), problem);
            }
        }
    }

    private static void addEntity(EntityRenderState state, boolean isVisible, boolean isDrawnByGame, Vec3 camera, int litDistance, Reach reach, List<Entry> output) {
        if (offenders.contains(state.entityType)) {
            return;
        }

        int entityId = ((EntityRenderStateExt) state).lightwork$getEntityId();

        if (entityId == NO_ENTITY && state.boundingBoxWidth == 0.0F && state.boundingBoxHeight == 0.0F) {
            // Entity Culling puts one of these, with no more than a name, in the place of what it hides
            return;
        }

        double halfWidth = state.boundingBoxWidth / 2.0 + 0.5;
        AABB bounds = new AABB(
                state.x - halfWidth,
                state.y - 0.5,
                state.z - halfWidth,
                state.x + halfWidth,
                state.y + state.boundingBoxHeight + 0.5,
                state.z + halfWidth);

        if (!reach.reaches(bounds, isVisible) && !(isVisible && bounds.distanceToSqr(camera) <= litDistance * litDistance)) {
            return;
        }

        Minecraft minecraft = Minecraft.getInstance();
        LevelRenderState levelState = levelRenderState(minecraft);
        EntityRenderDispatcher dispatcher = minecraft.levelRenderer.entityRenderDispatcher();
        // skins are drawn as translucent too, but hardly ever are
        boolean canCastTint = !(state instanceof AvatarRenderState);

        output.add(new Entry(bounds, isVisible, isDrawnByGame, canCastTint, entityId, state.entityType, state, (poseStack, storage) -> dispatcher.submit(
                state, levelState.cameraRenderState, state.x - camera.x, state.y - camera.y, state.z - camera.z, poseStack, storage)));
    }

    private static void extractBlockEntities(Vec3 camera, int searchDistance, Reach reach, List<Entry> output) {
        Minecraft minecraft = Minecraft.getInstance();
        ClientLevel level = minecraft.level;

        if (level == null) {
            return;
        }

        BlockEntityRenderDispatcher dispatcher = minecraft.levelRenderer.blockEntityRenderDispatcher();
        extractedBlockEntities.clear();

        for (BlockEntityRenderState state : levelRenderState(minecraft).blockEntityRenderStates) {
            extractedBlockEntities.add(state.blockPos.asLong());
            addBlockEntity(state, true, camera, reach, output);
        }

        float partialTick = minecraft.getDeltaTracker().getGameTimeDeltaPartialTick(false);
        BlockPos center = BlockPos.containing(camera);

        for (int chunkX = (center.getX() - searchDistance) >> 4; chunkX <= (center.getX() + searchDistance) >> 4; chunkX++) {
            for (int chunkZ = (center.getZ() - searchDistance) >> 4; chunkZ <= (center.getZ() + searchDistance) >> 4; chunkZ++) {
                LevelChunk chunk = level.getChunkSource().getChunkNow(chunkX, chunkZ);

                if (chunk == null) {
                    continue;
                }

                for (Map.Entry<BlockPos, BlockEntity> entry : chunk.getBlockEntities().entrySet()) {
                    BlockPos pos = entry.getKey();

                    if (extractedBlockEntities.contains(pos.asLong())
                            || pos.distToCenterSqr(camera) > searchDistance * searchDistance
                            || !reach.reaches(new AABB(pos).inflate(1.0), false)) {
                        continue;
                    }

                    extractBlockEntity(dispatcher, entry.getValue(), partialTick, camera, reach, output);
                }
            }
        }
    }

    private static void extractBlockEntity(BlockEntityRenderDispatcher dispatcher, BlockEntity blockEntity, float partialTick, Vec3 camera, Reach reach, List<Entry> output) {
        BlockEntityRenderer<BlockEntity, BlockEntityRenderState> renderer = dispatcher.getRenderer(blockEntity);

        if (renderer == null || offenders.contains(blockEntity.getType())) {
            return;
        }

        try {
            BlockEntityRenderState state = dispatcher.tryExtractRenderState(blockEntity, partialTick, null, renderer.shouldRenderOffScreen());

            if (state == null && IS_ENTITY_CULLING_LOADED) {
                state = extractHidden(renderer, blockEntity, partialTick, camera);
            }

            if (state != null) {
                addBlockEntity(state, false, camera, reach, output);
            }
        } catch (Throwable problem) {
            offenders.onFailure(blockEntity.getType(), problem);
        }
    }

    /**
     * As the dispatcher does it, which Entity Culling has skip everything that isn't in view. Not for everyone, as other mods
     * leave out block entities there that are part of the terrain.
     */
    private static @Nullable BlockEntityRenderState extractHidden(BlockEntityRenderer<BlockEntity, BlockEntityRenderState> renderer, BlockEntity blockEntity, float partialTick, Vec3 camera) {
        if (!blockEntity.hasLevel() || !blockEntity.getType().isValid(blockEntity.getBlockState()) || !renderer.shouldRender(blockEntity, camera)) {
            return null;
        }

        BlockEntityRenderState state = renderer.createRenderState();
        renderer.extractRenderState(blockEntity, state, partialTick, camera, null);
        return state;
    }

    private static void addBlockEntity(BlockEntityRenderState state, boolean isVisible, Vec3 camera, Reach reach, List<Entry> output) {
        BlockPos pos = state.blockPos;
        AABB bounds = new AABB(pos).inflate(1.0);

        if (!reach.reaches(bounds, isVisible) || offenders.contains(state.blockEntityType)) {
            return;
        }

        Minecraft minecraft = Minecraft.getInstance();
        LevelRenderState levelState = levelRenderState(minecraft);
        BlockEntityRenderDispatcher dispatcher = minecraft.levelRenderer.blockEntityRenderDispatcher();

        output.add(new Entry(bounds, isVisible, isVisible, true, NO_ENTITY, state.blockEntityType, state, (poseStack, storage) -> {
            poseStack.pushPose();
            poseStack.translate(pos.getX() - camera.x, pos.getY() - camera.y, pos.getZ() - camera.z);
            dispatcher.submit(state, poseStack, storage, levelState.cameraRenderState);
            poseStack.popPose();
        }));
    }

    private static LevelRenderState levelRenderState(Minecraft minecraft) {
        return minecraft.gameRenderer.gameRenderState().levelRenderState;
    }

    /** Uploads the models of everything extracted. Outside of render passes, after the game has uploaded its own. */
    public static void build() {
        if (!isBuilt) {
            buildModels();
        }

        if (entries.isEmpty()) {
            return;
        }

        // the game's buffer can't upload draws that are all empty
        if (hasOwnVertices) {
            vertices().upload();
            isUploaded = true;
        }

        finishBatches();
    }

    /** While the game's models, in its {@code buffer}, are still in main memory. */
    private static void buildBeside(StagedVertexBuffer buffer) {
        if (!isBuilt) {
            buffer.finishLastVertexBuilder();
            gameBuffer = buffer;
            buildModels();
        }
    }

    private static void buildModels() {
        isBuilt = true;

        if (entries.isEmpty()) {
            return;
        }

        hasVertices = true;
        hasOwnVertices = false;

        Minecraft minecraft = Minecraft.getInstance();
        FeatureFrameContext context = new FeatureFrameContext(
                minecraft.gameRenderer.gameRenderState().optionsRenderState,
                minecraft.font,
                minecraft.getModelManager().getBlockStateModelSet(),
                minecraft.getBlockColors(),
                minecraft.getTextureManager(),
                minecraft.getAtlasManager(),
                minecraft.gameRenderer.lightmap(),
                vertices());
        PoseStack poseStack = new PoseStack();

        for (ModelBuilder builder : builders) {
            builder.renderer.beginPrepare(context);
        }

        List<DrawnModels.Part> own = new ArrayList<>();

        for (Entry entry : entries) {
            List<DrawnModels.Part> drawn = DrawnModels.partsOf(entry.renderState);

            if (drawn != null) {
                MODELS_SHARED.add();
                addParts(entry, drawn, true);

                if (CheckMode.isOn()) {
                    compareWithOwn(context, poseStack, entry, drawn);
                }
            } else if (buildModels(context, poseStack, entry, (renderType, draw) -> own.add(new DrawnModels.Part(renderType, draw, 0, EntityBatch.WHOLE_DRAW)))) {
                // a model can come out with nothing in it, such as a mob that is wholly hidden
                vertices().finishLastVertexBuilder();
                own.removeIf(part -> part.draw().isEmpty());
                hasOwnVertices |= !own.isEmpty();
                addParts(entry, own, false);
                own.clear();
                MODELS_BUILT.add();
            } else {
                discard();
                return;
            }
        }

        for (ModelBuilder builder : builders) {
            builder.renderer.finishPrepare(context);
        }

        if (reader != null) {
            vertices().finishLastVertexBuilder();
            reader.read(batchesByKey.values(), camera);
        }
    }

    /** Builds a model that the game has built as well, only to see if both are the same. */
    private static void compareWithOwn(FeatureFrameContext context, PoseStack poseStack, Entry entry, List<DrawnModels.Part> drawn) {
        CheckMode.compare(EntityRows.SHARED_GEOMETRY, describe(entry.type), readModel(entry, drawn), () -> {
            List<DrawnModels.Part> own = new ArrayList<>();
            buildModels(context, poseStack, entry, (renderType, draw) -> own.add(new DrawnModels.Part(renderType, draw, 0, EntityBatch.WHOLE_DRAW)));
            vertices().finishLastVertexBuilder();
            return readModel(entry, own);
        }, ModelBytes::isSame);
    }

    private static ModelBytes readModel(Entry entry, List<DrawnModels.Part> parts) {
        ModelBytes bytes = new ModelBytes();

        for (DrawnModels.Part part : parts) {
            EntityBatch.Key key = keyOf(entry, part, false, false);

            if (key != null) {
                bytes.add(key, part.draw(), part.firstVertex(), part.vertexCount());
            }
        }

        return bytes;
    }

    /**
     * Hands every draw it makes to {@code output}. Returns false if that failed, now or for something else of its kind
     * before.
     */
    private static boolean buildModels(
            FeatureFrameContext context, PoseStack poseStack, Entry entry, BiConsumer<PreparedRenderType, StagedVertexBuffer.Draw> output) {
        if (offenders.contains(entry.type)) {
            return false;
        }

        try {
            entry.submit.accept(poseStack, storage);

            storage.drainPhases(phase -> phase.sortInto((submit, translucent) -> {
                ModelBuilder builder = buildersByType.get(submit.featureType());

                if (builder != null) {
                    builder.submits.add(submit);
                }
            }));

            for (ModelBuilder builder : builders) {
                if (!builder.submits.isEmpty()) {
                    prepare(context, builder, output);
                }
            }

            return true;
        } catch (Throwable problem) {
            offenders.onFailure(entry.type, problem);
            return false;
        }
    }

    /**
     * After an error in one of the models, which can leave half a vertex behind that the next one would go on with. Costs one
     * frame without any, as the offender is left out of the following ones.
     */
    private static void discard() {
        entries = List.of();
        batchesByKey.clear();
        stackedParts.clear();
        builders.forEach(builder -> builder.submits.clear());
        storage = new SubmitNodeStorage();
        close();
    }

    @SuppressWarnings("unchecked")
    private static void prepare(FeatureFrameContext context, ModelBuilder builder, BiConsumer<PreparedRenderType, StagedVertexBuffer.Draw> output) {
        RenderTypeFeatureRenderer<SubmitNode> renderer = (RenderTypeFeatureRenderer<SubmitNode>) builder.renderer;
        renderer.prepareGroup(context, builder.submits, false);

        RenderTypeFeatureRenderer.Group group = renderer.groups.getLast();

        for (int i = 0; i < group.draws.size(); i++) {
            // one of its own for every entry
            output.accept(group.drawRenderTypes.get(i), group.draws.get(i));
        }

        renderer.groups.clear();
        builder.submits.clear();
    }

    private static void addParts(Entry entry, List<DrawnModels.Part> parts, boolean isFromGame) {
        boolean isStacked = hasLayers(entry, parts);

        for (DrawnModels.Part part : parts) {
            addPart(entry, part, isFromGame, isStacked);
        }
    }

    /** Whether some of it can be in the same place. Models don't say so, but it takes several parts, except for flat items. */
    private static boolean hasLayers(Entry entry, List<DrawnModels.Part> parts) {
        if (!entry.isVisible) {
            return false;
        }

        int solidParts = 0;

        for (DrawnModels.Part part : parts) {
            PreparedRenderType renderType = part.renderType();

            if (isLit(renderType, part.draw()) && (isPainted(renderType) || !isBlended(renderType))) {
                solidParts += renderType.name().startsWith(ITEM_RENDER_TYPE) ? 2 : 1;
            }
        }

        return solidParts > 1;
    }

    private static boolean isPainted(PreparedRenderType renderType) {
        return renderType.name().equals(PAINTED_RENDER_TYPE);
    }

    private static void addPart(Entry entry, DrawnModels.Part part, boolean isFromGame, boolean isStacked) {
        EntityBatch.Key key = keyOf(entry, part, isFromGame, isStacked);

        if (key == null) {
            return;
        }

        EntityBatch batch = batchesByKey.get(key);

        if (batch == null) {
            batch = new EntityBatch(key);
            batchesByKey.put(key, batch);
        }

        if (key.layers() != EntityBatch.Layers.NONE) {
            stackedParts.add(new StackedPart(batch, batch.size()));
        }

        batch.add(entry, part.draw(), part.firstVertex(), part.vertexCount());
        entry.onDrawAdded(batch);
    }

    /** Null for what is neither lit nor casts shadows. */
    private static EntityBatch.@Nullable Key keyOf(Entry entry, DrawnModels.Part part, boolean isFromGame, boolean isStacked) {
        PreparedRenderType renderType = part.renderType();
        StagedVertexBuffer.Draw draw = part.draw();
        PreparedRenderType.Texture texture = baseTexture(renderType);

        if (texture == null || !isLit(renderType, draw)) {
            return null;
        }

        boolean isBlended = isBlended(renderType);
        boolean isPainted = isPainted(renderType);
        EntityBatch.Layers layers = !isStacked || isBlended && !isPainted ? EntityBatch.Layers.NONE
                : isPainted ? EntityBatch.Layers.PAINTED : EntityBatch.Layers.STACKED;
        return new EntityBatch.Key(draw.format, texture.textureView(), texture.sampler(), isBlended && layers != EntityBatch.Layers.PAINTED,
                isBlended && entry.canCastTint, isFromGame, layers);
    }

    /** Textures and skins come and go, so batches that nothing used this time are not kept. */
    private static void finishBatches() {
        batchesByKey.values().removeIf(batch -> batch.size() == 0);
        gameVertices = gameBuffer == null ? null : gameBuffer.currentVertexBuffer;
        batches = new ArrayList<>(batchesByKey.values());
        batches.sort(BY_FORMAT);
        batches.forEach(EntityBatch::onUploaded);
        // models that the game sorts by distance bring their own indices, but here all are drawn with the shared ones
        QuadIndices.upload();
    }

    private static PreparedRenderType.@Nullable Texture baseTexture(PreparedRenderType renderType) {
        for (PreparedRenderType.Texture texture : renderType.textures()) {
            if (texture.name().equals("Sampler0")) {
                return texture;
            }
        }

        return null;
    }

    private static boolean isBlended(PreparedRenderType renderType) {
        RenderPipeline pipeline = renderType.pipelineProvider().apply(null);

        if (pipeline == null) {
            return true;
        }

        Boolean isBlended = blendedPipelines.get(pipeline);

        if (isBlended == null) {
            isBlended = hasBlending(pipeline);
            blendedPipelines.put(pipeline, isBlended);
        }

        return isBlended;
    }

    private static boolean hasBlending(RenderPipeline pipeline) {
        for (ColorTargetState target : pipeline.getColorTargetStates()) {
            if (target != null && target.blendFunction().isPresent()) {
                return true;
            }
        }

        return false;
    }

    private static boolean isLit(PreparedRenderType renderType, StagedVertexBuffer.Draw draw) {
        if (draw.primitiveTopology != PrimitiveTopology.QUADS || !draw.format.contains("Position") || !draw.format.contains("UV0")) {
            return false;
        }

        Boolean isLit = litRenderTypes.get(renderType.name());

        if (isLit == null) {
            isLit = IGNORED_RENDER_TYPES.stream().noneMatch(renderType.name()::contains) && !isOnlyShimmer(renderType);
            litRenderTypes.put(renderType.name(), isLit);
        }

        return isLit;
    }

    /** What is laid over trimmed armour and shields with a pattern, whose own model comes separately. */
    public static boolean isOnlyShimmer(PreparedRenderType renderType) {
        return renderType.name().contains("glint") && renderType.textures().stream().noneMatch(texture -> texture.name().equals(SHIMMER_TEXTURE));
    }

    /** Has to follow the pipeline, whose vertex format decides how they are read. */
    static void bindVertices(RenderPass pass, boolean isFromGame) {
        GpuBuffer buffer = isFromGame ? gameVertices : vertices().currentVertexBuffer;

        if (buffer != null) {
            pass.setVertexBuffer(0, buffer.slice());
        }
    }

    /**
     * Sets a pipeline and binds the indices for it, which is enough for all batches in a row that have its vertex format. Every
     * draw is a list of quads from the start of the shared indices. The batches bind their vertices themselves.
     * Returns false if it doesn't work on this device, in which case those have to be left out.
     */
    public static boolean usePipeline(RenderPass pass, RenderPipeline pipeline) {
        if (!LightPipelines.use(pass, pipeline)) {
            return false;
        }

        QuadIndices.bind(pass);
        return true;
    }

    /** After the last draw of the frame. */
    public static void endFrame() {
        lastEntryCount = entries.size();
        entries = List.of();
        batches = List.of();
        stackedParts.clear();
        batchesByKey.values().forEach(EntityBatch::clear);
        DrawnModels.endFrame();
        gameBuffer = null;
        gameVertices = null;

        if (isUploaded) {
            vertices().endFrame();
        } else if (hasVertices) {
            // nothing else gives back the memory of what was never uploaded
            close();
        }

        hasVertices = false;
        isUploaded = false;
    }

    /** Lets go of the textures that batches were made for. Everything else is only kept for a frame. */
    public static void stop() {
        batchesByKey.clear();
        stackedParts.clear();
    }

    /** Whether the models of an {@link EntityType} failed before, so that it has no shadows and light from here. */
    public static boolean isLeftOut(EntityType<?> type) {
        return offenders.contains(type);
    }

    /** Mods can load other models with other resources. */
    public static void retry() {
        offenders.clear();
    }

    public static void close() {
        if (stagedVertices != null) {
            stagedVertices.close();
            stagedVertices = null;
        }
    }
}
