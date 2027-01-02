package com.thenathe.lightwork.engine.entity;

import com.thenathe.lightwork.engine.core.EngineCore;
import com.thenathe.lightwork.engine.core.Optimization;
import com.thenathe.lightwork.engine.core.OptimizationGroup;
import com.thenathe.lightwork.engine.core.StandDown;
import java.util.List;

/** How often the models of entities and block entities are worked out, and how they are drawn. */
public final class EntityRows {
    private static final StandDown CRANKSHAFT = StandDown.clashesWith("crankshaft", "CrankShaft", "CrankShaft draws mobs in its own way");

    /** Shadows and lights take the models the game built for its own picture instead of building them again. */
    public static final Optimization SHARED_GEOMETRY = Optimization.onOff("entities.shared_geometry", true)
            .in(OptimizationGroup.ENTITIES)
            .givesWay(CRANKSHAFT)
            .mixins("entity.BufferBuilderAccessor", "entity.DrawAccessor", "entity.FeatureRenderDispatcherMixin", "entity.GroupMixin",
                    "entity.LevelRendererMixin", "entity.RenderTypeFeatureRendererMixin", "entity.StagedVertexBufferAccessor", "entity.SubmitMixin")
            .build();

    /** The limbs of far mobs move in fewer steps. */
    public static final Optimization ANIMATION_THROTTLE = Optimization.onOff("entities.animation_throttle", false)
            .kind(Optimization.Kind.VISUAL)
            .in(OptimizationGroup.ENTITIES)
            .givesWay(CRANKSHAFT)
            .mixins("entity.EntityEventMixin", "entity.LayerAnimationMixin", "entity.ModelAnimationMixin", "entity.PoseDecisionMixin",
                    "entity.PoseHolderMixin")
            .awaitingNumber()
            .build();

    /** The graphics card works out where the corners of mobs are, those of all mobs in one go. */
    public static final Optimization INSTANCING = Optimization.onOff("entities.instancing", true)
            .in(OptimizationGroup.ENTITIES)
            .givesWay(CRANKSHAFT)
            .mixins("entity.PosedBufferAccessor", "entity.PosedCopyMixin", "entity.PosedDrawMixin", "entity.PosedEntitiesMixin", "entity.PosedGroupMixin", "entity.PosedModelMixin",
                    "entity.PosedPartMixin", "entity.PosedSubmitMixin", "entity.PosedUploadMixin")
            .build();

    /** The same for chests, bells and the like. Better Block Entities keeps those that stand still out of this by itself. */
    public static final Optimization BLOCK_ENTITY_INSTANCING = Optimization.onOff("entities.block_entity_instancing", true)
            .in(OptimizationGroup.ENTITIES)
            .givesWay(CRANKSHAFT)
            .mixins("entity.PosedBlockEntitiesMixin")
            .partOf(INSTANCING)
            .build();

    /**
     * Copies the textures of mobs next to each other, so that those of several kinds are drawn together. Only for mobs that
     * are drawn together at all.
     */
    public static final Optimization TEXTURE_ATLAS = Optimization.onOff("entities.texture_atlas", true)
            .in(OptimizationGroup.ENTITIES)
            .givesWay(CRANKSHAFT)
            .mixins("entity.CopyableTextureMixin", "entity.SheetedRenderSetupAccessor", "entity.SheetedRenderTypeAccessor",
                    "entity.SheetedTextureAccessor", "entity.TextureFromFileMixin")
            .partOf(INSTANCING)
            .build();

    /** Rows that change what is drawn, which this mod does on Vulkan only. */
    private static final List<Optimization> DRAWING = List.of(SHARED_GEOMETRY, ANIMATION_THROTTLE, INSTANCING, BLOCK_ENTITY_INSTANCING, TEXTURE_ATLAS);

    private EntityRows() {
    }

    public static void register(EngineCore core) {
        core.register(DRAWING.toArray(Optimization[]::new));
    }

    /** Called once the graphics device is known. */
    public static void useBackend(boolean isVulkan) {
        if (!isVulkan) {
            DRAWING.forEach(row -> row.setUnavailable("only on Vulkan"));
        }
    }
}
