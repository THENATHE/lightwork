package com.thenathe.litelights.config;

import com.thenathe.litelights.api.ModuleSettings;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * The one list of settings: which pages it has, in order, and which rows each lists in which section.
 *
 * <p>A row is on the page and in the section it was registered with, in the order rows were
 * registered, so a new row needs nothing here. What is written down is only what differs: sections
 * with an order of their own, rows that moved to another page, and rows that are listed twice.
 *
 * <p>A row listed twice is one option: its home is the page of its field, and Optimizations (or for a
 * few far terrain and snow rows, another field's page) mirrors it. Counting and resetting go by the
 * option ({@link OptionRegistry#changedCount()}), never by row.
 */
public final class SettingsLayout {
    /** A page of the list. {@code labelKey} is the translation key of its name. */
    public record Page(String id, String labelKey) {
    }

    /** A section and its rows, whether they matter right now or not ({@link Option#active()}). */
    public record Section(String id, boolean startsFolded, List<Row> rows) {
    }

    /** An option on a page. {@code mirror} says that its home is another page. */
    public record Row(Option<?> option, boolean mirror) {
    }

    private record Written(String id, boolean startsFolded, List<String> optionIds) {
    }

    /** The sections of a page that are written down, in the order they come in. */
    private static final class PagePlan {
        private final List<Written> sections = new ArrayList<>();

        PagePlan section(String id, String... optionIds) {
            sections.add(new Written(id, false, List.of(optionIds)));
            return this;
        }

        /** A section that is closed until the player opens it. */
        PagePlan folded(String id, String... optionIds) {
            sections.add(new Written(id, true, List.of(optionIds)));
            return this;
        }
    }

    public static final List<Page> PAGES = List.of(
            page(Pages.GENERAL), new Page(Pages.SHADOWS, "litelights.page.lighting_and_shadows"),
            new Page(Pages.LIGHTING, "litelights.page.glow_and_sunbeams"), page(Pages.SURFACES), page(Pages.COLOUR_GRADING),
            page(Pages.SKY), page(Pages.FOG), page(Pages.WATER), page(ModuleSettings.FAR_TERRAIN_PAGE), page(Pages.VEGETATION),
            page(Pages.PARTICLES), page(Pages.WEATHER), page(Pages.VISUAL_SNOW), page(Pages.OUTLINES), page(Pages.DIMENSIONS),
            page(Pages.OVERLAYS), page(Pages.OPTIMIZATIONS), page(Pages.ABOUT));

    /** Rows that live on another page than the one they were registered with, by option id. */
    private static final Map<String, String> MOVED = new LinkedHashMap<>();
    /** Rows a field's page lists although they are at home on another field's page, by page. */
    private static final Map<String, Written> MIRRORED = Map.of(
            ModuleSettings.FAR_TERRAIN_PAGE, new Written("from_shadows", false, List.of("shadows.far", "shadows.reach")),
            Pages.VISUAL_SNOW, new Written("far_snow", false, List.of("weather.visual_snow.far")));
    private static final Map<String, PagePlan> PLANS = new LinkedHashMap<>();

    static {
        plan(Pages.GENERAL).section("everything").section("image").section("upscaling").section("hdr").section("world_colours")
                .section("compatibility").section("tools");
        plan(Pages.SHADOWS)
                .section("light_and_shadows", "lighting.mode", "lighting.traced_sun", "lighting.lite_shade", "shadows.light_model",
                        "lights.torch_shadows", "lights.dynamic_shadows", "lights.draw_held", "lights.hide_own_shadow")
                .section("shadows", "shadows.darkness", "shadows.sun_brightness", "shadows.reach", "shadows.detail",
                        "shadows.custom_size", "shadows.in_water", "shadows.far", "general.pixel_lock.shadows")
                .section("light", "lights.brightness", "lights.flicker", "lights.small_glow", "lights.sunlight_brightness",
                        "shadows.sunlight_colour", "lights.on_water_and_glass", "lights.coloured_sunlight", "lights.smooth")
                .section("bounced_light", "lighting.bounce", "lighting.bounce_strength", "lighting.bounce_rays", "lighting.bounces")
                .section("mobs", "shadows.mobs", "shadows.chests", "shadows.mob_distance", "shadows.round",
                        "lights.sunlight_on_mobs", "lights.even_mob_shading")
                .section("ray_traced", "shadows.rays", "shadows.light_size", "shadows.mobs_traced", "shadows.traced_most",
                        "shadows.traced_distance", "shadows.rays_at_edges", "shadows.sun_rays_at_edges")
                .folded("fine_tuning", "shadows.offset", "shadows.glide", "shadows.redraw", "shadows.redraw_angle",
                        "shadows.redraw_seconds", "lights.most", "lights.skip_hidden", "lights.together", "lights.redraws",
                        "lights.moving_redraws", "shadows.mob_torches",
                        "shadows.mob_distance_torches", "lights.small_brightness");
        plan(Pages.SURFACES).section("shine").section("relief")
                .section("glint", "lighting.glint_water", "lighting.water_sparkle", "lighting.glint_water_softness",
                        "lighting.glint_water_intensity", "lighting.glint_ice_snow", "lighting.glint_metal_glass",
                        "lighting.glint_sand_stone", "lighting.glint_ores", "lighting.ore_sparkle", "lighting.glint_ground_softness",
                        "lighting.glint_ground_intensity", "lighting.submerged_glint", "general.pixel_lock.glint");
        // far terrain's own rows are registered later than these, by its module
        plan(ModuleSettings.FAR_TERRAIN_PAGE).section("far_land", "far_terrain.enabled", "far_terrain.distance", "far_terrain.detail",
                "far_terrain.detail_follows_upscaling", "headroom.terrain.long_distance", "far_terrain.video_memory", "far_terrain.threads", "headroom.terrain.far_pacing");
        plan(Pages.PARTICLES).section("particles", "particles.density", "particles.snow_sand_sprites", "particles.distance",
                "particles.distance_fill", "general.speed_ups.ambient_particle_cache");
        // On the fields' pages the rows are where they always were, so this list only decides their order here.
        plan(Pages.OPTIMIZATIONS)
                .section("shadows_and_light",
                        "shadows.redraw", "shadows.redraw_angle", "shadows.redraw_seconds", "lights.most", "lights.skip_hidden", "lights.together",
                        "lights.redraws", "lights.moving_redraws", "shadows.mob_torches", "shadows.rays_at_edges", "shadows.sun_rays_at_edges",
                        "shadows.traced_most", "shadows.traced_distance", "lighting.sunbeam_landing", "lighting.sunbeam_quick_edges",
                        "lighting.sunbeam_quick_shadows",
                        "headroom.client.light_budget")
                .section("rendering",
                        "general.upscaling", "general.render_scale", "fog.mist_wisps", "headroom.client.fast_filtering",
                        "headroom.client.single_clear", "headroom.client.half_outline", "headroom.client.lowres_blur",
                        "general.speed_ups.clouds_in_view", "general.speed_ups.gathered_sunbeams", "headroom.client.menu_freeze", "headroom.client.unfocused_fps", "headroom.client.loading_screen_cap",
                        "headroom.client.gpu_hint")
                .section("terrain_and_chunks",
                        "culling.leaves.mode", "mesh_terrain.mode", "far_terrain.threads", "far_terrain.video_memory",
                        "headroom.terrain.far_pacing", "far_terrain.seed_refine_impact", "far_terrain.seed_refine_pause")
                .section("entities",
                        "culling.density.mode", "culling.density.tiers", "culling.density.per_type", "culling.density.only_living",
                        "culling.density.keep_named", "culling.density.excluded", "culling.density.margin", "culling.density.update_ticks",
                        "headroom.entities.tiny_layers", "headroom.entities.shared_geometry", "headroom.entities.animation_throttle",
                        "headroom.entities.instancing", "headroom.entities.block_entity_instancing", "headroom.entities.texture_atlas",
                        "general.speed_ups.renderer_lookup", "headroom.client.sign_empty_lines", "headroom.client.sign_letters")
                .section("small_work",
                        "general.speed_ups.ambient_particle_cache", "headroom.client.explosion_particles",
                        "headroom.client.explosion_sound_cap", "general.speed_ups.still_sound_listener", "headroom.client.text_cache",
                        "headroom.client.fast_gui", "headroom.client.sidebar_cache", "headroom.client.tab_list_cache",
                        "headroom.client.friends_cache", "headroom.client.boat_cache")
                .section("memory_and_loading",
                        "general.speed_ups.early_pipelines", "headroom.client.lazy_shaders", "headroom.client.kept_shaders",
                        "headroom.client.idle_shader_compiler",
                        "headroom.client.late_models",
                        "headroom.client.mipmaps", "headroom.client.packed_unifont", "headroom.client.gpu_idle_memory",
                        "headroom.client.sprite_pixels_freed", "headroom.client.texture_cap", "headroom.client.memory_trim",
                        "headroom.client.worker_priority", "headroom.client.server_list")
                .folded("world_and_server",
                        "headroom.server.locator_bar", "headroom.server.resting_items", "headroom.server.structure_search",
                        "headroom.server.player_saves", "headroom.server.selective_data",
                        "headroom.world.structures", "headroom.world.lookups", "headroom.world.quiet_tickets", "headroom.world.region_deflate",
                        "headroom.world.region_deflate.fast", "headroom.world.eager_save_cap",
                        "headroom.world.plain_random", "headroom.world.fast_tracking", "headroom.world.inventory_trigger",
                        "headroom.world.nearest_sort", "headroom.world.resting_tnt", "headroom.world.blast_blocks", "headroom.world.far_mob_ai",
                        "headroom.world.dimension_items", "headroom.world.block_setup")
                .folded("network",
                        "headroom.network.packet_budget", "headroom.network.accurate_ping", "headroom.network.input_at_press",
                        "headroom.network.registry_cache", "headroom.network.pack_hash", "headroom.network.light_same_skip",
                        "headroom.network.chunk_link", "headroom.network.chunk_cache", "headroom.network.shared_entity_packets",
                        "headroom.network.compression", "headroom.network.shared_chunks", "headroom.network.slow_links",
                        "headroom.network.chunk_order", "headroom.network.still_positions", "headroom.network.far_entity_updates",
                        "headroom.network.motion_drop", "headroom.network.slow_particles")
                .folded("measuring",
                        "headroom.profiler.enabled", "headroom.profiler.network", "headroom.check_mode", "culling.density.debug");
        for (String page : List.of(Pages.SHADOWS, Pages.SURFACES, Pages.PARTICLES)) {
            PLANS.get(page).sections.forEach(section -> section.optionIds().forEach(id -> MOVED.put(id, page)));
        }
        MOVED.put("general.speed_ups.still_sound_listener", Pages.OPTIMIZATIONS);
        MOVED.put("general.speed_ups.renderer_lookup", Pages.OPTIMIZATIONS);
        MOVED.put("general.speed_ups.clouds_in_view", Pages.OPTIMIZATIONS);
        MOVED.put("general.speed_ups.gathered_sunbeams", Pages.OPTIMIZATIONS);
        MOVED.put("general.speed_ups.early_pipelines", Pages.OPTIMIZATIONS);
    }

    private SettingsLayout() {
    }

    private static Page page(String id) {
        return new Page(id, "litelights.page." + id);
    }

    private static PagePlan plan(String page) {
        return PLANS.computeIfAbsent(page, id -> new PagePlan());
    }

    /** The page the option belongs to. */
    public static String homeOf(Option<?> option) {
        return MOVED.getOrDefault(option.id(), option.page());
    }

    /** Every page that lists the option, its home first. */
    public static List<String> pagesOf(Option<?> option) {
        List<String> pages = new ArrayList<>(List.of(homeOf(option)));
        for (Page page : PAGES) {
            if (!pages.contains(page.id()) && isMirroredOn(page.id(), option)) {
                pages.add(page.id());
            }
        }
        return pages;
    }

    private static boolean isMirroredOn(String page, Option<?> option) {
        if (option.above() != null) {
            return pagesOf(option.above()).contains(page);
        }
        String optionId = option.id();
        return page.equals(Pages.OPTIMIZATIONS) && option.optimizationsSection() != null
                || MIRRORED.containsKey(page) && MIRRORED.get(page).optionIds().contains(optionId)
                || PLANS.containsKey(page) && PLANS.get(page).sections.stream().anyMatch(section -> section.optionIds().contains(optionId));
    }

    /**
     * The page's sections with their registered rows, in order. Empty sections are left out. What
     * isn't an option (notes, buttons, a module's own rows) comes from the page's contributors.
     */
    public static List<Section> sections(String page, OptionRegistry registry) {
        Map<String, Section> sections = new LinkedHashMap<>();
        List<String> written = new ArrayList<>();
        PagePlan plan = PLANS.get(page);
        if (plan != null) {
            for (Written section : plan.sections) {
                Section filled = new Section(section.id(), section.startsFolded(), new ArrayList<>());
                sections.put(section.id(), filled);
                for (String id : section.optionIds()) {
                    Option<?> option = registry.get(id);
                    if (option != null) {
                        filled.rows().add(new Row(option, !homeOf(option).equals(page)));
                        written.add(id);
                    }
                }
            }
        }
        for (Option<?> option : registry.all()) {
            if (written.contains(option.id()) || option.above() != null) {
                continue;
            }
            if (homeOf(option).equals(page)) {
                sectionOf(sections, option.section()).rows().add(new Row(option, false));
            } else if (page.equals(Pages.OPTIMIZATIONS) && option.optimizationsSection() != null) {
                sectionOf(sections, option.optimizationsSection()).rows().add(new Row(option, true));
            }
        }
        Written mirrored = MIRRORED.get(page);
        if (mirrored != null) {
            for (String id : mirrored.optionIds()) {
                Option<?> option = registry.get(id);
                if (option != null) {
                    sectionOf(sections, mirrored.id()).rows().add(new Row(option, true));
                }
            }
        }
        for (Option<?> option : registry.all()) {
            if (option.above() != null && !written.contains(option.id())) {
                sections.values().forEach(section -> placeBelow(section.rows(), option));
            }
        }
        return sections.values().stream().filter(section -> !section.rows().isEmpty()).toList();
    }

    /** Puts the row under the one it belongs to, after those that are there already. */
    private static void placeBelow(List<Row> rows, Option<?> option) {
        for (int i = 0; i < rows.size(); i++) {
            Row above = rows.get(i);
            if (above.option() == option.above()) {
                int end = i + 1;
                while (end < rows.size() && rows.get(end).option().above() == above.option()) {
                    end++;
                }
                rows.add(end, new Row(option, above.mirror()));
                return;
            }
        }
    }

    private static Section sectionOf(Map<String, Section> sections, String id) {
        return sections.computeIfAbsent(id, name -> new Section(name, false, new ArrayList<>()));
    }

    /** Every option on the page, mirrored ones too, in the order of its sections. */
    public static List<Option<?>> placedOn(String page, OptionRegistry registry) {
        List<Option<?>> options = new ArrayList<>();
        sections(page, registry).forEach(section -> section.rows().forEach(row -> options.add(row.option())));
        return options;
    }

    /** "Back to recommended" on the Optimizations page: every row there back to its default, wherever else it is listed. */
    public static void resetOptimizations(OptionRegistry registry) {
        placedOn(Pages.OPTIMIZATIONS, registry).forEach(Option::reset);
    }

    /**
     * "Turn everything off" on the Optimizations page: switches and rows with an Off go to it. Numbers
     * and limits stay (far terrain's rows there are all limits), as do rows that can't be used now.
     */
    public static void turnOffOptimizations(OptionRegistry registry) {
        for (Option<?> option : placedOn(Pages.OPTIMIZATIONS, registry)) {
            if (!option.editable() || homeOf(option).equals(ModuleSettings.FAR_TERRAIN_PAGE) && !(option instanceof BoolOption)) {
                continue;
            }
            switch (option) {
                case BoolOption toggle -> toggle.set(false);
                case EnumOption<?> choice -> turnOff(choice);
                case IntOption ignored -> { }
                case FloatOption ignored -> { }
                case TextOption ignored -> { }
            }
        }
    }

    private static <E extends Enum<E>> void turnOff(EnumOption<E> option) {
        for (E choice : option.choices()) {
            if (choice.name().equals("OFF") || choice.name().equals("NONE")) {
                option.set(choice);
            }
        }
    }
}
