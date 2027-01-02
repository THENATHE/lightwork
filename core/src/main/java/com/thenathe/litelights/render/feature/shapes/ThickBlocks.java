package com.thenathe.litelights.render.feature.shapes;

import com.thenathe.litelights.api.ModelGrowths;
import com.thenathe.litelights.api.ModuleEvents;
import com.thenathe.litelights.api.VulkanOnly;
import com.thenathe.litelights.api.WorkNames;
import com.thenathe.litelights.render.LiteLightsRenderer;
import com.thenathe.litelights.render.RenderSettings;
import com.thenathe.litelights.render.RenderSettingsAccess;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.model.loading.v1.ModelLoadingPlugin;
import net.fabricmc.fabric.api.client.model.loading.v1.ModelModifier;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.block.dispatch.BlockStateModel;
import net.minecraft.core.BlockPos;
import net.minecraft.core.SectionPos;
import net.minecraft.world.level.block.state.BlockState;
import org.jspecify.annotations.Nullable;

/**
 * Wraps the models of the {@link FlatBlock}s, and of what a {@link Growth} can be on, as they load, and has the world built again when one of their rows changes. As
 * it is the game's own model that changes, everything that reads it sees the same shape: chunk meshes, the scene of hardware
 * rays and the block copy of grid rays.
 */
public final class ThickBlocks {
    private static RenderSettings.@Nullable Shapes builtWith;

    private ThickBlocks() {
    }

    /** Before the visual snow, whose wrappers go around these. */
    public static void register() {
        ModelLoadingPlugin.register(context -> {
            if (VulkanOnly.switchedOff()) {
                return;
            }
            context.modifyBlockModelAfterBake().register(ModelModifier.WRAP_PHASE, (model, bake) -> {
                FlatBlock kind = FlatBlock.of(bake.state().getBlock());
                if (kind != null) {
                    return new ThickBlockModel(model, kind);
                }
                return GrowthRules.canGrowFrom(bake.state()) ? new GrowingModel(model) : model;
            });
        });
        ClientTickEvents.END_CLIENT_TICK.register(client ->
            WorkNames.run("Lightwork block shapes", () -> followRows(client, RenderSettingsAccess.current().shapes())));
        ModuleEvents.BLOCK_CHANGED.register(ThickBlocks::onBlockChanged);
        ModelGrowths.setSource(state -> RenderSettingsAccess.current().shapes().extras().isAnyOn() && GrowthRules.canGrowFrom(state));
    }

    /**
     * The game builds the sections again that a changed block is in or right beside. What grows out of a block can go by blocks a
     * little further away, and on a tree by leaves far above.
     */
    private static void onBlockChanged(ClientLevel level, BlockPos pos, BlockState before, BlockState after) {
        if (!RenderSettingsAccess.current().shapes().extras().isAnyOn()) {
            return;
        }
        boolean isOfTree = Trees.isPart(before) || Trees.isPart(after);
        int beside = isOfTree ? Trees.SIDEWAYS + GrowthRules.REACH : GrowthRules.REACH;
        int below = isOfTree ? Trees.HEIGHT + GrowthRules.REACH : GrowthRules.REACH;
        level.setSectionRangeDirty(
            SectionPos.blockToSectionCoord(pos.getX() - beside), SectionPos.blockToSectionCoord(pos.getY() - below), SectionPos.blockToSectionCoord(pos.getZ() - beside),
            SectionPos.blockToSectionCoord(pos.getX() + beside), SectionPos.blockToSectionCoord(pos.getY() + GrowthRules.REACH), SectionPos.blockToSectionCoord(pos.getZ() + beside));
    }

    /** The model a block has with all rows off, for what looks at the picture on it. */
    public static BlockStateModel flat(BlockStateModel model) {
        return model instanceof ThickBlockModel thick ? thick.flat() : model;
    }

    private static void followRows(Minecraft client, RenderSettings.Shapes shapes) {
        if (VulkanOnly.switchedOff() || shapes.equals(builtWith)) {
            return;
        }
        boolean isSame = builtWith == null ? !hasAnyBlock(shapes) : hasSameBlocks(builtWith, shapes);
        builtWith = shapes;
        if (isSame) {
            return;
        }
        LiteLightsRenderer.get().onBlockModelsChanged();
        if (client.level != null && client.gameRenderer.mainCamera() != null) {
            SectionPos camera = SectionPos.of(client.gameRenderer.mainCamera().position());
            int reach = client.options.getEffectiveRenderDistance() + 1;
            client.level.setSectionRangeDirty(camera.x() - reach, client.level.getMinSectionY(), camera.z() - reach,
                camera.x() + reach, client.level.getMaxSectionY(), camera.z() + reach);
        }
    }

    private static boolean hasAnyBlock(RenderSettings.Shapes shapes) {
        return hasThickBlock(shapes) || shapes.extras().isAnyOn();
    }

    private static boolean hasThickBlock(RenderSettings.Shapes shapes) {
        for (FlatBlock kind : FlatBlock.values()) {
            if (kind.isOn(shapes)) {
                return true;
            }
        }
        return false;
    }

    private static boolean hasSameBlocks(RenderSettings.Shapes before, RenderSettings.Shapes after) {
        for (FlatBlock kind : FlatBlock.values()) {
            if (kind.isOn(before) != kind.isOn(after)) {
                return false;
            }
        }
        for (Growth growth : Growth.values()) {
            if (growth.share(before.extras()) != growth.share(after.extras())) {
                return false;
            }
        }
        return before.blockThickness() == after.blockThickness() || !hasThickBlock(after);
    }
}
