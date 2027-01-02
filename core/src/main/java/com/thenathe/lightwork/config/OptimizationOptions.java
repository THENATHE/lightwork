package com.thenathe.lightwork.config;

import com.thenathe.lightwork.api.ModuleSettings;
import com.thenathe.lightwork.config.LightworkOptions.Automatic;

/**
 * The rows of the Optimizations page that come from the engine module, the performance part, and from leaf and
 * density culling. All of them are registered ahead of their features, so the pages are complete, and
 * stay unavailable with "not built yet" until the feature is there: the engine module's rows when its settings
 * are connected ({@link OutsideSettings}), the others when their owner calls {@link Option#markBuilt()}.
 *
 * <p>The engine module saves its own values, in its part of {@code config/lightwork.json}, and what it says about a row's
 * default and state counts. The defaults here are only shown until then.
 */
public final class OptimizationOptions {
    private OptimizationOptions() {
    }

    /** Leaves inside a crown that nobody sees: all drawn, none behind two others, or closed in ones drawn solid. */
    public enum LeafCulling { NONE, HOLLOW, SOLID, SOLID_AGGRESSIVE }

    /** How many mobs of a kind are drawn in one place further away. */
    public enum DensityCulling { OFF, LOW, HIGH, CUSTOM }

    public static final EnumOption<LeafCulling> LEAF_CULLING = EnumOption.builder("culling.leaves.mode", LeafCulling.class, LeafCulling.SOLID)
            .at(Pages.VEGETATION, "leaves").needsMod(RequiredMod.SODIUM).note(RowNote.CHANGES_LOOK)
            .notBuilt().register();

    public static final EnumOption<DensityCulling> DENSITY_CULLING = EnumOption.builder("culling.density.mode",
                    DensityCulling.class, DensityCulling.OFF)
            .at(Pages.OPTIMIZATIONS, "entities").note(RowNote.CHANGES_LOOK).notBuilt().register();
    /** Distance and count for each step, as {@code 16:8, 32:4}: from 16 blocks on 8 of a kind, from 32 on 4. */
    public static final TextOption DENSITY_TIERS = TextOption.builder("culling.density.tiers", "16:8, 32:4, 64:2")
            .at(Pages.OPTIMIZATIONS, "entities")
            .enabledWhen(values -> values.get(DENSITY_CULLING) == DensityCulling.CUSTOM).notBuilt().register();
    public static final BoolOption DENSITY_PER_TYPE = density("per_type");
    public static final BoolOption DENSITY_ONLY_LIVING = density("only_living");
    public static final BoolOption DENSITY_KEEP_NAMED = density("keep_named");
    public static final TextOption DENSITY_EXCLUDED = TextOption.builder("culling.density.excluded", "minecraft:armor_stand")
            .at(Pages.OPTIMIZATIONS, "entities")
            .enabledWhen(OptimizationOptions::thinsOut).notBuilt().register();
    public static final IntOption DENSITY_MARGIN = IntOption.builder("culling.density.margin", 2, 0, 8, 1)
            .at(Pages.OPTIMIZATIONS, "entities").format(ValueFormat.BLOCKS)
            .enabledWhen(OptimizationOptions::thinsOut).notBuilt().register();
    public static final IntOption DENSITY_UPDATE_TICKS = IntOption.builder("culling.density.update_ticks", 2, 1, 20, 1)
            .at(Pages.OPTIMIZATIONS, "entities")
            .enabledWhen(OptimizationOptions::thinsOut).notBuilt().register();
    public static final BoolOption DENSITY_DEBUG = onOff("culling.density.debug", false, "measuring")
            .enabledWhen(OptimizationOptions::thinsOut).register();

    static {
        // Shadows and light
        threeStates("engine.client.light_budget", Automatic.OFF, "shadows_and_light").note(RowNote.WAITS_FOR_TIMING).register();

        // Rendering
        onOff("engine.client.fast_filtering", false, "rendering").note(RowNote.CHANGES_LOOK).note(RowNote.WAITS_FOR_TIMING).register();
        onOff("engine.client.half_outline", false, Pages.OUTLINES, "outlines").note(RowNote.CHANGES_LOOK).register();
        onOff("engine.client.lowres_blur", false, "rendering").note(RowNote.CHANGES_LOOK).register();
        onOff("engine.client.menu_freeze", false, "rendering").note(RowNote.CHANGES_LOOK).register();
        threeStates("engine.client.unfocused_fps", Automatic.AUTOMATIC, "rendering").register();

        // Terrain and chunks
        onOff("engine.terrain.far_pacing", true, ModuleSettings.FAR_TERRAIN_PAGE, "far_land").register();

        // Entities
        onOff("engine.entities.tiny_layers", true, "entities").note(RowNote.CHANGES_LOOK).register();
        onOff("engine.entities.shared_geometry", true, "entities").register();
        onOff("engine.entities.animation_throttle", false, "entities").note(RowNote.CHANGES_LOOK).note(RowNote.WAITS_FOR_TIMING).register();
        onOff("engine.entities.instancing", true, "entities").register();

        // Particles, sound and text
        onOff("engine.client.explosion_sound_cap", false, "small_work").note(RowNote.CHANGES_SOUND).register();
        threeStates("engine.client.sidebar_cache", Automatic.AUTOMATIC, "small_work").register();

        // Memory and loading
        threeStates("engine.client.kept_shaders", Automatic.AUTOMATIC, "memory_and_loading").register();
        threeStates("engine.client.idle_shader_compiler", Automatic.OFF, "memory_and_loading").register();
        threeStates("engine.client.late_models", Automatic.AUTOMATIC, "memory_and_loading").register();
        onOff("engine.client.world_opening", false, "memory_and_loading").register();
        onOff("engine.client.gpu_idle_memory", true, "memory_and_loading").register();
        onOff("engine.client.sprite_pixels_freed", false, "memory_and_loading").register();
        threeStates("engine.client.texture_cap", Automatic.OFF, "memory_and_loading").note(RowNote.CHANGES_LOOK).register();

        // World and server
        onOff("engine.server.locator_bar", true, "world_and_server").register();
        onOff("engine.server.resting_items", true, "world_and_server").register();
        threeStates("engine.server.structure_search", Automatic.AUTOMATIC, "world_and_server").register();
        onOff("engine.server.player_saves", false, "world_and_server").register();
        threeStates("engine.server.selective_data", Automatic.AUTOMATIC, "world_and_server").register();
        threeStates("engine.world.structures", Automatic.AUTOMATIC, "world_and_server").register();
        threeStates("engine.world.quiet_tickets", Automatic.AUTOMATIC, "world_and_server").register();
        threeStates("engine.world.region_deflate", Automatic.AUTOMATIC, "world_and_server").register();
        threeStates("engine.world.region_deflate.fast", Automatic.AUTOMATIC, "world_and_server").register();
        threeStates("engine.world.eager_save_cap", Automatic.OFF, "world_and_server").note(RowNote.WAITS_FOR_TIMING).register();
        onOff("engine.world.inventory_trigger", false, "world_and_server").note(RowNote.WAITS_FOR_TIMING).register();
        onOff("engine.world.far_mob_ai", false, "world_and_server").note(RowNote.CHANGES_GAMEPLAY).register();
        onOff("engine.world.dimension_items", false, "world_and_server").note(RowNote.CHANGES_GAMEPLAY).register();

        // Network
        onOff("engine.network.packet_budget", false, "network").note(RowNote.WAITS_FOR_TIMING).register();
        onOff("engine.network.accurate_ping", true, "network").register();
        onOff("engine.network.input_at_press", true, "network").register();
        onOff("engine.network.registry_cache", true, "network").register();
        onOff("engine.network.pack_hash", false, "network").register();
        onOff("engine.network.chunk_link", false, "network").register();
        threeStates("engine.network.shared_entity_packets", Automatic.OFF, "network").note(RowNote.WAITS_FOR_TIMING).register();
        threeStates("engine.network.compression", Automatic.AUTOMATIC, "network").register();
        threeStates("engine.network.shared_chunks", Automatic.AUTOMATIC, "network").register();
        onOff("engine.network.slow_links", true, "network").register();
        onOff("engine.network.still_positions", true, "network").register();
        onOff("engine.network.far_entity_updates", false, "network").note(RowNote.CHANGES_LOOK).register();
        onOff("engine.network.slow_particles", false, "network").note(RowNote.CHANGES_LOOK).register();

        // Profiling
        onOff("engine.profiler.gpu_breakdown", false, "measuring").register();
        onOff("engine.profiler.chart_controls", true, "measuring").register();
        onOff("engine.profiler.lighter_charts", true, "measuring").register();
        onOff("engine.profiler.work_names", true, "measuring").register();
        onOff("engine.profiler.enabled", false, "measuring").register();
        onOff("engine.check_mode", false, "measuring").register();

        // At home on the page of their field
        onOff("engine.terrain.long_distance", true, ModuleSettings.FAR_TERRAIN_PAGE, "far_land").register();
        onOff("engine.terrain.missing_chunks", true, Pages.GENERAL, "tools").needsMod(RequiredMod.SCALABLELUX)
                .tag("lightwork.tag.temporary").register();
        onOff("engine.world.region_repair", false, Pages.GENERAL, "tools").register();
    }

    /** Loads the class, which registers every option. */
    static void init() {
    }

    private static boolean thinsOut(OptionValues values) {
        return values.get(DENSITY_CULLING) != DensityCulling.OFF;
    }

    private static BoolOption density(String name) {
        return onOff("culling.density." + name, true, "entities").enabledWhen(OptimizationOptions::thinsOut).register();
    }

    private static BoolOption.Builder onOff(String id, boolean defaultValue, String group) {
        return onOff(id, defaultValue, Pages.OPTIMIZATIONS, group);
    }

    private static BoolOption.Builder onOff(String id, boolean defaultValue, String page, String section) {
        return BoolOption.builder(id, defaultValue).at(page, section).notBuilt();
    }

    private static EnumOption.Builder<Automatic> threeStates(String id, Automatic defaultValue, String group) {
        return threeStates(id, defaultValue, Pages.OPTIMIZATIONS, group);
    }

    private static EnumOption.Builder<Automatic> threeStates(String id, Automatic defaultValue, String page, String section) {
        return EnumOption.builder(id, Automatic.class, defaultValue).at(page, section).notBuilt();
    }
}
