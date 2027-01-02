package com.thenathe.lightwork.mixin.render;

import com.thenathe.lightwork.api.VulkanOnly;
import com.thenathe.lightwork.render.api.RenderFeatureStatus;
import com.thenathe.lightwork.render.feature.lightpost.LightPost;
import com.thenathe.lightwork.render.feature.shapes.LayerShapes;
import com.thenathe.lightwork.resources.FormerNamesPack;
import java.util.List;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.Executor;
import net.minecraft.server.packs.PackResources;
import net.minecraft.server.packs.resources.ReloadInstance;
import net.minecraft.server.packs.resources.ReloadableResourceManager;
import net.minecraft.util.Unit;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.ModifyVariable;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * A resource reload compiles every shader again, so shader compile failures from before it are
 * forgotten as it starts: removing a resource pack that broke an include brings the feature back.
 * Trim palettes read for the enchantment outline's colours are forgotten too. Packs made for Lightwork's
 * former namespaces are read as if they used the present one.
 */
@Mixin(ReloadableResourceManager.class)
abstract class ReloadableResourceManagerMixin {
    /** Ahead of everything else that looks at the packs here. */
    @ModifyVariable(method = "createReload", at = @At("HEAD"), argsOnly = true, order = 500)
    private List<PackResources> lightwork$readFormerNames(List<PackResources> resourcePacks) {
        return FormerNamesPack.read(resourcePacks);
    }

    @Inject(method = "createReload", at = @At("HEAD"))
    private void lightwork$forgetCompileFailures(Executor backgroundExecutor, Executor mainThreadExecutor,
                                                  CompletableFuture<Unit> initialTask, List<PackResources> resourcePacks,
                                                  CallbackInfoReturnable<ReloadInstance> info) {
        if (VulkanOnly.switchedOff()) {
            return;
        }
        RenderFeatureStatus.clearCompileFailures();
        LightPost.get().markers().forgetPalettes();
        LayerShapes.forget();
        LightPost.get().menuOutlines().forgetGlows();
    }
}
