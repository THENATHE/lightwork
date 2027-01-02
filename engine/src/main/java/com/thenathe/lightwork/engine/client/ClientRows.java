package com.thenathe.lightwork.engine.client;

import com.thenathe.lightwork.engine.core.EngineCore;
import com.thenathe.lightwork.engine.core.Optimization;
import com.thenathe.lightwork.engine.core.OptimizationGroup;
import com.thenathe.lightwork.engine.core.Probe;
import com.thenathe.lightwork.engine.core.Setting;
import com.thenathe.lightwork.engine.core.StandDown;
import java.util.List;

/** Small savings in what the client draws and remembers. */
public final class ClientRows {
    private static final StandDown BLINDSPOT = StandDown.to("blindspot", "Blindspot");
    /**
     * Only for what Afterburner does without being asked. Of the others it has too, such as the sound limit, both are off
     * until the player picks one.
     */
    static final StandDown AFTERBURNER = StandDown.to("afterburner", "Afterburner");

    /** ImmediatelyFast has a switch for each of its parts. What is off there is left to nobody. */
    private static StandDown immediatelyFast(String part, boolean isOnByDefault) {
        return StandDown.to("immediatelyfast", "ImmediatelyFast")
                .when(Probe.hasJsonValue("immediatelyfast.json", part, "true", String.valueOf(isOnByDefault)));
    }

    /** A sign has four lines on each side, and the game prepares the empty ones for drawing too. */
    public static final Optimization SIGN_EMPTY_LINES = Optimization.automatic("client.sign_empty_lines")
            .in(OptimizationGroup.RENDERING)
            .givesWay(AFTERBURNER)
            .mixins("client.SignTextMixin")
            .alwaysOn()
            .build();
    /** The one row for what menus, the HUD and text remember from frame to frame, each of which gives way to other mods by itself. */
    public static final Optimization SIDEBAR_CACHE = Optimization.automatic("client.sidebar_cache")
            .in(OptimizationGroup.INTERFACE)
            .givesWay(BLINDSPOT)
            .mixins("client.ScoreboardMixin", "client.SidebarMixin")
            .build();
    public static final Optimization FRIENDS_CACHE = Optimization.automatic("client.friends_cache")
            .in(OptimizationGroup.INTERFACE)
            .givesWay(BLINDSPOT)
            .mixins("client.FriendsListMixin")
            .partOf(SIDEBAR_CACHE)
            .build();
    public static final Optimization BOAT_CACHE = Optimization.automatic("client.boat_cache")
            .in(OptimizationGroup.ENTITIES)
            .givesWay(BLINDSPOT)
            .mixins("client.BoatStatusMixin", "client.ChunkBlocksMixin", "client.ClientChunksMixin", "client.ClientLevelBlocksMixin")
            .alwaysOn()
            .build();
    public static final Optimization TAB_LIST_CACHE = Optimization.automatic("client.tab_list_cache")
            .in(OptimizationGroup.INTERFACE)
            .givesWay(BLINDSPOT)
            .mixins("client.PlayerListMixin")
            .partOf(SIDEBAR_CACHE)
            .build();
    public static final Optimization TEXT_CACHE = Optimization.automatic("client.text_cache")
            .in(OptimizationGroup.INTERFACE)
            .givesWay(StandDown.to("polydium", "Polydium"))
            .mixins("client.FontMixin", "client.FontSetMixin", "client.GlyphStateMixin")
            .partOf(SIDEBAR_CACHE)
            .build();
    /** The game puts the letters of all signs in order by their distance in every frame, though the signs are in order already. */
    public static final Optimization SIGN_LETTERS = Optimization.automatic("client.sign_letters")
            .in(OptimizationGroup.RENDERING)
            .givesWay(immediatelyFast("skip_text_translucency_sorting", true))
            .mixins("client.SignOrderMixin", "client.LetterOrderMixin")
            .alwaysOn()
            .build();
    /** The game lays out the outline of glowing text eight times over in every frame. This remembers it. */
    public static final Optimization SIGN_OUTLINES = Optimization.automatic("client.sign_outlines")
            .in(OptimizationGroup.RENDERING)
            .givesWay(immediatelyFast("experimental_sign_text_buffering", false))
            .mixins("client.SignOutlineMixin", "client.SignFontsMixin")
            .alwaysOn()
            .build();
    /** Only what is drawn for the player's eyes. Shadows and lights that draw entities again keep every part. */
    public static final Optimization TINY_LAYERS = Optimization.onOff("entities.tiny_layers", true)
            .kind(Optimization.Kind.VISUAL)
            .in(OptimizationGroup.ENTITIES)
            .mixins("client.ArmorFinishMixin", "client.DetailHolderMixin", "client.EntityExtractMixin", "client.EntitySubmitMixin", "client.HeldItemMixin")
            .build();

    public static final Optimization EXPLOSION_PARTICLES = Optimization.automatic("client.explosion_particles")
            .in(OptimizationGroup.INTERFACE)
            .givesWay(AFTERBURNER)
            .mixins("client.ExplosionTrackerMixin")
            .alwaysOn()
            .build();
    public static final Setting<Integer> EXPLOSION_SOUNDS_PER_TICK = Setting.whole("client.explosion_sound_cap.per_tick", 4, 1, 32, 1);
    public static final Optimization EXPLOSION_SOUND_CAP = Optimization.onOff("client.explosion_sound_cap", false)
            .kind(Optimization.Kind.VISUAL)
            .in(OptimizationGroup.INTERFACE)
            .with(EXPLOSION_SOUNDS_PER_TICK)
            .mixins("client.ExplosionPacketMixin")
            .build();
    public static final Optimization LIGHT_BUDGET = Optimization.automaticButOff("client.light_budget")
            .in(OptimizationGroup.SHADOWS_AND_LIGHT)
            .givesWay(StandDown.to("scalablelux", "ScalableLux"))
            .mixins("client.LightQueueMixin")
            .awaitingNumber()
            .build();
    public static final Optimization FAST_GUI = Optimization.automatic("client.fast_gui")
            .in(OptimizationGroup.INTERFACE)
            .givesWay(immediatelyFast("fast_gui_layer_lookup", true), AFTERBURNER)
            .mixins("client.GuiLayersMixin", "client.GuiNodeMixin")
            .partOf(SIDEBAR_CACHE)
            .build();
    public static final Setting<Integer> UNFOCUSED_LIMIT = Setting.whole("client.unfocused_fps.limit", 30, 5, 120, 5);
    public static final Optimization UNFOCUSED_FPS = Optimization.automatic("client.unfocused_fps")
            .in(OptimizationGroup.RENDERING)
            .givesWay(AFTERBURNER)
            .with(UNFOCUSED_LIMIT)
            .mixins("client.UnfocusedLimitMixin")
            .build();

    /** Halves what the card reads of the terrain's textures, which shows as edges between their sizes. */
    public static final Optimization FAST_FILTERING = Optimization.onOff("client.fast_filtering", false)
            .kind(Optimization.Kind.VISUAL)
            .in(OptimizationGroup.RENDERING)
            .givesWay(AFTERBURNER)
            .mixins("client.TerrainSamplerMixin", "client.VulkanSamplerMixin")
            .awaitingNumber()
            .build();
    /** The game's own outline of glowing entities. Lightwork draws its outlines another way, which this doesn't touch. */
    public static final Optimization HALF_OUTLINE = Optimization.onOff("client.half_outline", false)
            .kind(Optimization.Kind.VISUAL)
            .in(OptimizationGroup.RENDERING)
            .mixins("client.OutlineSizeMixin")
            .build();
    public static final Optimization LOWRES_BLUR = Optimization.onOff("client.lowres_blur", false)
            .kind(Optimization.Kind.VISUAL)
            .in(OptimizationGroup.RENDERING)
            .mixins("client.BlurSizeMixin")
            .build();
    public static final Optimization MENU_FREEZE = Optimization.onOff("client.menu_freeze", false)
            .kind(Optimization.Kind.VISUAL)
            .in(OptimizationGroup.RENDERING)
            .mixins("client.FrozenPictureMixin", "client.LevelGizmosAccessor")
            .build();
    public static final Optimization SINGLE_CLEAR = Optimization.onOff("client.single_clear", false)
            .in(OptimizationGroup.RENDERING)
            .mixins("client.GuiDepthMixin")
            .awaitingNumber()
            .partOf(LOWRES_BLUR)
            .build();

    // The work of these four is in Lightwork's core, which had rows for them as "general.speed_ups".
    /** The ambient particles of a biome are worked out once a tick in place of once for every block that is picked. */
    public static final Optimization AMBIENT_PARTICLE_CACHE = Optimization.automatic("client.ambient_particle_cache")
            .in(OptimizationGroup.INTERFACE)
            .givesWay(StandDown.to("lithium", "Lithium"))
            .alwaysOn()
            .build();
    /** A block entity's type remembers what draws it. */
    public static final Optimization RENDERER_LOOKUP = Optimization.automatic("client.renderer_lookup")
            .in(OptimizationGroup.ENTITIES)
            .givesWay(StandDown.to("badoptimizations", "BadOptimizations"))
            .alwaysOn()
            .build();
    /** The sound system only hears where the camera is when that has changed. */
    public static final Optimization STILL_SOUND_LISTENER = Optimization.onOff("client.still_sound_listener", true)
            .in(OptimizationGroup.INTERFACE)
            .alwaysOn()
            .build();
    /** Layered clouds outside the view aren't drawn. */
    public static final Optimization CLOUDS_IN_VIEW = Optimization.onOff("client.clouds_in_view", true)
            .in(OptimizationGroup.RENDERING)
            .alwaysOn()
            .build();

    /** Rows that change what is drawn, which this mod does on Vulkan only. */
    static final List<Optimization> DRAWING = List.of(TINY_LAYERS, FAST_FILTERING, HALF_OUTLINE, LOWRES_BLUR, MENU_FREEZE, SINGLE_CLEAR);

    private ClientRows() {
    }

    public static void register(EngineCore core) {
        core.register(SIGN_EMPTY_LINES, SIGN_LETTERS, SIGN_OUTLINES, TINY_LAYERS, HALF_OUTLINE, LOWRES_BLUR, MENU_FREEZE, SINGLE_CLEAR, UNFOCUSED_FPS, LIGHT_BUDGET);
        core.register(SIDEBAR_CACHE, TAB_LIST_CACHE, FRIENDS_CACHE, TEXT_CACHE, FAST_GUI, BOAT_CACHE, EXPLOSION_PARTICLES, EXPLOSION_SOUND_CAP);
        core.register(FAST_FILTERING);
        core.register(AMBIENT_PARTICLE_CACHE, RENDERER_LOOKUP, STILL_SOUND_LISTENER, CLOUDS_IN_VIEW);
    }

    /** Called once the graphics device is known. */
    public static void useBackend(boolean isVulkan) {
        if (!isVulkan) {
            DRAWING.forEach(row -> row.setUnavailable("only on Vulkan"));
            StartupRows.GPU_IDLE_MEMORY.setUnavailable("only on Vulkan");
        }
    }
}
