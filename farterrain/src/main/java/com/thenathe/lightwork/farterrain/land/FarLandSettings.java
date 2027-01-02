package com.thenathe.lightwork.farterrain.land;

import com.thenathe.lightwork.api.LightworkApi;
import com.thenathe.lightwork.api.ModuleSettings.ChoiceSetting;
import com.thenathe.lightwork.api.ModuleSettings.RowCost;
import com.thenathe.lightwork.api.ModuleSettings.ToggleSetting;
import com.thenathe.lightwork.api.ModuleSettings;
import com.thenathe.lightwork.api.WorkProgress;
import java.util.Locale;
import java.util.function.Predicate;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.network.chat.Component;
import org.jspecify.annotations.Nullable;

/**
 * Far terrain's rows on the Far Terrain page (docs/SETTINGS-API.md), declared by the module
 * through the internal API. The switch is on by default since 1.3.1, the owner's choice (it was off
 * before, to keep the picture and cost as they were), and still tagged Experimental. With it off
 * nothing runs, nothing is stored and nothing is drawn.
 */
public final class FarLandSettings {
    public static final String FEATURE = "far_terrain";
    private static final String SECTION = "far_land";
    private static final String AUTO_MEMORY_KEY = "lightwork.option.far_terrain.video_memory.auto_is";
    static final String SEED_SECTION = "far_seed_generation";
    private static final String EXPERIMENTAL = "lightwork.tag.experimental";
    /** Beside this mod the game's features fail on predicted land, so Features keeps the stand-in trees (DECISIONS, seedgen-124). */
    static final String STREAMS_REFLOWING = "streamsreflowing";
    /** The near land this mod draws is what Grass on all sides matches, so the row is on by default beside it. */
    static final String LAMBDA_BETTER_GRASS = "lambdabettergrass";

    /** How far far terrain reaches. */
    public enum Distance {
        KM_1(1024), KM_2(2048), KM_4(4096), KM_8(8192), KM_16(16384);

        public final int blocks;

        Distance(int blocks) {
            this.blocks = blocks;
        }
    }

    /**
     * How large a voxel may look before its tile splits: a tile of level L is drawn from
     * {@code levelDistance << L} blocks out, so a voxel covers about the same few pixels everywhere.
     */
    public enum Detail {
        LOW(128), MEDIUM(256), HIGH(512), ULTRA(1024);

        public final int levelDistance;

        Detail(int levelDistance) {
            this.levelDistance = levelDistance;
        }
    }

    /** The most video memory the quads may take; Auto follows the distance and the detail. */
    public enum VideoMemory {
        AUTO(0), MB_256(256), MB_512(512), GB_1(1024), GB_2(2048), GB_4(4096);

        public final int megabytes;

        VideoMemory(int megabytes) {
            this.megabytes = megabytes;
        }
    }

    /**
     * Background workers that build far terrain's meshes and predict land from the seed, besides
     * the one that stores it. All but two leaves two of the processor's threads to the game.
     */
    public enum Threads {
        AUTO(0), ONE(1), TWO(2), THREE(3), FOUR(4), SIX(6), EIGHT(8), ALL_BUT_TWO(-1);

        public final int count;

        Threads(int count) {
            this.count = count;
        }
    }

    /**
     * How far the player goes before far terrain's levels and the land to predict are worked out round the new place
     * (BuildCentre). It is a slack, not a step: past it they follow the player at that distance.
     */
    public enum BuildAfter {
        AT_ONCE(0), BLOCKS_64(64), BLOCKS_128(128), BLOCKS_256(256);

        public final int blocks;

        BuildAfter(int blocks) {
            this.blocks = blocks;
        }
    }

    /**
     * How far past the Distance a fill from the seed goes on predicting land (its fifth stage,
     * FillPlan): land there isn't drawn, it is ready for travel or a longer Distance. The owner's
     * choices (lightwork-idea.md, notes from play 2026-12-04): 32k, 64k, 128k blocks from the
     * player, and as far as it wants, which is where far terrain's coarsest level ends for the finest
     * Detail ({@link #FARTHEST_FILL_BLOCKS}).
     */
    public enum FirstFill {
        BLOCKS_32K(32_768), BLOCKS_64K(65_536), BLOCKS_128K(131_072), AS_FAR_AS_IT_WANTS(FARTHEST_FILL_BLOCKS);

        public final int blocks;

        FirstFill(int blocks) {
            this.blocks = blocks;
        }
    }

    /**
     * The fill's furthest reach, 256k blocks: where Ultra, the finest Detail, would want land
     * coarser than far terrain's coarsest tiles (TileKey.MAX_LEVEL); past it every Detail draws
     * the same coarsest tiles, and each doubling of the reach costs four times the tiles.
     */
    public static final int FARTHEST_FILL_BLOCKS = 262_144;

    /**
     * How far Keep refining draws full detail (FarLandSettings.refining), shown as that distance
     * (Refining distance; its stored id and values are 1.2.3's Refining passes, so a saved choice
     * loads as it was): each step draws full detail twice as far out as the one before, from the
     * Detail chosen, up to {@link #MAX_REFINED_LEVEL_DISTANCE}.
     */
    public enum RefinePasses {
        ONE(1), TWO(2), THREE(3);

        public final int passes;

        RefinePasses(int passes) {
            this.passes = passes;
        }
    }

    /**
     * How much of the background threads refining may use, of those seed generation has, and the frame rate it waits under.
     * High never waits for the frame rate, so that a computer that is always below it can refine as well. A busy game
     * server pauses it with every one. The frame rate had a row of its own until 2.2.0 (far_terrain.seed_refine_pause).
     */
    public enum RefineImpact {
        LOW(30), MEDIUM(30), HIGH(0);

        /** 0 for never. */
        public final int pausesBelow;

        RefineImpact(int pausesBelow) {
            this.pausesBelow = pausesBelow;
        }

        /** Refining tasks running at once, of {@code workers}: one, half of them, or all. */
        public int workers(int workers) {
            return switch (this) {
                case LOW -> 1;
                case MEDIUM -> Math.max(1, workers / 2);
                case HIGH -> Math.max(1, workers);
            };
        }
    }

    /**
     * The furthest full detail reaches however many passes run, 4 km: Ultra's level distance
     * doubled twice. Further, every tile within a 4 km Distance would be full detail, more video
     * memory than any limit holds.
     */
    public static final int MAX_REFINED_LEVEL_DISTANCE = 4096;

    private static final String REFINE_DISTANCE_KEY = "lightwork.option.far_terrain.seed_refine_passes.";

    public final ToggleSetting enabled;
    /**
     * How far water is shaded: as the near water is (its colour and depth, the land under it seen
     * through, traced reflections, the swell's grain; needs water's scene copy), or plainly, a flat
     * colour by biome and depth with the sky's sheen at glancing angles, which costs a fraction and
     * needs no scene copy. Both ease from the near water's own look at the render distance's edge.
     */
    public enum WaterLook {
        FULL, PLAIN
    }

    public final ChoiceSetting<Distance> distance;
    public final ChoiceSetting<Detail> detail;
    /**
     * Detail follows upscaling: with the world drawn smaller than the window, land goes coarser
     * nearer by the same share, so a voxel still covers the same few drawn pixels. Off by default,
     * as it changes the picture with an upscaler on; without one it does nothing.
     */
    public final ToggleSetting followsUpscaling;
    public final ChoiceSetting<VideoMemory> videoMemory;
    public final ChoiceSetting<Threads> threads;
    public final ChoiceSetting<BuildAfter> buildAfter;
    /** While the player moves fast, only coarse land is predicted, ahead of them; the rest waits until they slow down. */
    public final ToggleSetting holdWhileFast;
    public final ToggleSetting lights;
    /**
     * Ambient occlusion on far land: valleys, cliff feet and forest edges darkened a little by the
     * land round them, as the near land's smooth lighting does up close (far_shadow.fsh). On by
     * default; worked out with the far shadows at half resolution.
     */
    public final ToggleSetting ambientOcclusion;
    public final ChoiceSetting<WaterLook> waterLook;
    /**
     * Fade into the fog: far land fades into the fog and the sky at its far edge, as the near land
     * does at the render distance. On by default; off, it ends crisp against the sky, for players
     * who want it sharp to the end (the haze and mist still lie over it). Only the shaders read it.
     */
    public final ToggleSetting fogBlend;
    /**
     * Grass on all sides: a far grass block's sides take its top's look where the slope goes on in
     * grass, as LambdaBetterGrass draws the near land (FarMesher.slopeGoesOn). On by default while
     * LambdaBetterGrass is installed, off without it (1.3.1, {@link #grassSidesDefault}); a value the
     * player picked stays either way. It changes only which sprite existing faces show.
     */
    public final ToggleSetting grassSides;
    /**
     * In single player, far land from the world's own saved chunks: land played before shows far
     * off without being visited again (SavedLand). On by default: it only shows land the world
     * already has, read in the background.
     */
    public final ToggleSetting fromSaves;
    /**
     * Snow on far terrain: far land shows Almanac's snow as it lies now, by place under its regional
     * weather. Its own row since far-snow-115 (it was under Visual snow, off by default, so far land
     * kept the snow it was seen with unless both were on); the saved name is the old row's, so a
     * value saved before carries over.
     */
    public final ToggleSetting farSnow;
    /** Seed generation: land not visited yet, predicted from the world's seed (off by default). */
    public final ToggleSetting seedGeneration;
    /**
     * On a world's first fill from the seed, far land stays hidden (the game's own fog at the render
     * distance) until its first set of levels is built, so the coarsest level never shows up close.
     */
    public final ToggleSetting waitForDetail;
    public final ChoiceSetting<FirstFill> firstFill;
    /**
     * Predicted land shows the roads and village streets that Milestones has planned there (and, with
     * Groundwork, its village paths), so they don't appear only as the chunks do. On by default; it
     * does nothing without Milestones.
     */
    public final ToggleSetting seedRoads;
    /**
     * Once the fill is done, seed generation keeps going in the background in passes, each refining
     * predicted land a Detail step further than the last, as the owner asked (lightwork-idea.md,
     * part 3): off by default, as it raises far land's video memory and drawing cost pass by pass.
     */
    public final ToggleSetting refining;
    /** With Keep refining: the game's own features (trees, ice spikes, boulders, plants) on the land drawn at full detail, before the passes. */
    public final ToggleSetting refineFeatures;
    public final ChoiceSetting<RefinePasses> refinePasses;
    public final ChoiceSetting<RefineImpact> refineImpact;
    /**
     * Progress on screen: while far terrain works, a display of how far along it is (FarProgress),
     * as a boss bar by default, in the top centre under any real boss bars. On by default, the
     * owner's choice (1.3.7). Beside Doing now, as it shows the same; it covers reading the saved
     * land and building meshes too, so it needs far terrain, not seed generation.
     */
    public final ToggleSetting progress;
    public final ChoiceSetting<WorkProgress.Style> progressStyle;
    public final ChoiceSetting<WorkProgress.Position> progressPosition;

    /** Declares the rows through these settings: the module's own, or core's in its tests. */
    public FarLandSettings(ModuleSettings rows) {
        this(rows, FabricLoader.getInstance()::isModLoaded);
    }

    /** As above, asking {@code modLoaded} which mods are installed. */
    public FarLandSettings(ModuleSettings rows, Predicate<String> modLoaded) {
        enabled = rows.row("far_terrain.enabled").at(ModuleSettings.FAR_TERRAIN_PAGE, SECTION).cost(RowCost.MEDIUM)
            .feature(FEATURE).tag(EXPERIMENTAL).toggle(true);
        distance = rows.row("far_terrain.distance").at(ModuleSettings.FAR_TERRAIN_PAGE, SECTION).cost(RowCost.MEDIUM)
            .feature(FEATURE).needs(enabled).choice(Distance.class, Distance.KM_4);
        detail = rows.row("far_terrain.detail").at(ModuleSettings.FAR_TERRAIN_PAGE, SECTION).cost(RowCost.MEDIUM)
            .feature(FEATURE).needs(enabled).choice(Detail.class, Detail.MEDIUM);
        followsUpscaling = rows.row("far_terrain.detail_follows_upscaling").at(ModuleSettings.FAR_TERRAIN_PAGE, SECTION)
            .feature(FEATURE).needs(enabled).toggle(false);
        videoMemory = rows.row("far_terrain.video_memory").at(ModuleSettings.FAR_TERRAIN_PAGE, SECTION)
            .feature(FEATURE).needs(enabled).choice(VideoMemory.class, VideoMemory.AUTO);
        threads = rows.row("far_terrain.threads").at(ModuleSettings.FAR_TERRAIN_PAGE, SECTION)
            .feature(FEATURE).needs(enabled).choice(Threads.class, Threads.AUTO);
        threads.labels(choice -> choice == Threads.AUTO ? autoLabel(Component.literal(String.valueOf(meshThreads())))
            : choiceName("threads", choice));
        buildAfter = rows.row("far_terrain.build_after").at(ModuleSettings.FAR_TERRAIN_PAGE, SECTION)
            .feature(FEATURE).needs(enabled).choice(BuildAfter.class, BuildAfter.BLOCKS_128);
        lights = rows.row("far_terrain.lights").at(ModuleSettings.FAR_TERRAIN_PAGE, SECTION).cost(RowCost.LOW)
            .feature(FEATURE).needs(enabled).toggle(true);
        ambientOcclusion = rows.row("far_terrain.ambient_occlusion").at(ModuleSettings.FAR_TERRAIN_PAGE, SECTION).cost(RowCost.LOW)
            .feature(FEATURE).needs(enabled).toggle(true);
        waterLook = rows.row("far_terrain.water_look").at(ModuleSettings.FAR_TERRAIN_PAGE, SECTION).cost(RowCost.MEDIUM)
            .feature(FEATURE).needs(enabled).choice(WaterLook.class, WaterLook.FULL);
        fogBlend = rows.row("far_terrain.fog_blend").at(ModuleSettings.FAR_TERRAIN_PAGE, SECTION)
            .feature(FEATURE).needs(enabled).toggle(true);
        grassSides = rows.row("far_terrain.grass_sides").at(ModuleSettings.FAR_TERRAIN_PAGE, SECTION)
            .feature(FEATURE).needs(enabled).defaultFollowsInstalledMods().toggle(grassSidesDefault(modLoaded));
        fromSaves = rows.row("far_terrain.from_saves").at(ModuleSettings.FAR_TERRAIN_PAGE, SECTION).cost(RowCost.LOW)
            .feature(FEATURE).needs(enabled).toggle(true);
        farSnow = rows.row("weather.visual_snow.far").at(ModuleSettings.FAR_TERRAIN_PAGE, SECTION).cost(RowCost.LOW)
            .feature(FEATURE).needs(enabled).toggle(true);
        // Its own section under the switch, so its status and buttons sit with it. Off by default:
        // it keeps processor threads busy while land fills in.
        seedGeneration = rows.row("far_terrain.seed_generation").at(ModuleSettings.FAR_TERRAIN_PAGE, SEED_SECTION).cost(RowCost.HIGH)
            .feature(FEATURE).needs(enabled).tag(EXPERIMENTAL).toggle(false);
        // On by default: it only changes the first minute or two of a world's first fill, and it
        // keeps the coarse stand-ins out of sight then (user, 2026-11-25).
        waitForDetail = rows.row("far_terrain.seed_wait_for_detail").at(ModuleSettings.FAR_TERRAIN_PAGE, SEED_SECTION)
            .feature(FEATURE).needs(seedGeneration).toggle(true);
        // 64k by default, the owner's choice (lightwork-idea.md, notes from play 2026-12-04).
        firstFill = rows.row("far_terrain.seed_first_fill").at(ModuleSettings.FAR_TERRAIN_PAGE, SEED_SECTION).cost(RowCost.MEDIUM)
            .feature(FEATURE).needs(seedGeneration).choice(FirstFill.class, FirstFill.BLOCKS_64K);
        seedRoads = rows.row("far_terrain.seed_roads").at(ModuleSettings.FAR_TERRAIN_PAGE, SEED_SECTION).cost(RowCost.LOW)
            .feature(FEATURE).needsMod("milestones").needs(seedGeneration).toggle(true);
        holdWhileFast = rows.row("far_terrain.hold_while_fast").at(ModuleSettings.FAR_TERRAIN_PAGE, SEED_SECTION)
            .feature(FEATURE).needs(seedGeneration).toggle(true);
        refining = rows.row("far_terrain.seed_refining").at(ModuleSettings.FAR_TERRAIN_PAGE, SEED_SECTION).cost(RowCost.MEDIUM)
            .feature(FEATURE).needs(seedGeneration).tag(EXPERIMENTAL).toggle(false);
        refineFeatures = rows.row("far_terrain.seed_refine_features").at(ModuleSettings.FAR_TERRAIN_PAGE, SEED_SECTION).cost(RowCost.MEDIUM)
            .feature(FEATURE).needs(refining).toggle(true);
        refinePasses = rows.row("far_terrain.seed_refine_passes").at(ModuleSettings.FAR_TERRAIN_PAGE, SEED_SECTION).cost(RowCost.MEDIUM)
            .feature(FEATURE).needs(refining).choice(RefinePasses.class, RefinePasses.TWO);
        refinePasses.labels(choice -> refinedDistanceLabel(detail.get(), choice));
        refineImpact = rows.row("far_terrain.seed_refine_impact").at(ModuleSettings.FAR_TERRAIN_PAGE, SEED_SECTION)
            .feature(FEATURE).needs(refining).choice(RefineImpact.class, RefineImpact.LOW);
        progress = rows.row("far_terrain.progress").at(ModuleSettings.FAR_TERRAIN_PAGE, SEED_SECTION)
            .feature(FEATURE).needs(enabled).toggle(true);
        progressStyle = rows.row("far_terrain.progress_style").at(ModuleSettings.FAR_TERRAIN_PAGE, SEED_SECTION)
            .feature(FEATURE).needs(progress).choice(WorkProgress.Style.class, WorkProgress.Style.BOSS_BAR);
        progressPosition = rows.row("far_terrain.progress_position").at(ModuleSettings.FAR_TERRAIN_PAGE, SEED_SECTION)
            .feature(FEATURE).needs(progress).choice(WorkProgress.Position.class, WorkProgress.Position.AUTO);
        progressPosition.labels(choice -> choice == WorkProgress.Position.AUTO
            ? autoLabel(choiceName("progress_position", progressStyle.get().automaticPosition())) : choiceName("progress_position", choice));
        videoMemory.labels(choice -> choice == VideoMemory.AUTO
            ? autoLabel(Component.translatable(AUTO_MEMORY_KEY, automaticMemory() >> 20)) : choiceName("video_memory", choice));
    }

    /**
     * How far the build centre may lag behind the player. Never more than full detail reaches, so that a coarse Detail
     * doesn't leave the land beside the player a level coarser than the next.
     */
    public int buildSlack() {
        return Math.min(buildAfter.get().blocks, detail.get().levelDistance);
    }

    public boolean holdsBackWhileFast() {
        return holdWhileFast.get() && seedGeneration.get();
    }

    /** "Auto: 6". The rows' own names say Auto, so what it comes to is in the same words as the other choices. */
    private static Component autoLabel(Component comesTo) {
        return Component.translatable("lightwork.option.far_terrain.auto_is", comesTo);
    }

    private static Component choiceName(String row, Enum<?> choice) {
        return Component.translatable("lightwork.option.far_terrain." + row + "." + choice.name().toLowerCase(Locale.ROOT));
    }

    /** Grass on all sides' default: on beside LambdaBetterGrass, whose near grass it matches, off without it. */
    static boolean grassSidesDefault(Predicate<String> modLoaded) {
        return modLoaded.test(LAMBDA_BETTER_GRASS);
    }

    /**
     * A Refining distance choice as the distance full detail reaches with it at this Detail, marked
     * as the most once it reaches {@link #MAX_REFINED_LEVEL_DISTANCE}: "1 km", "4 km (most)".
     */
    static Component refinedDistanceLabel(Detail detail, RefinePasses choice) {
        int blocks = (int) PredictedLand.refinedDistance(detail.levelDistance, choice.passes);
        Component distance = blocks < 1024
            ? Component.translatable(REFINE_DISTANCE_KEY + "blocks", blocks)
            : Component.translatable(REFINE_DISTANCE_KEY + "km", blocks / 1024);
        return blocks >= MAX_REFINED_LEVEL_DISTANCE ? Component.translatable(REFINE_DISTANCE_KEY + "most", distance) : distance;
    }

    /**
     * The note under the refining rows when Streams Reflowing is installed, or null without it.
     * Features changes nothing then; the note only says why the stand-in trees stay.
     */
    static @Nullable Component refineFeaturesNote(Predicate<String> modLoaded) {
        return modLoaded.test(STREAMS_REFLOWING)
            ? Component.translatable("lightwork.option.far_terrain.seed_refine_features.streams_reflowing")
            : null;
    }

    static FarLandSettings declare() {
        return new FarLandSettings(LightworkApi.rows());
    }

    /** For QA: a video memory budget in place of the setting's, 0 for none (FarLand.videoMemoryForQa). */
    static volatile long budgetForQa;

    /**
     * The video memory the quads may take, in bytes: what the row says, or with Auto what the land
     * takes at this Detail, with Keep refining at the detail its last pass reaches.
     */
    long videoMemoryBytes() {
        if (budgetForQa > 0) {
            return budgetForQa;
        }
        int megabytes = videoMemory.get().megabytes;
        return megabytes == 0 ? automaticMemory() : (long) megabytes << 20;
    }

    /** What Auto comes to with the distance and detail that are set. */
    private long automaticMemory() {
        float levelDistance = detail.get().levelDistance;
        if (seedGeneration.on() && refining.on()) {
            levelDistance = PredictedLand.refinedDistance(levelDistance, refinePasses.get().passes);
        }
        return automaticMemory(distance.get().blocks, levelDistance);
    }

    /** What Auto goes up to for finer detail: past it the detail gives way instead (MemoryFit). */
    private static final long MOST_AUTOMATIC_BYTES = 1024L << 20;
    /** A tile's mesh over hills and woods, with some room (head-to-head: 1 km of full detail took 240 to 371 MB). */
    private static final long TILE_BYTES = 128L << 10;

    /**
     * Auto: 64 MiB per kilometre and at least 256 MiB, or more where the land's tiles at this level
     * distance take more, up to {@link #MOST_AUTOMATIC_BYTES}; in whole pages.
     */
    static long automaticMemory(int distance, float levelDistance) {
        double tiles = 0.0;
        double inner = 0.0;
        for (int level = 0; level <= TileKey.MAX_LEVEL && inner < distance; level++) {
            double outer = level == TileKey.MAX_LEVEL ? distance : Math.min(distance, (double) levelDistance * (1 << level));
            double span = TileKey.span(level);
            tiles += Math.PI * (outer * outer - inner * inner) / (span * span);
            inner = outer;
        }
        long pages = (long) Math.ceil(tiles * TILE_BYTES / FarGpu.PAGE_BYTES);
        long byDistance = Math.max(256L, distance / 1024 * 64L) << 20;
        return Math.max(byDistance, Math.min(MOST_AUTOMATIC_BYTES, pages * FarGpu.PAGE_BYTES));
    }

    /** Mesh and prediction workers for this machine. */
    int meshThreads() {
        return meshThreads(threads.get(), Runtime.getRuntime().availableProcessors());
    }

    /**
     * Auto is half the processor's threads less two, one to eight (a quarter, one to four, up to
     * 1.1.4): six of sixteen, two of eight, one of four. A count is never more than the processor
     * has (DECISIONS, seedgen-speed-115).
     */
    static int meshThreads(Threads choice, int processors) {
        return switch (choice) {
            case AUTO -> Math.clamp(processors / 2 - 2, 1, 8);
            case ALL_BUT_TWO -> Math.max(1, processors - 2);
            default -> Math.clamp(choice.count, 1, Math.max(1, processors));
        };
    }
}
