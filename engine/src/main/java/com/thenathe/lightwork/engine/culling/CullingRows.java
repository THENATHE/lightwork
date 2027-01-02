package com.thenathe.lightwork.engine.culling;

import com.thenathe.lightwork.engine.core.EngineCore;
import com.thenathe.lightwork.engine.core.Optimization;
import com.thenathe.lightwork.engine.core.OptimizationGroup;
import com.thenathe.lightwork.engine.core.Probe;
import com.thenathe.lightwork.engine.core.Setting;
import com.thenathe.lightwork.engine.core.StandDown;
import com.thenathe.lightwork.engine.core.Switch;

/**
 * Leaves and mobs that are left out because they are hardly missed. Both ideas are ol1v3's, from Sodium Leaf Culling and
 * Sodium Density Culling, and so are the choices and their numbers. {@link DensityPlan} and {@link DensityTiers} are adapted
 * from the second one's code (MIT).
 */
public final class CullingRows {
    private static final Setting<LeafMode> LEAF_MODE = Setting.choice("culling.leaves.mode", LeafMode.SOLID);
    private static final Setting<DensityMode> DENSITY_MODE = Setting.choice("culling.density.mode", DensityMode.OFF);

    /** More Culling leaves leaves as they are until the player picks one of its modes. */
    private static final StandDown MORE_CULLING = StandDown.to("moreculling", "More Culling")
            .when(Probe.hasTomlValue("moreculling.toml", "leavesCullingMode", "DEFAULT", "DEFAULT").not());

    static final Setting<String> TIERS = Setting.text("culling.density.tiers", "16:8, 32:4, 64:2");
    static final Setting<Boolean> PER_TYPE = Setting.toggle("culling.density.per_type", true);
    static final Setting<Boolean> ONLY_LIVING = Setting.toggle("culling.density.only_living", true);
    static final Setting<Boolean> KEEP_NAMED = Setting.toggle("culling.density.keep_named", true);
    static final Setting<String> EXCLUDED = Setting.text("culling.density.excluded", "minecraft:armor_stand");
    static final Setting<Integer> MARGIN = Setting.whole("culling.density.margin", 2, 0, 8, 1);
    static final Setting<Integer> UPDATE_TICKS = Setting.whole("culling.density.update_ticks", 2, 1, 20, 1);
    /** Not a detail of the row: it is with the other tools for measuring. */
    static final Setting<Boolean> SHOW_HIDDEN = Setting.toggle("culling.density.debug", false);

    public static final Optimization LEAVES = Optimization.choice(LEAF_MODE, mode -> mode == LeafMode.NONE ? Switch.OFF : Switch.ON)
            .kind(Optimization.Kind.VISUAL)
            .in(OptimizationGroup.TERRAIN_AND_CHUNKS)
            .alsoOn("vegetation", "leaves")
            .needs("sodium", "Sodium", "0.9.4")
            .givesWay(StandDown.to("sodium_leaf_culling", "Sodium Leaf Culling"), MORE_CULLING, StandDown.to("afterburner", "Afterburner"))
            .mixins("client.leaves.BlockRendererMixin", "client.leaves.LevelExtractorMixin", "client.leaves.ModelBlockRendererMixin",
                    "client.leaves.SectionCompilerMixin")
            .build();

    public static final Optimization DENSITY = Optimization.choice(DENSITY_MODE, mode -> mode == DensityMode.OFF ? Switch.OFF : Switch.ON)
            .kind(Optimization.Kind.VISUAL)
            .in(OptimizationGroup.ENTITIES)
            .with(TIERS, PER_TYPE, ONLY_LIVING, KEEP_NAMED, EXCLUDED, MARGIN, UPDATE_TICKS)
            .givesWay(StandDown.to("sodium_density_culling", "Sodium Density Culling"))
            .build();

    private CullingRows() {
    }

    public static void register(EngineCore core) {
        if (core.isClient()) {
            ReplacedMods.importSettings(core.store(), core.mods().configFolder());
            core.store().register(SHOW_HIDDEN);
        }
        core.register(LEAVES, DENSITY);
    }

    static LeafMode leafMode() {
        return LEAVES.isActive() ? LEAF_MODE.get() : LeafMode.NONE;
    }

    static DensityMode densityMode() {
        return DENSITY.isActive() ? DENSITY_MODE.get() : DensityMode.OFF;
    }
}
