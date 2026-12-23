package com.thenathe.litelights.config;

import com.thenathe.litelights.api.ModuleSettings;
import com.thenathe.litelights.config.LiteLightsOptions.Automatic;

/**
 * The rows of the Optimizations page that come from Headroom, the performance part, and from leaf and
 * density culling. All of them are registered ahead of their features, so the pages are complete, and
 * stay unavailable with "not built yet" until the feature is there: Headroom's rows when its settings
 * are connected ({@link OutsideSettings}), the others when their owner calls {@link Option#markBuilt()}.
 *
 * <p>Headroom saves its own values, in {@code config/headroom.json}, and what it says about a row's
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
    public static final EnumOption<Automatic> MESH_TERRAIN = EnumOption.builder("mesh_terrain.mode", Automatic.class, Automatic.AUTOMATIC)
            .at(Pages.OPTIMIZATIONS, "terrain_and_chunks").needsMod(RequiredMod.SODIUM).note(RowNote.WAITS_FOR_TIMING)
            .notBuilt().register();
    public static final BoolOption MESH_TERRAIN_OCCLUSION = BoolOption.builder("mesh_terrain.occlusion", true)
            .at(Pages.OPTIMIZATIONS, "terrain_and_chunks").needsMod(RequiredMod.SODIUM)
            .enabledWhen(values -> values.get(MESH_TERRAIN) == Automatic.ON).notBuilt().register();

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
        threeStates("headroom.client.light_budget", Automatic.OFF, "shadows_and_light").note(RowNote.WAITS_FOR_TIMING).register();

        // Rendering
        onOff("headroom.client.fast_filtering", false, "rendering").note(RowNote.CHANGES_LOOK).note(RowNote.WAITS_FOR_TIMING).register();
        onOff("headroom.client.single_clear", false, "rendering").note(RowNote.WAITS_FOR_TIMING).register();
        onOff("headroom.client.half_outline", false, Pages.OUTLINES, "outlines").note(RowNote.CHANGES_LOOK).register();
        onOff("headroom.client.lowres_blur", false, "rendering").note(RowNote.CHANGES_LOOK).register();
        onOff("headroom.client.menu_freeze", false, "rendering").note(RowNote.CHANGES_LOOK).register();
        threeStates("headroom.client.unfocused_fps", Automatic.AUTOMATIC, "rendering").register();
        threeStates("headroom.client.loading_screen_cap", Automatic.AUTOMATIC, "rendering").register();
        threeStates("headroom.client.gpu_hint", Automatic.AUTOMATIC, "rendering").register();

        // Terrain and chunks
        onOff("headroom.terrain.far_pacing", true, ModuleSettings.FAR_TERRAIN_PAGE, "far_land").register();

        // Entities
        onOff("headroom.entities.tiny_layers", true, "entities").note(RowNote.CHANGES_LOOK).register();
        onOff("headroom.entities.shared_geometry", true, "entities").register();
        onOff("headroom.entities.animation_throttle", false, "entities").note(RowNote.CHANGES_LOOK).note(RowNote.WAITS_FOR_TIMING).register();
        onOff("headroom.entities.instancing", false, "entities").note(RowNote.WAITS_FOR_TIMING).register();
        onOff("headroom.entities.block_entity_instancing", false, "entities").note(RowNote.WAITS_FOR_TIMING).register();
        onOff("headroom.entities.texture_atlas", false, "entities").note(RowNote.WAITS_FOR_TIMING).register();
        threeStates("headroom.client.sign_empty_lines", Automatic.AUTOMATIC, "entities").register();

        // Particles, sound and text
        threeStates("headroom.client.explosion_particles", Automatic.AUTOMATIC, Pages.PARTICLES, "enhanced").register();
        onOff("headroom.client.explosion_sound_cap", false, "small_work").note(RowNote.CHANGES_SOUND).register();
        threeStates("headroom.client.text_cache", Automatic.AUTOMATIC, "small_work").register();
        threeStates("headroom.client.fast_gui", Automatic.AUTOMATIC, "small_work").register();
        threeStates("headroom.client.sidebar_cache", Automatic.AUTOMATIC, "small_work").register();
        threeStates("headroom.client.tab_list_cache", Automatic.AUTOMATIC, "small_work").register();
        threeStates("headroom.client.friends_cache", Automatic.AUTOMATIC, "small_work").register();
        threeStates("headroom.client.boat_cache", Automatic.AUTOMATIC, "small_work").register();

        // Memory and loading
        threeStates("headroom.client.lazy_shaders", Automatic.AUTOMATIC, "memory_and_loading").register();
        threeStates("headroom.client.idle_shader_compiler", Automatic.OFF, "memory_and_loading").register();
        threeStates("headroom.client.late_models", Automatic.AUTOMATIC, "memory_and_loading").register();
        threeStates("headroom.client.mipmaps", Automatic.AUTOMATIC, "memory_and_loading").register();
        threeStates("headroom.client.packed_unifont", Automatic.AUTOMATIC, "memory_and_loading").register();
        onOff("headroom.client.gpu_idle_memory", true, "memory_and_loading").register();
        onOff("headroom.client.sprite_pixels_freed", false, "memory_and_loading").register();
        threeStates("headroom.client.texture_cap", Automatic.OFF, "memory_and_loading").note(RowNote.CHANGES_LOOK).register();
        threeStates("headroom.client.memory_trim", Automatic.AUTOMATIC, "memory_and_loading").register();
        threeStates("headroom.client.worker_priority", Automatic.AUTOMATIC, "memory_and_loading").register();
        threeStates("headroom.client.server_list", Automatic.AUTOMATIC, "memory_and_loading").register();

        // World and server
        onOff("headroom.server.locator_bar", true, "world_and_server").register();
        onOff("headroom.server.resting_items", false, "world_and_server").note(RowNote.WAITS_FOR_TIMING).register();
        threeStates("headroom.server.structure_search", Automatic.AUTOMATIC, "world_and_server").register();
        onOff("headroom.server.player_saves", false, "world_and_server").register();
        threeStates("headroom.server.selective_data", Automatic.AUTOMATIC, "world_and_server").register();
        threeStates("headroom.world.structures", Automatic.AUTOMATIC, "world_and_server").register();
        onOff("headroom.world.lookups", true, "world_and_server").register();
        threeStates("headroom.world.quiet_tickets", Automatic.AUTOMATIC, "world_and_server").register();
        threeStates("headroom.world.region_deflate", Automatic.AUTOMATIC, "world_and_server").register();
        threeStates("headroom.world.region_deflate.fast", Automatic.AUTOMATIC, "world_and_server").register();
        threeStates("headroom.world.eager_save_cap", Automatic.OFF, "world_and_server").note(RowNote.WAITS_FOR_TIMING).register();
        threeStates("headroom.world.plain_random", Automatic.AUTOMATIC, "world_and_server").register();
        threeStates("headroom.world.fast_tracking", Automatic.AUTOMATIC, "world_and_server").register();
        onOff("headroom.world.inventory_trigger", false, "world_and_server").note(RowNote.WAITS_FOR_TIMING).register();
        onOff("headroom.world.nearest_sort", false, "world_and_server").note(RowNote.WAITS_FOR_TIMING).register();
        onOff("headroom.world.resting_tnt", false, "world_and_server").note(RowNote.WAITS_FOR_TIMING).register();
        onOff("headroom.world.far_mob_ai", false, "world_and_server").note(RowNote.CHANGES_GAMEPLAY).register();
        onOff("headroom.world.dimension_items", false, "world_and_server").note(RowNote.CHANGES_GAMEPLAY).register();
        onOff("headroom.world.block_setup", true, "world_and_server").register();

        // Network
        onOff("headroom.network.packet_budget", false, "network").note(RowNote.WAITS_FOR_TIMING).register();
        onOff("headroom.network.accurate_ping", true, "network").register();
        onOff("headroom.network.input_at_press", true, "network").register();
        onOff("headroom.network.registry_cache", true, "network").register();
        onOff("headroom.network.pack_hash", false, "network").register();
        threeStates("headroom.network.light_same_skip", Automatic.OFF, "network").note(RowNote.WAITS_FOR_TIMING).register();
        onOff("headroom.network.chunk_link", false, "network").register();
        onOff("headroom.network.chunk_cache", false, "network").register();
        threeStates("headroom.network.shared_entity_packets", Automatic.OFF, "network").note(RowNote.WAITS_FOR_TIMING).register();
        threeStates("headroom.network.compression", Automatic.AUTOMATIC, "network").register();
        threeStates("headroom.network.shared_chunks", Automatic.AUTOMATIC, "network").register();
        onOff("headroom.network.slow_links", true, "network").register();
        threeStates("headroom.network.chunk_order", Automatic.AUTOMATIC, "network").register();
        onOff("headroom.network.still_positions", true, "network").register();
        onOff("headroom.network.far_entity_updates", false, "network").note(RowNote.CHANGES_LOOK).register();
        onOff("headroom.network.motion_drop", false, "network").note(RowNote.CHANGES_LOOK).register();
        onOff("headroom.network.slow_particles", false, "network").note(RowNote.CHANGES_LOOK).register();

        // Measuring
        onOff("headroom.profiler.enabled", false, "measuring").register();
        onOff("headroom.profiler.network", false, "measuring").register();
        onOff("headroom.check_mode", false, "measuring").register();

        // Not optimizations, so on the page of their field only
        onOff("headroom.terrain.long_distance", true, ModuleSettings.FAR_TERRAIN_PAGE, "far_land").register();
        onOff("headroom.world.region_repair", false, Pages.GENERAL, "tools").register();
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
