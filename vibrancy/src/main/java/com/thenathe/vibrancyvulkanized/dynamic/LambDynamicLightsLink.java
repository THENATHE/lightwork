package com.thenathe.vibrancyvulkanized.dynamic;

import dev.lambdaurora.lambdynlights.api.DynamicLightsContext;
import dev.lambdaurora.lambdynlights.api.DynamicLightsInitializer;
import dev.lambdaurora.lambdynlights.api.entity.EntityLightSourceManager;
import dev.lambdaurora.lambdynlights.api.item.ItemLightSourceManager;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.item.ItemStack;

/** The entrypoint that LambDynamicLights calls. The only class that knows its API, and nothing else loads it. */
public final class LambDynamicLightsLink implements DynamicLightsInitializer {
    @Override
    public void onInitializeDynamicLights(DynamicLightsContext context) {
        // what is done with the lights is part of what draws through Sodium
        if (!FabricLoader.getInstance().isModLoaded("sodium")) {
            return;
        }

        ItemLightSourceManager items = context.itemLightSourceManager();
        EntityLightSourceManager entities = context.entityLightSourceManager();

        DynamicLights.follow(new LightLevels() {
            @Override
            public int ofItem(ItemStack stack, boolean isSubmerged) {
                return items.getLuminance(stack, isSubmerged);
            }

            @Override
            public int ofEntity(Entity entity) {
                return entities.getLuminance(entity);
            }
        });
    }
}
