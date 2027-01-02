package com.thenathe.lightwork.engine.mixin.server.world;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.llamalad7.mixinextras.sugar.Local;
import com.thenathe.lightwork.engine.core.Counter;
import com.thenathe.lightwork.engine.world.structure.IdleTemplates;
import java.util.Map;
import java.util.Optional;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.TimeUnit;
import net.minecraft.resources.Identifier;
import net.minecraft.server.packs.resources.ResourceManager;
import net.minecraft.world.level.levelgen.structure.templatesystem.StructureTemplate;
import net.minecraft.world.level.levelgen.structure.templatesystem.StructureTemplateManager;
import net.minecraft.world.level.levelgen.structure.templatesystem.loader.ResourceManagerTemplateSource;
import net.minecraft.world.level.levelgen.structure.templatesystem.loader.TemplateSource;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * Only pieces that came from a data pack are let go, as they can be read again. What a structure block has stored may be
 * nowhere but here, and a piece from the world's own folder may have changed on the disk.
 */
@Mixin(StructureTemplateManager.class)
abstract class StructureTemplatesMixin implements IdleTemplates {
    @Unique
    private static final Counter LIGHTWORK$DROPPED = Counter.of("world.structures.pieces_let_go");

    @Shadow
    @Final
    private Map<Identifier, Optional<StructureTemplate>> structureRepository;
    @Shadow
    @Final
    private ResourceManagerTemplateSource resourceManagerSource;

    /** The minute each piece from a data pack was last asked for. */
    @Unique
    private final Map<Identifier, Long> lightwork$lastUsed = new ConcurrentHashMap<>();

    @WrapOperation(method = "tryLoad", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/world/level/levelgen/structure/templatesystem/loader/TemplateSource;load(Lnet/minecraft/resources/Identifier;)Ljava/util/Optional;"))
    private Optional<StructureTemplate> lightwork$noteSource(TemplateSource source, Identifier id, Operation<Optional<StructureTemplate>> original) {
        Optional<StructureTemplate> template = original.call(source, id);
        if (source == resourceManagerSource && template.isPresent()) {
            lightwork$lastUsed.put(id, lightwork$minute());
        }
        return template;
    }

    @Inject(method = "get", at = @At("RETURN"))
    private void lightwork$noteUse(Identifier id, CallbackInfoReturnable<Optional<StructureTemplate>> callback) {
        Long last = lightwork$lastUsed.get(id);
        if (last != null && last != lightwork$minute()) {
            lightwork$lastUsed.replace(id, lightwork$minute());
        }
    }

    @Inject(method = {"store", "remove"}, at = @At("HEAD"))
    private void lightwork$keep(CallbackInfo callback, @Local(argsOnly = true) Identifier id) {
        lightwork$lastUsed.remove(id);
    }

    @Inject(method = "onResourceManagerReload", at = @At("HEAD"))
    private void lightwork$forget(ResourceManager resources, CallbackInfo callback) {
        lightwork$lastUsed.clear();
    }

    @Override
    public void lightwork$dropIdle() {
        long oldest = lightwork$minute() - MINUTES_KEPT;
        lightwork$lastUsed.forEach((id, last) -> {
            Optional<StructureTemplate> template = structureRepository.get(id);
            if (last < oldest && template != null && lightwork$lastUsed.remove(id, last) && structureRepository.remove(id, template)) {
                LIGHTWORK$DROPPED.add();
            }
        });
    }

    @Unique
    private static long lightwork$minute() {
        return TimeUnit.NANOSECONDS.toMinutes(System.nanoTime());
    }
}
