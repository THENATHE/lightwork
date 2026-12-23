package com.thenathe.headroom.mixin.server.world;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.llamalad7.mixinextras.sugar.Local;
import com.thenathe.headroom.core.Counter;
import com.thenathe.headroom.world.structure.IdleTemplates;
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
    private static final Counter HEADROOM$DROPPED = Counter.of("world.structures.pieces_let_go");

    @Shadow
    @Final
    private Map<Identifier, Optional<StructureTemplate>> structureRepository;
    @Shadow
    @Final
    private ResourceManagerTemplateSource resourceManagerSource;

    /** The minute each piece from a data pack was last asked for. */
    @Unique
    private final Map<Identifier, Long> headroom$lastUsed = new ConcurrentHashMap<>();

    @WrapOperation(method = "tryLoad", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/world/level/levelgen/structure/templatesystem/loader/TemplateSource;load(Lnet/minecraft/resources/Identifier;)Ljava/util/Optional;"))
    private Optional<StructureTemplate> headroom$noteSource(TemplateSource source, Identifier id, Operation<Optional<StructureTemplate>> original) {
        Optional<StructureTemplate> template = original.call(source, id);
        if (source == resourceManagerSource && template.isPresent()) {
            headroom$lastUsed.put(id, headroom$minute());
        }
        return template;
    }

    @Inject(method = "get", at = @At("RETURN"))
    private void headroom$noteUse(Identifier id, CallbackInfoReturnable<Optional<StructureTemplate>> callback) {
        Long last = headroom$lastUsed.get(id);
        if (last != null && last != headroom$minute()) {
            headroom$lastUsed.replace(id, headroom$minute());
        }
    }

    @Inject(method = {"store", "remove"}, at = @At("HEAD"))
    private void headroom$keep(CallbackInfo callback, @Local(argsOnly = true) Identifier id) {
        headroom$lastUsed.remove(id);
    }

    @Inject(method = "onResourceManagerReload", at = @At("HEAD"))
    private void headroom$forget(ResourceManager resources, CallbackInfo callback) {
        headroom$lastUsed.clear();
    }

    @Override
    public void headroom$dropIdle() {
        long oldest = headroom$minute() - MINUTES_KEPT;
        headroom$lastUsed.forEach((id, last) -> {
            Optional<StructureTemplate> template = structureRepository.get(id);
            if (last < oldest && template != null && headroom$lastUsed.remove(id, last) && structureRepository.remove(id, template)) {
                HEADROOM$DROPPED.add();
            }
        });
    }

    @Unique
    private static long headroom$minute() {
        return TimeUnit.NANOSECONDS.toMinutes(System.nanoTime());
    }
}
