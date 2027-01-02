package com.thenathe.lightwork.mixin.shapes;

import com.mojang.blaze3d.vertex.PoseStack;
import com.thenathe.lightwork.api.VulkanOnly;
import com.thenathe.lightwork.render.feature.shapes.LayerShapes;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.entity.player.AvatarRenderer;
import net.minecraft.resources.Identifier;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** The player's own arm in first person. */
@Mixin(AvatarRenderer.class)
abstract class AvatarRendererMixin {
    @Inject(method = "submitHand", at = @At("HEAD"))
    private void lightwork$startSleeve(PoseStack pose, SubmitNodeCollector collector, int light, Identifier skin, ModelPart arm, boolean hasSleeve,
                                        CallbackInfo callback) {
        if (!VulkanOnly.switchedOff()) {
            LayerShapes.startSkin(arm, pose);
        }
    }

    @Inject(method = "submitHand", at = @At("RETURN"))
    private void lightwork$endSleeve(CallbackInfo callback) {
        LayerShapes.end();
    }
}
