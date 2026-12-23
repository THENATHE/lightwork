package com.thenathe.vibrancyvulkanized.dynamic;

import net.minecraft.world.entity.Entity;
import net.minecraft.world.item.ItemStack;

/** How brightly things shine, in levels of light, as far as the mod knows that draws their light. */
public interface LightLevels {
    int ofItem(ItemStack stack, boolean isSubmerged);

    int ofEntity(Entity entity);
}
