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
    private int headroom$lastIndex;

    @Inject(method = "<init>", at = @At("RETURN"))
    private void headroom$start(CallbackInfo callback) {
        if (!VulkanOnly.switchedOff()) {
            MobInstancing.startGroup(this);
        }
    }

    @Override
    public int headroom$drawFor(RenderType renderType, int from) {
        if (!canReorder) {
            return -1;
        }
        if (headroom$lastType != renderType || headroom$lastIndex < from) {
            PreparedRenderType prepared = renderType.prepare();
            int index = headroom$find(prepared, true, from);
            if (index < 0) {
                index = draws.size();
                StagedVertexBuffer.Draw draw = stagedBuffer.appendDraw(renderType.format(), renderType.primitiveTopology());
                draws.add(draw);
                drawRenderTypes.add(prepared);
                headroom$ownDraws.add(draw);
            }
            headroom$lastIndex = index;
            headroom$lastType = renderType;
        }
        return headroom$lastIndex;
    }

    @Override
    public boolean headroom$canReorder() {
        return canReorder;
    }

    @Override
    public StagedVertexBuffer.Draw headroom$draw(int index) {
        return draws.get(index);
    }

    @Override
    public PreparedRenderType headroom$preparedType(int index) {
        return drawRenderTypes.get(index);
    }

    /** The game must not go on writing in a draw of ours. */
    @ModifyExpressionValue(method = "getOrAddDraw", at = @At(value = "INVOKE", target = "Ljava/util/List;indexOf(Ljava/lang/Object;)I"))
    private int headroom$skipOwnDraws(int index) {
        return VulkanOnly.switchedOff() || index < 0 || !headroom$ownDraws.contains(draws.get(index)) ? index : headroom$find(drawRenderTypes.get(index), false, 0);
    }

    @Unique
    private int headroom$find(PreparedRenderType prepared, boolean isOurs, int from) {
        for (int i = from; i < draws.size(); i++) {
            if (headroom$ownDraws.contains(draws.get(i)) == isOurs && drawRenderTypes.get(i).equals(prepared)) {
                return i;
            }
        }
        return -1;
    }
}
