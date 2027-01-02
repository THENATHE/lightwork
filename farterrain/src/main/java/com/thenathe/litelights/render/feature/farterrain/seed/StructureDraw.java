package com.thenathe.litelights.render.feature.farterrain.seed;

import java.util.Set;
import net.minecraft.core.Holder;
import net.minecraft.world.level.levelgen.structure.Structure;
import net.minecraft.world.level.levelgen.structure.StructureSet;
import org.jspecify.annotations.Nullable;

/**
 * One of the structures a set may choose, with its weight. A server's set can name structures this
 * game doesn't have: they can't be drawn, but they keep their share of the choice, or every other
 * structure of the set would come out somewhere else than it really is.
 *
 * @param structure the structure, or null where this game doesn't have it
 * @param biomes    the biomes of a structure this game doesn't have, by id; empty for one it has
 */
record StructureDraw(@Nullable Holder<Structure> structure, String name, int weight, Set<String> biomes) {
    static StructureDraw of(StructureSet.StructureSelectionEntry entry) {
        return new StructureDraw(entry.structure(), entry.structure().getRegisteredNameIfPresent().orElse("an unnamed structure"), entry.weight(), Set.of());
    }
}
