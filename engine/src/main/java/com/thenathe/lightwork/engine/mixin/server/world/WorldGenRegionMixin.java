package com.thenathe.lightwork.engine.mixin.server.world;

import com.llamalad7.mixinextras.injector.ModifyReturnValue;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.thenathe.lightwork.engine.core.Counter;
import com.thenathe.lightwork.engine.world.WorldRows;
import net.minecraft.server.level.WorldGenRegion;
import net.minecraft.world.attribute.EnvironmentAttributeReader;
import net.minecraft.world.attribute.EnvironmentAttributeSystem;
import net.minecraft.world.level.LevelAccessor;
import org.jspecify.annotations.Nullable;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;

/**
 * Every step of every new chunk makes a list of what each biome does to its surroundings, by going through all biomes.
 * Hardly any step reads it. A region belongs to one thread, and what biomes do doesn't change while a server runs.
 */
@Mixin(WorldGenRegion.class)
abstract class WorldGenRegionMixin {
    @Unique
    private static final Counter LIGHTWORK$LEFT_OUT = Counter.of("world.lookups.lists_left_out");
    @Unique
    private static final Counter LIGHTWORK$MADE = Counter.of("world.lookups.lists_made");

    @Unique
    private boolean lightwork$isMissing;
    @Unique
    private @Nullable EnvironmentAttributeSystem lightwork$attributes;

    @WrapOperation(method = "<init>", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/world/attribute/EnvironmentAttributeSystem$Builder;addStaticLayers(Lnet/minecraft/world/level/LevelAccessor;)Lnet/minecraft/world/attribute/EnvironmentAttributeSystem$Builder;"))
    private EnvironmentAttributeSystem.Builder lightwork$waitForNeed(EnvironmentAttributeSystem.Builder builder, LevelAccessor region,
            Operation<EnvironmentAttributeSystem.Builder> original) {
        if (!WorldRows.LOOKUPS.isActive()) {
            return original.call(builder, region);
        }
        lightwork$isMissing = true;
        LIGHTWORK$LEFT_OUT.add();
        return builder;
    }

    @ModifyReturnValue(method = "environmentAttributes", at = @At("RETURN"))
    private EnvironmentAttributeReader lightwork$make(EnvironmentAttributeReader attributes) {
        if (!lightwork$isMissing) {
            return attributes;
        }
        if (lightwork$attributes == null) {
            lightwork$attributes = EnvironmentAttributeSystem.builder().addStaticLayers((WorldGenRegion) (Object) this).build();
            LIGHTWORK$MADE.add();
        }
        return lightwork$attributes;
    }
}
