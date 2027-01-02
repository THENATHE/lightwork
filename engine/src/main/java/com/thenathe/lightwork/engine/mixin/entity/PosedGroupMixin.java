package com.thenathe.lightwork.engine.mixin.entity;

import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import com.thenathe.lightwork.api.VulkanOnly;
import com.thenathe.lightwork.engine.entity.MobInstancing;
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
    private final List<StagedVertexBuffer.Draw> lightwork$ownDraws = new ArrayList<>();

    @Unique
    private @Nullable RenderType lightwork$lastType;

    @Unique
    private int lightwork$lastIndex;

    @Inject(method = "<init>", at = @At("RETURN"))
    private void lightwork$start(CallbackInfo callback) {
        if (!VulkanOnly.switchedOff()) {
            MobInstancing.startGroup(this);
        }
    }

    @Override
    public int lightwork$drawFor(RenderType renderType, int from) {
        if (!canReorder) {
            return -1;
        }
        if (lightwork$lastType != renderType || lightwork$lastIndex < from) {
            PreparedRenderType prepared = renderType.prepare();
            int index = lightwork$find(prepared, true, from);
            if (index < 0) {
                index = draws.size();
                StagedVertexBuffer.Draw draw = stagedBuffer.appendDraw(renderType.format(), renderType.primitiveTopology());
                draws.add(draw);
                drawRenderTypes.add(prepared);
                lightwork$ownDraws.add(draw);
            }
            lightwork$lastIndex = index;
            lightwork$lastType = renderType;
        }
        return lightwork$lastIndex;
    }

    @Override
    public boolean lightwork$canReorder() {
        return canReorder;
    }

    @Override
    public StagedVertexBuffer.Draw lightwork$draw(int index) {
        return draws.get(index);
    }

    @Override
    public PreparedRenderType lightwork$preparedType(int index) {
        return drawRenderTypes.get(index);
    }

    /** The game must not go on writing in a draw of ours. */
    @ModifyExpressionValue(method = "getOrAddDraw", at = @At(value = "INVOKE", target = "Ljava/util/List;indexOf(Ljava/lang/Object;)I"))
    private int lightwork$skipOwnDraws(int index) {
        return VulkanOnly.switchedOff() || index < 0 || !lightwork$ownDraws.contains(draws.get(index)) ? index : lightwork$find(drawRenderTypes.get(index), false, 0);
    }

    @Unique
    private int lightwork$find(PreparedRenderType prepared, boolean isOurs, int from) {
        for (int i = from; i < draws.size(); i++) {
            if (lightwork$ownDraws.contains(draws.get(i)) == isOurs && drawRenderTypes.get(i).equals(prepared)) {
                return i;
            }
        }
        return -1;
    }
}
