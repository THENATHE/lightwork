package com.thenathe.headroom.mixin.server.structure;

import net.minecraft.core.HolderSet;
import net.minecraft.world.level.levelgen.structure.Structure;
import net.minecraft.world.level.storage.loot.functions.ExplorationMapFunction;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

@Mixin(ExplorationMapFunction.class)
public interface ExplorationMapAccessor {
    @Accessor("destination")
    HolderSet<Structure> headroom$destination();

    @Accessor("searchRadius")
    int headroom$searchRadius();

    @Accessor("skipKnownStructures")
    boolean headroom$skipsKnownStructures();
}
