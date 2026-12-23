package com.thenathe.headroom.mixin.entity;

import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import com.thenathe.headroom.entity.MobInstancing;
import com.thenathe.litelights.api.VulkanOnly;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.client.renderer.StagedVertexBuffer;
import net.minecraft.client.renderer.rendertype.PreparedRenderType;
import net.minecraft.client.renderer.rendertype.RenderType;
import org.jspecify.annotations.Nullable;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Gives a group draws of our own next to those the processor fills. */
@Mixin(targets = "net.minecraft.client.renderer.feature.RenderTypeFeatureRenderer$Group")
abstract class PosedGroupMixin implements MobInstancing.Group {
    @Shadow
    @Final
    private StagedVertexBuffer stagedBuffer;

    @Shadow
    @Final
    private boolean canReorder;

    @Shadow
    @Final
    private List<StagedVertexBuffer.Draw> draws;

    @Shadow
    @Final
    private List<PreparedRenderType> drawRenderTypes;

    @Unique
    private final List<StagedVertexBuffer.Draw> headroom$ownDraws = new ArrayList<>();

    @Unique
    private @Nullable RenderType headroom$lastType;

    @Unique
    private StagedVertexBuffer.@Nullable Draw headroom$lastOwnDraw;

    @Inject(method = "<init>", at = @At("RETURN"))
    private void headroom$start(CallbackInfo callback) {
        if (!VulkanOnly.switchedOff()) {
            MobInstancing.startGroup(this);
        }
    }

    @Override
    public StagedVertexBuffer.@Nullable Draw headroom$drawFor(RenderType renderType) {
        if (!canReorder) {
            return null;
        }
        if (headroom$lastType != renderType) {
            PreparedRenderType prepared = renderType.prepare();
            int index = headroom$find(prepared, true);
            if (index < 0) {
                index = draws.size();
                StagedVertexBuffer.Draw draw = stagedBuffer.appendDraw(renderType.format(), renderType.primitiveTopology());
                draws.add(draw);
                drawRenderTypes.add(prepared);
                headroom$ownDraws.add(draw);
            }
            headroom$lastOwnDraw = draws.get(index);
            headroom$lastType = renderType;
        }
        return headroom$lastOwnDraw;
    }

    @Override
    public PreparedRenderType headroom$preparedTypeOf(StagedVertexBuffer.Draw draw) {
        return drawRenderTypes.get(draws.lastIndexOf(draw));
    }

    /** The game must not go on writing in a draw of ours. */
    @ModifyExpressionValue(method = "getOrAddDraw", at = @At(value = "INVOKE", target = "Ljava/util/List;indexOf(Ljava/lang/Object;)I"))
    private int headroom$skipOwnDraws(int index) {
        return VulkanOnly.switchedOff() || index < 0 || !headroom$ownDraws.contains(draws.get(index)) ? index : headroom$find(drawRenderTypes.get(index), false);
    }

    @Unique
    private int headroom$find(PreparedRenderType prepared, boolean isOurs) {
        for (int i = 0; i < draws.size(); i++) {
            if (headroom$ownDraws.contains(draws.get(i)) == isOurs && drawRenderTypes.get(i).equals(prepared)) {
                return i;
            }
        }
        return -1;
    }
}
