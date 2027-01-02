package com.thenathe.litelights.render.feature.farterrain.seed;

import java.util.ArrayList;
import java.util.List;
import net.minecraft.core.Holder;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.level.biome.BiomeResolver;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.BlockColumn;
import net.minecraft.world.level.levelgen.NoiseColumn;
import net.minecraft.world.level.levelgen.RandomState;
import net.minecraft.world.level.levelgen.densityfunction.DensitySamplerSet;
import net.minecraft.world.level.levelgen.densityfunction.DensityVolume;
import net.minecraft.world.level.levelgen.material.MaterialRuleContext;
import net.minecraft.world.level.levelgen.material.MaterialSystem;
import net.minecraft.world.level.levelgen.material.rule.ConditionRule;
import net.minecraft.world.level.levelgen.material.rule.MaterialRule;
import net.minecraft.world.level.levelgen.material.rule.OreVeinRule;
import net.minecraft.world.level.levelgen.material.rule.SequenceRule;
import org.jspecify.annotations.Nullable;

/**
 * The game's material rule context and surface extensions, as its terrain step uses them, so the
 * predicted surface runs the dimension's own rules, any mod's rule types included, exactly as real
 * generation does. Up to 26.3 these were package-private and reached by method handles; 26.4 made
 * them public.
 */
final class MaterialContexts {
    private MaterialContexts() {
    }

    /**
     * The dimension's rule without its ore veins, whoever's they are. They come before every other rule in
     * the overworld, so each block asks their noise first, and all they do is put granite, tuff and ore
     * in place of the rock, in patches: no block becomes solid or empty by them. What far away is left of
     * that are a few blocks of a cliff's foot or the sea's bed in another grey.
     */
    static MaterialRule withoutOreVeins(MaterialRule rule) {
        MaterialRule rest = leaveOutOreVeins(rule);
        return rest == null ? rule : rest;
    }

    /** Null where nothing is left of the rule. Kinds of rule the game hasn't got are left as they are. */
    private static @Nullable MaterialRule leaveOutOreVeins(MaterialRule rule) {
        return switch (rule) {
            case OreVeinRule vein -> null;
            case MaterialRule.HolderHolder(Holder<MaterialRule> held) -> leaveOutOreVeins(held.value());
            case SequenceRule(List<MaterialRule> sequence) -> {
                List<MaterialRule> rest = new ArrayList<>(sequence.size());
                for (MaterialRule part : sequence) {
                    MaterialRule left = leaveOutOreVeins(part);
                    if (left != null) {
                        rest.add(left);
                    }
                }
                yield rest.isEmpty() ? null : new SequenceRule(rest);
            }
            case ConditionRule condition -> {
                MaterialRule then = leaveOutOreVeins(condition.thenRun());
                yield then == null ? null : new ConditionRule(condition.ifTrue(), then);
            }
            default -> rule;
        };
    }

    static MaterialRuleContext create(MaterialSystem system, RandomState randomState, DensityVolume expectedVolume, DensitySamplerSet samplers,
                                      BiomeResolver biomes) {
        return new MaterialRuleContext(system, randomState, expectedVolume, samplers, biomes, null);
    }

    static void updateXZ(MaterialRuleContext context, int blockX, int blockZ, int gradientX, int gradientZ) {
        context.updateXZ(blockX, blockZ, gradientX, gradientZ);
    }

    static void updateY(MaterialRuleContext context, int stoneDepthAbove, int stoneDepthBelow, int waterHeight, int blockY) {
        context.updateY(stoneDepthAbove, stoneDepthBelow, waterHeight, blockY);
    }

    /**
     * The eroded badlands' pillars, which the game raises in the noise's own column before any
     * material is given (since 26.4): the column's substances are handed to the game's extension as
     * a NoiseColumn, and the rows it makes solid come back as {@code solid}, for the material rules
     * to give them their terracotta bands.
     */
    static void erodedBadlands(MaterialSystem system, BlockState[] blocks, int minY, int blockX, int blockZ, BlockState solid) {
        NoiseColumn column = new NoiseColumn(minY, blocks.length);
        for (int row = 0; row < blocks.length; row++) {
            BlockState state = blocks[row];
            if (state.isAir()) {
                continue;
            }
            if (state.getFluidState().isEmpty()) {
                column.setSolid(minY + row);
            } else {
                column.setFluid(minY + row, state);
            }
        }
        system.surfaceExtensions().extendErodedBadlands(column, blockX, blockZ);
        for (int row = column.topIndexY(); row >= 0; row--) {
            if (blocks[row].isAir() && column.getBlockForIndex(row) == NoiseColumn.SOLID) {
                blocks[row] = solid;
            }
        }
    }

    static void icebergs(MaterialSystem system, int minSurfaceLevel, Biome biome, BlockColumn column, int blockX, int blockZ, int height) {
        system.surfaceExtensions().extendFrozenOcean(minSurfaceLevel, biome, column, blockX, blockZ, height);
    }
}
