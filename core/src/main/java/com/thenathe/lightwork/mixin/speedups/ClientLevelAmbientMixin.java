package com.thenathe.lightwork.mixin.speedups;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.thenathe.lightwork.api.VulkanOnly;
import com.thenathe.lightwork.engine.client.ClientRows;
import com.thenathe.lightwork.speedups.AmbientParticleCache;
import com.thenathe.lightwork.speedups.SpeedUpCounters;
import java.util.List;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.core.BlockPos;
import net.minecraft.world.attribute.EnvironmentAttribute;
import net.minecraft.world.attribute.EnvironmentAttributeSystem;
import net.minecraft.world.attribute.EnvironmentAttributes;
import net.minecraft.world.level.biome.BiomeResolver;
import org.jspecify.annotations.Nullable;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * Remembers the ambient particles of each biome for the length of one random display tick
 * (speedups.AmbientParticleCache, which says when that gives exactly vanilla's answer). The cache
 * is filled and read only between the start and end of {@code animateTick}, so a call to
 * {@code doAnimateTick} from anywhere else is answered as vanilla would.
 */
@Mixin(ClientLevel.class)
abstract class ClientLevelAmbientMixin {
    @Unique
    private final AmbientParticleCache lightwork$ambientCache = new AmbientParticleCache();
    @Unique
    private @Nullable EnvironmentAttributeSystem lightwork$checkedAttributes;
    @Unique
    private @Nullable BiomeResolver lightwork$ambientResolver;

    @Inject(method = "animateTick", at = @At("HEAD"))
    private void lightwork$startAmbientCache(int centerX, int centerY, int centerZ, CallbackInfo callback) {
        if (VulkanOnly.switchedOff()) {
            return;
        }
        lightwork$ambientResolver = null;
        lightwork$checkedAttributes = null;
        List<?> layers = null;
        if (ClientRows.AMBIENT_PARTICLE_CACHE.isActive()) {
            EnvironmentAttributeSystem attributes = ((ClientLevel) (Object) this).environmentAttributes();
            Object sampler = ((EnvironmentAttributeSystemAccessor) attributes).lightwork$samplers().get(EnvironmentAttributes.AMBIENT_PARTICLES);
            if (sampler instanceof ValueSamplerAccessor valueSampler) {
                layers = valueSampler.lightwork$layers();
                lightwork$checkedAttributes = attributes;
            }
        }
        lightwork$ambientCache.begin(layers, this::lightwork$isSharedBiomeLayer);
    }

    /** A vanilla biome layer reading from the same resolver as any other biome layer of the attribute. */
    @Unique
    private boolean lightwork$isSharedBiomeLayer(Object layer) {
        if (!(layer instanceof BiomeLayerAccessor biomeLayer)) {
            return false;
        }
        BiomeResolver resolver = biomeLayer.lightwork$biomeResolver();
        if (lightwork$ambientResolver == null) {
            lightwork$ambientResolver = resolver;
        }
        return resolver == lightwork$ambientResolver;
    }

    @Inject(method = "animateTick", at = @At("RETURN"))
    private void lightwork$endAmbientCache(int centerX, int centerY, int centerZ, CallbackInfo callback) {
        if (VulkanOnly.switchedOff()) {
            return;
        }
        lightwork$ambientCache.end();
    }

    @WrapOperation(method = "doAnimateTick",
        at = @At(value = "INVOKE",
            target = "Lnet/minecraft/world/attribute/EnvironmentAttributeSystem;getValue(Lnet/minecraft/world/attribute/EnvironmentAttribute;Lnet/minecraft/core/BlockPos;)Ljava/lang/Object;"))
    private Object lightwork$cachedAmbientParticles(EnvironmentAttributeSystem attributes, EnvironmentAttribute<?> attribute, BlockPos pos,
                                                     Operation<Object> original) {
        BiomeResolver resolver = lightwork$ambientResolver;
        if (VulkanOnly.switchedOff() || attribute != EnvironmentAttributes.AMBIENT_PARTICLES || !lightwork$ambientCache.usable()
            || resolver == null || attributes != lightwork$checkedAttributes) {
            return original.call(attributes, attribute, pos);
        }
        if (SpeedUpCounters.counting()) {
            SpeedUpCounters.ambientLookup();
        }
        // The biome layer reads the biome at the floor of the block's centre, which is the block itself.
        Object biome = resolver.getBiome(pos.getX(), pos.getY(), pos.getZ());
        Object cached = lightwork$ambientCache.get(biome);
        if (cached != null) {
            if (SpeedUpCounters.counting()) {
                SpeedUpCounters.ambientFromCache();
            }
            return cached;
        }
        Object value = original.call(attributes, attribute, pos);
        lightwork$ambientCache.put(biome, value);
        return value;
    }
}
