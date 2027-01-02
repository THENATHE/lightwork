# Settings API

How Lightwork code reads settings, reacts to changes, reports a feature's state, and adds its own rows and pages. Everything here is in `com.thenathe.lightwork.config` unless another package is named. PLAN and DECISIONS are working documents that are not in the public repository.

## Reading a value

Every built-in option is a field of `LightworkOptions`, with its default from PLAN section 5:

```java
if (LightworkOptions.LIGHTING_MODE.get() == LightingMode.GRID) {
    int reach = LightworkOptions.SHADOW_REACH.value();             // blocks
    float darkness = LightworkOptions.SHADOW_DARKNESS.value();     // 1.0 = 100 %
    ShadowDetail detail = LightworkOptions.SHADOW_DETAIL.get();
}
```

- Types: `BoolOption` (`on()`), `EnumOption<E>` (`get()`), `IntOption` (`value()`), `FloatOption` (`value()`). All have `get()`, `set(v)`, `reset()`, `isChanged()`, `defaultValue()`.
- Percentages are stored as fractions: 100 % is `1.0`, 200 % is `2.0`. Grade sliders: exposure in stops, hues in degrees, the rest fractions around 0 (channel strengths around 1).
- Values are `volatile`, safe to read on any thread. `set` clamps and snaps to the option's range and step.
- `option.active()` says whether the option matters right now (its master switch is on, and so on). The value is kept either way; a renderer can use `active()` or check the master switch itself.
- Colour grading: `LightworkOptions.grade(GradeTime.DAWN)` returns the 16 sliders for that time; `GradeTime.ALL_DAY` is the single grade used in "All day" mode. `GRADE_SCHEDULE` says which applies. `GradeTemplates.apply(template, schedule)` fills the sliders the page edits from one of `GradeTemplates.ALL` (the four times by time of day, the whole-day set otherwise); `GradeTemplates.matching(schedule)` names the template they still match. Templates are not a mode and are never saved; only the slider values are. `TONE_CURVE` is independent of the schedule: a film curve runs with grading off too.
- Storms (0.1.7): each storm type has two rows, `LightworkOptions.storm(StormType.BLIZZARD).fog()` (Light, Normal, Dense, Very dense) and `.clouds()` (Off, Follow density). Render code reads them from `RenderSettings.weather().storms()`, whose `rainFog(thunder)`, `snowFog(thunder)` and `sandFog(thunder)` give the fog's multiple (Normal is exactly 1) and `rainClouds`, `snowClouds` and `sandClouds` the share of the storm's mist or dust kept, each blending the calm and the thundery type by the thunder level.
- Modded dimensions: `DimensionOptions.isOn("modid:dim", Aspect.SHADOWS)`. Vanilla and unseen dimensions are always on. Call `DimensionOptions.notice(id)` when the player enters a dimension (the settings module already does this on world change).

## Reacting to changes

Three ways, pick whichever suits:

```java
// 1. One option: old and new value, on the thread that changed it (the render thread from the screen).
LightworkOptions.SHADOW_DETAIL.addListener((oldValue, newValue) -> shadowMaps.resize(newValue));

// 2. Any option.
LightworkConfig.registry().addListener(option -> renderSettingsDirty = true);

// 3. Polling, no listener: rebuild a snapshot only when the counter moved.
long seen = LightworkConfig.registry().changeCount();
```

Listeners only run when a value really changes. Loading the file does not run them (read the values after `LightworkConfig.init()`).

**Suggested `RenderSettings` feed (core-render owns it):** once per frame, compare `registry().changeCount()` (and `PreviewTime.current()`) with the values the current snapshot was built from; if either differs, build a new immutable `RenderSettings` from the `LightworkOptions` fields and swap it in. That keeps option reads out of hot shader-uniform code and needs no locking. A resolution or distance change that needs new GPU resources can use a per-option listener instead.

## Feature state ("Coming soon", errors, stepping aside)

Each option belongs to a `Feature` (by default one named after the option; groups share one, see the table below). Every feature starts **Ready** (since the integration pass: every feature is built; the "Coming soon" state, last used for TAA until 0.1.5, went in 1.3.7). Owners report problems and other mods taking over:

```java
Feature.of("large_water_textures").markUnavailable("Big Water is installed, so it draws large water itself.");
Feature.of("weather.precipitation").markHandledBy("Particle Rain");           // row says "Handled by Particle Rain"
Feature.of("bloom").markFailed("Couldn't build the bloom buffers.", this::retryBloom); // reason + Retry button
```

- `RowState` is one of `Ready`, `Unavailable(reason)`, `HandledBy(modName)`, `Failed(reason, retry)`. A choice with a feature of its own that is unavailable is tagged "Unavailable" (or "Handled by ...") in its list. Reasons are plain English or translation keys (a key with a translation is translated; anything else shows as written).
- The first option registered for a feature is its **lead row**: it shows the reason and the Retry button. The other rows of the feature are greyed out.
- Retry puts the feature back to Ready and runs your callback; call `markFailed` again if it fails again. Use a growing delay for automatic retries (PLAN section 3).
- **What a row comes to** (`RowOutcome`): rows with Automatic, the engine module's rows and rows that are not working say so beside their value ("Automatic: on", "On: not working", "Off after a restart"). It is worked out from the value and the `RowState`, so an owner only has to report the state, through `Feature.stateFrom` or `EngineSettings`:
  - `Partly(reason)`: on, but some of it is done the usual way. `NotWorking(reason)`: on, but another setting or mod that the player can change keeps it from having an effect. `LeftOff(reason)`: Automatic leaves it off.
  - `RestartNeeded(text)`, `RejoinNeeded()` and `ReloadsOnClose()` are three different things to a player, each with its own words and colour. Don't use one of them for something else that is missing. With `RestartNeeded(text, willBeOn)` the value says it and there is no line.
- Render features report through `render.api.RenderFeatureStatus`, which handles the retries and the growing delay (docs/ARCHITECTURE.md, "Feature states and errors"). Modules that aren't render features, such as the overlays module, report on `Feature.of(id)` directly and retry on the next resource reload.
- Feature ids: an option that is the only one of its row uses its own id (`water.palette`, `weather.polar_lights`); options that share a row name it with `.feature("...")`, a flat id (`shadows`, `bloom`). Feature ids are never saved.
- An enum choice can have a feature of its own: TAA is `Feature.of("taa")` inside the anti-aliasing option, so a TAA failure shows on its choice while FXAA keeps working. `EnumOption.choiceState(choice)`.

### Built-in feature ids

| Feature id | Options |
|---|---|
| `pixel_lock` | `general.pixel_lock.shadows` (on Lighting and Shadows) and `general.pixel_lock.sunbeams` (on Glow and Sunbeams). Until 2.0.0-alpha.3 there were rows for glint, caustics and the water's surface too, and `general.pixel_lock` over them all; those effects are always locked now, and the saved values stay in the file, unread |
| `fxaa`, `taa` | `general.anti_aliasing` (the TAA choice is gated by `taa`) |
| none | `general.smooth_gradients` (on; its line under the row is `SmoothGradients.status`, for HDR and Soft highlights, which don't need it) |
| `upscaling` | `general.upscaling` (Off, Bilinear, FSR 1, FSR 3 Experimental), `general.render_scale` (50 to 100, format `RENDER_SCALE`: AMD's named points labelled), `general.upscale_sharpness` (FSR 1 and FSR 3; 0 skips RCAS). Section `upscaling` on General (fsr-121) |
| none | `general.hdr` (off; its line under the row is `HdrOutput.status`), `general.hdr_white` (named step Automatic, 80 to 500 nits), `general.hdr_peak` (Automatic, 250 to 4,000 nits), `general.hdr_glow` (0 to 1). Section `hdr` on General. Format `NITS` |
| `general.natural_foliage` (World colours since 2.2.0: the greens and the fog of other mods' biomes) | itself (`render.pipeline.MenuReload` reloads resources once when the settings close, for `engine.client.texture_cap`, its size and `engine.client.packed_unifont`) |
| Mac troubleshooting (diag097) | `general.mac.vanilla_terrain_shading` (off) and seven parts, each on: `general.mac.terrain_water`, `general.mac.terrain_caustics`, `general.mac.terrain_glass`, `general.mac.terrain_shadows`, `general.mac.terrain_light`, `general.mac.terrain_fog`, `general.mac.terrain_sway`. Section `compatibility/mac`; read by each resource reload through `render.pipeline.TerrainParts` (defines in `include/terrain_parts.glsl`), not per frame; the parts are disabled while vanilla terrain shading is on. No feature ids |
| `sky` | `sky.palette` (default Computed since defaults098) |
| `sky.falling_stars` | one |
| none | `sky.sun_and_moon_size` (Vanilla, 4x, 3x, 2x, 1x: fifths of the game's width; `SunAndMoonSize.scale()`, in shaders `LightworkUpscale.w`) |
| `clouds` | `sky.clouds`, `sky.cloud_layers` (default 2 since defaults098) |
| `coarse_land` | `general.speed_ups.coarse_land` (Coarser land in the dark, on; on the Optimizations page; needs Sodium and a card with a shading rate for each face, or it is greyed out) |
| `atmospheric_fog` | `fog.look`, `fog.density`, `fog.biome_haze_tint`, `fog.sun_glow` |
| `fog.mist_banks` | one |
| `bloom` | `lighting.halo`, `lighting.halo_strength` |
| `lighting.glow_heat`, `lighting.night_tone` | one each |
| `heat_shimmer` | `lighting.heat_shimmer` (0.9.9, shimmer099; on) |
| `light_rays` | `lighting.sunbeams`, `lighting.sunbeam_strength`, `lighting.sunbeam_rate` (`every_frame`, `rate_120`, `rate_60`, `rate_30`; also for the beams of lamps), `lighting.sunbeam_quality` (also sets the underwater sunbeams' resolution; its choice `ray_traced` has the state of `ray_traced_sunbeams`, which is that of `ray_tracing` and then of `light_shafts`) |
| `ray_traced_sunbeams` | `lighting.sunbeam_frames` (2; only with `lighting.sunbeams` on and `lighting.sunbeam_quality` and `lighting.mode` both on Ray Traced) |
| `light_shafts` | `lighting.lamp_shafts` (on; only with `lighting.sunbeam_quality` and `lighting.mode` both on Ray Traced) |
| `underwater_rays` | `lighting.underwater_sunbeams` (as strong as `lighting.sunbeam_strength` says, times `UNDERWATER_SUNBEAM_SHARE`) |
| `glint` | `lighting.glint_water`, `lighting.water_sparkle`, `lighting.glint_water_softness`, `lighting.glint_water_intensity`, `lighting.glint_ice_snow`, `lighting.glint_metal_glass`, `lighting.glint_sand_stone`, `lighting.glint_ores` (0.9.9, shimmer099: on; ores and crystals, which `lighting.glint_sand_stone` covered before), `lighting.ore_sparkle` (oreglint: `still` or `gentle`, default `gentle`), `lighting.glint_ground_softness`, `lighting.glint_ground_intensity`, `lighting.submerged_glint` (the four sliders, followb097: 0 to 1 in 1% steps, default 0.5; `config.GlintScale` says what each value means; glint under water follows the water's two. They replace `lighting.glint_softness`, removed in 0.9.7: schema 3 carries a changed value over to `lighting.glint_water_softness` and keeps the old one in the file, unread) |
| `colour_grading` | `colour_grade.schedule`, `colour_grade.tone_curve` and every grade slider |
| `shadows` | `lighting.mode`, `.light_model`, `.darkness`, `.sun_brightness`, `.sunlight_colour`, `.reach` (64 to 512 in 16s, default 192 since defaults098, was 256), `.detail` (Fastest to Ultra, and Custom since shadows-cpu-120: Experimental, High), `.custom_size` (shadows-cpu-120: the typed size for Custom, 512 to 16384 in 512s, default 6144; a field to type into, `IntOption.typed`; shown only with Custom; its line says the video memory and, when the card couldn't make it, the size in use), `.realtime_updates` (`GLIDING` default, `PER_SECOND_20` to `PER_SECOND_100`, `EVERY_FRAME`; shown only in Realtime), `.glide` (not shown in Realtime), `.redraw` (shadows-cpu-120: `SUN_MOVEMENT` default, `TIMED`), `.redraw_angle` (0.05° to 5° in 0.05s, default 0.5°; By sun movement only), `.redraw_seconds` (0.1 to 20 s in tenths, default 2 s; Timed only) |
| `mob_shadows`, `underwater_shadows` | `shadows.mobs`, `shadows.in_water` |
| `water.palette` (default Enhanced since defaults098), `water.biome_depth_colour` | one each |
| `reflections` | `water.reflection_kind` (`CURRENT` default, `SCREEN_SPACE`, `RAY_TRACED`; the second has the state of `screen_space_reflections`, the third that of `ray_traced_reflections`, which is that of `ray_tracing` and then of `traced_reflections`), `water.mirrors`, `water.ice_mirrors`, `water.mirror_detail` (steps, with every kind), `water.mirror_strength` |
| `screen_space_reflections` | `water.smooth_mirrors` (on; shown unless the kind is Current) |
| `traced_reflections` | `water.reflection_reach` (16 to 80 blocks in 16s, default 64; shown only with Ray Traced) |
| `water.edge_foam`, `water.edge_foam_blocks_only` (on; needs Edge foam; 0.9.7), `water.foam_min_blocks` (0 to 16 water blocks, default 1; shown while Edge foam or Enhanced water is on; 1.3.5), `water.foam_motion` (`STATIONARY`, `DRIFTING`; 0.1.6; default Drifting and no longer Experimental since defaults098), `water.ocean_waves` (0.1.7; on and no longer Experimental since defaults098), `water.shore_run_up` (1 to 2 blocks in quarter blocks, default 1; needs Ocean waves; 0.9.7), `water.shore_film` (`WATER`, `FOAM`, `FOAM_IN_WATER_OUT`; default Water; needs Ocean waves; 0.9.9), `water.wave_foam` (25 to 200 %, default 100 %; needs Ocean waves; 0.9.7), `water.caustics`, `water.floating_leaves`, `water.lava_crust`, `water.lava_crust_underground` (2.2.0; on; needs Lava crust; every dimension but the Nether), `water.underwater_blur`, `water.jump_splash` | one each |
| `large_water_textures` | `water.large_textures`, `water.large_water_scale` (water and lava since 2.2.0) |
| `sway` | `vegetation.sway_grass`, `.sway_plants`, `.sway_leaves` (all on since defaults098) |
| `vegetation.sway_lanterns` | `vegetation.sway_lanterns` (on; section `sway`; lanterns, chains and hanging signs; its own feature because it needs no draw parameters; 0.9.9) |
| `vegetation.ground_leaves` | `vegetation.ground_leaves` (on; section `forest_floor`; 0.9.9) |
| `particles` | `particles.density` |
| `particles.enhanced_fire`, `particles.ember_veins`, `particles.burn_marks`, `particles.enhanced_water` | one each (`particles.burn_marks`, fire097: on by default, needs Enhanced fire like `particles.ember_veins`; before 0.9.7 the marks came with Enhanced fire itself) |
| `ambient_particles` | `particles.firefly_swarms`, `.dust`, `.pollen`, `.spores` |
| `particles.falling_leaves` | `particles.falling_leaves` (on; section `ambient`; handled by Falling Leaves when that mod is installed; 0.9.9) |
| `weather.precipitation`, `weather.density`, `weather.rain_mist`, `weather.storm_atmosphere`, `weather.drifting_sand`, `weather.sand_drifts` (1.3.7), `weather.sandstorms`, `weather.polar_lights` (shown as Aurora borealis since 0.1.7), `weather.meteor_nights`, `weather.far_fireworks` | one each |
| `lightning` | `weather.cloud_lightning`, `weather.branching_lightning` (0.9.9, storm099; both on; in the Storms section after Storm atmosphere). Read as `RenderSettings.weather().storms().lightning()`; `RenderFeature.LIGHTNING` reports for both. |
| `weather.storms.<type>.fog`, `weather.storms.<type>.clouds` for `rain`, `thunderstorm`, `snow`, `blizzard`, `sandstorm`, `haboob` | one each (0.1.7). Fog defaults (defaults098): Light for rain, snow and sandstorm, Normal for thunderstorm, blizzard and haboob. The rows share the labels Fog density and Mist (Sandstorm dust for the sandstorm and haboob; both were Cloud particles before 1.3.7, under the same saved names); the Storms section's sub-heading names the storm. Sandstorm and haboob fog is handled by Immersive Storms, and their clouds by whichever of Immersive Storms and Particle Rain is loaded (`WeatherCompat.sandstormHandler`). |
| `weather.mist_distance`, `weather.mist_layers` | one each. They shape the Mist field, the one way all ground-following mist is drawn since 1.3.7 (it draws no particles, so it doesn't follow the Particles amount): Mist in rain and snow, Sand drifts, each storm's Mist and Sandstorm dust rows, Ash haze and the End's Mist decide whether there is any, and both rows grey out with all of them off. `weather.mist_style` (0.9.7: 3D puffs, Mist field, Classic billboards) went in 1.3.7; a saved value is kept in the file, unread. |
| `weather.rain_drips`, `weather.wall_streaks` | one each (0.1.6; need particles on, whatever Rain and snow is; the streaks are handled by Particle Rain when it is loaded) |
| `weather.snowy_leaves` | `weather.snowy_leaves` (on; section `details`, after `weather.puddles`; 0.9.9, snowleaves099). A shader effect, so it needs neither particles nor Rain and snow. Read as `RenderSettings.weather().snowyLeaves()` |
| `glass_weather` | `weather.glass` (0.1.6; whatever Rain and snow is; handled by Weather Glass when it is loaded). `weather.glass_frost` and `weather.glass_dust` were rows of their own until 2.2.0. `weather.glass_breath` was removed before release and `weather.glass_style` (Rain on glass) in 0.1.7; `weather.glass_detail` went after 2.0.0-alpha.3, as did `particles.snow_sand_sprites`, since the resource pack decides. Saved values are kept in the file, unread. |
| `outlines` | `outlines.enabled`, `.colour`, `.intensity`, `.size`, `.saturation`, `.diffusion`, `.worn_armour`, `.hide_shimmer` (on since defaults098), `.trim_colours` |
| `shapes` (3D Details) | `shapes.worn_armour`, `.animal_gear`, `.clothing`, `.player_skins` (left to 3D Skin Layers), `.layer_thickness` (pixels), `.distance`, `.mace`, `.ladders`, `.rails`, `.sugar_cane`, `.flat_blocks`, `.block_thickness`, `.cactus_arms`, `.branches`, `.roots`, `.knots`, `.fungi`, `.twigs`, `.pebbles`, `.hanging_threads`, `.cobweb_corners`, `.small_icicles`, `.sea_life`. How many there are of each, a share from 0 to 1 of the places where one could be: `.cactus_arms_amount`, `.branches_amount`, `.roots_amount`, `.knots_amount`, `.fungi_amount`, `.twigs_amount`, `.pebbles_amount`, `.hanging_threads_amount`, `.cobweb_corners_amount`, `.small_icicles_amount`, `.sea_life_amount`; each needs its own switch. Read as `RenderSettings.shapes().extras()` |
`.trim_colours`. `RenderFeature.MENU_OUTLINES` (`menu_outlines`) has rows of its own: `outlines.menus` (2.2.0; on; needs `outlines.enabled`) and `outlines.menu_size` (2.2.0; 1.0, 0.25 to 3; needs `outlines.menus`). Read as `RenderSettings.outlines().inMenus()` and `.menuSize()` |
| `dimensions.nether.ash_haze` | `dimensions.nether.ash_haze` (1.3.7; on; section `nether`; started from Dust specks Below ground, on unless that was Off) |
| `dimensions.nether.lava_crust` | `dimensions.nether.lava_crust` (2.2.0; on; section `nether`, and listed again on the Water page after `water.lava_crust_underground`; needs `water.lava_crust`). Read as `RenderSettings.water().netherLavaCrust()` |
| `end_haze`, `end_sky_glow`, `end_tint`, `end_motes`, `end_mist` | `dimensions.end.*` (`end_mist`, 1.3.7, started from Motes) |
| `modded_dimensions` | every per-dimension switch |
| `far_shadows` | `shadows.far` |
| `far_terrain` | `far_terrain.enabled` (off, Experimental), `.distance` (`km_1` to `km_16`, `km_4`), `.detail` (`low` to `ultra`, `medium`), `.video_memory` (`auto`, `mb_256` to `gb_4`), `.threads` (`auto`, `one` to `four`), `.lights` (on; ft-r3), `.water_look` (`full`, `plain`; `full`; far-water-r4), `.fog_blend` (on; 1.3.0, Fade into the fog), `.progress` (on; 1.3.7, Progress on screen, in the Seed generation section above Doing now), `.progress_style` (`boss_bar`, `verbose`, `compact`; `boss_bar`), `.progress_position` (`auto`, `top_left`, `top_centre`, `top_right`, `middle_left`, `middle_right`; `auto`): declared by the far terrain module through `ModuleSettings` (ft-r2). The 1.0.7 ids `fog.far_terrain` and `water.far_terrain` and the far water extras went in 1.0.8; a saved value stays in the file, unread |

## One list for lights and shadows

Lightwork's and the lighting module's settings are one list. Where they did the same thing they are one row, and the lighting module's renderer gets its old switches from it.

- `MatchingMods` is the table of mods with the same effect as a row of Lightwork's own, by id. While one is installed the row says "Handled by" and `isOurs(option)` is false, which is what the drawing code asks. `option.editable()` is what a screen asks before it lets a control be used: a row with Automatic stays usable while another mod handles it.
- `LightOptions` has the rows that came from the lighting module or are new with it, `OptimizationOptions` the ones for the Optimizations page. The three that Lightwork's code already used are in `LightworkOptions`: `LIGHTING_MODE` (Vanilla, Grid, Realtime, Ray Traced), `MOB_SHADOWS` and the `Automatic` speed-ups.
- `LightingPlan` turns the choices into what is drawn: which renderer does the sun, whether lamps cast shadows, which mobs do and how far, the size of the sun's map. It is the only place that decides which method serves which light. Both renderers ask it, and a method added later goes in here.
- `RenderSettingsFeed` reads it for Lightwork's side. For the lighting module's side `LightingSwitches` implements `api.LightSettings`: every id the lighting module ever had, read from and written to the rows. The lighting module's `SettingsStore` keeps `LightingSettings` at those values, and F7, which used to open the lighting module's own screen, opens this one on Lighting and Shadows (`LightSettings.screen`).
- An id the lighting module declares that `LightingSwitches` doesn't know is saved under `modules.lighting` and shows nowhere. Give it a row, and an entry in `LightingSwitches`, to have it in the list.

`lights.dynamic_shadows` (Shadows from held lights, on) and `lights.hide_own_shadow` (No shadow of yourself, on, works while the first or `lights.draw_held` does) are for LambDynamicLights and hidden without it. The first follows Torch shadows, `lights.torch_shadows`, so it does nothing while those are off.

`lights.casts.*` ("Which lights cast shadows": `ender_chest_and_brewing_stand`, `respawn_anchor`, `vaults_and_trial_spawners` and `lava` on, `amethyst`, `end_rod`, `lava_cauldron` and `sea_pickles` off) say whether blocks and mobs cast shadows in the light of these blocks, whatever state they are in. They are greyed out while Torch shadows is off and never change the light. All other lights go by the lighting module's `LightShadowRule`, and `docs/LIGHT-SHADOWS.md` lists every one of them. `OldLightingSetting.CASTING_LIGHTS` has the ids for core and `ShadowGroup` the blocks behind them.

`lights.draw_held` (Held lights shine like lamps, off) has the lighting module draw held and moving lights as lamps that move, always with shadows. It needs LambDynamicLights to know what glows, and Torch shadows. That mod's API can't switch its own lights off, so the player has to, and as long as they are on the row says that it waits and nothing changes: `LightSettings.Part.HELD_LIGHTS` reports `RestartNeeded` with that text. Code that lights something which isn't terrain by a light level asks `api.MovingLights.addTo` for what these lights add.

`shadows.realtime_updates` (Shadow updates) says how often the sun's map is drawn in Realtime while the sun moves, and is only listed there. `LightingPlan.sunMapUpdates` is what code asks. In Ray Traced it comes to Gliding or Every frame by Gliding shadows (`shadows.glide`), which Realtime doesn't list, so that no two rows decide the same thing. Until schema 10 Gliding shadows did for both: a file with it off gets Every frame here and keeps its value for the other modes.

A choice that is gone can still be read: `EnumOption.builder(...).formerChoice("realtime_plus", LightingMode.REALTIME)` has that stored name count as another choice, without a new schema.

`lights.skip_hidden` (Skip hidden light, on) leaves out lamps with no way through the air to the camera and what colours the sun's light where the sky can't be seen. The picture is the same with and without.

`shadows.sun_rays_at_edges` (Sun rays only at shadow edges, off) is for the Ray traced choice of the sun: a spot sends rays only where the shadow map leaves open whether the sun gets there, and none if it faces away from the sun. `shadows.sun_traced_everywhere` (Fully ray traced sun and moon, off) sends rays as far as `shadows.reach`, and for all lamps and mobs, with no shadow map left but far terrain's; it reads as on only while the sun is ray traced, and setting it to true turns that on.

`shadows.smooth_rays` (Smooth ray traced edges, on) has the four pixels of a 2x2 square share the rays they send to a lamp, held or not. With one ray for each shadow a lamp then counts as 0.07 blocks in radius, with more as `shadows.light_size`. It does nothing to the sun and to shadow maps, and changes at once.

`lights.together` (Light everything in one go, on) is only about speed: `LampsTogether` draws all lamps with shadow maps at once. Up to 6 % of the pixels differ from one lamp after the other, nearly all of them by 1 of 255.

### What a row can say

`option.state()` is what the screen shows, `EnumOption.choiceState(choice)` the same for one choice:

| `RowState` | When |
|---|---|
| `READY`, `Failed`, `HandledBy` | as for features, above |
| `Unavailable(reason)` | not here: the graphics card, a missing mod (`needsMod`), the backend, or `RowState.NOT_BUILT` for a row whose feature doesn't exist yet |
| `RestartNeeded(text)` | chosen, and works from the next start on |
| `Forced(tagKey)` | another choice decides it; `effective()` is what is drawn, `get()` the player's own value, which is what is saved |

`editable()` says whether the control works. Renderers read `effective()`, or `LightingPlan`, never `get()`, where a row can be forced. `hiddenWithoutItsMod()` is for rows of a mod that isn't there and that aren't worth listing (LambDynamicLights'); the search still finds them.

The screen writes the reason under the row, greys the control and, for `Forced`, shows what is drawn and names the setting that decides it.

### Adding a row

1. Register it like any option (below). Its page and section are where it shows; nothing has to be written for the screen.
2. `SettingsLayout` only holds what differs from the order of registration: give the row a place there if it should stand between others, and a group on the Optimizations page if it saves work. A row on two pages is one option, `Row.mirror` marks the second place, and it counts once. `SettingsLayoutTest` fails for an option without a place.
3. Its texts go in `assets/lightwork/lang/en_us.json`.
4. If the feature comes later, add `.notBuilt()` (`.choiceNotBuilt(choice)` for one choice). The row is listed with "Not built yet" where its control would be; a choice that isn't built is left out of the list. The package that builds it calls `option.markBuilt()`, `markChoiceBuilt(choice)`, or `LightworkApi.light().built(id)` from a module.

Defaults that differ on slow graphics cards are `.slowDefault(value)`; `.followsDefault()` keeps the row on its default until the player picks a value, as the lighting module's settings did.

### Pages

`SettingsLayout.PAGES` has the pages in order and `SettingsLayout.sections(page, registry)` their sections with rows, those of the Optimizations page included. `pagesOf(option)`, `homeOf(option)`, `resetOptimizations` and `turnOffOptimizations` are there for the screen. The screen, the search and Sodium's pages all list what these give.

- `lightwork.section.<section>.about`, when it exists, is a note at the top of that section.
- `.below(optionId)` puts a row right under another one, and package-private `alsoOnOptimizations(section)` mirrors one there without an entry in the plan. The engine module's rows use both.
- A row that is listed twice says so at the end of its description ("Also on: ..."), and the search shows it once, on its home page.

### A part with a file of its own

The engine module keeps its settings itself, since a server needs them without this config. `EngineSettings` in core implements `OutsideSettings` over its store and connects it at client start (`LightworkConfig.registry().connect(part)`), under its id with `engine.` before it (`culling.` ids stay as they are). An optimization needs no row here: `addMissingRows` makes one for each that has none, in the section of its `OptimizationGroup`, with its details under it, and puts any other setting under Measuring. Rows in `OptimizationOptions` are for a control or text of their own. Those are registered as not built; from then on they read, write and reset through it, show its state, and are never written under `options`. They are in the same file, under `engine`, which the store reads and writes itself (`SettingsStore`, through `SettingsFile` in `api`), on a dedicated server too.

## The shadows setup

`config.ShadowSetup` holds the answers of the shadows setup as data: `qualityRows`, `intensityRows` and `distanceRows` each give a list of `Row`s, a row being its group, the id of an option and one value for each step. A value is written as in the file; null is the row's default. `gui.ShadowSetupScreen` only asks, and `ShadowSetup.apply(answers)` sets the values as the player's own choices and saves.

- **Adding a row:** one line in the list it belongs to, for every type it applies to. The summary, "Custom" and the tests take it from there. Quality is for what costs speed, memory or time to settle; Intensity only for what doesn't.
- **Adding a group:** a constant in `ShadowSetup.Group`, its rows, and the text `lightwork.shadow_setup.group.<name>`.
- **Rows with a new default:** Normal is null for every row of Intensity, so it follows. `ShadowSetupTest` fails if Subtle or Strong are no longer on their sides of it, or if Grid at Medium is no longer what the mod starts with.
- **Values a row can't take here:** a type whose `choiceState` isn't usable is shown with the reason and can't be chosen. A row that something else handles is still set, and applies when that is gone.

## Adding options (modules, phase-2 features)

```java
public static final BoolOption REBUILD_ON_CLOSE = BoolOption.builder("overlays.rebuild_on_close", true)
        .at(Pages.OVERLAYS, "build")          // page id and section id
        .cost(Cost.LOW)                        // Free (default), Low, Medium, High
        .feature("overlays")                   // shares the overlays feature state
        .needs(OVERLAYS_ENABLED)               // greyed out while that switch is off
        .register();                           // registers with the shared config and reads its saved value

IntOption reach = IntOption.builder("overlays.edge_reach", 3, 1, 8, 1).at(Pages.OVERLAYS, "edges").format(ValueFormat.PLAIN).register();
IntOption size = IntOption.builder("shadows.custom_size", 6144, 512, 16384, 512).at(Pages.SHADOWS, "quality")
        .typed(ShadowMapSizes::round).detail(() -> Component.literal("…")).register(); // a field to type into, and a line under the row
FloatOption roughness = FloatOption.builder("overlays.roughness", 0.5F, 0F, 1F, 0.05F).at(Pages.OVERLAYS, "edges").register(); // shows as %
EnumOption<Style> style = EnumOption.builder("overlays.style", Style.class, Style.ORGANIC).at(Pages.OVERLAYS, "edges").register();
```

- **Ids** are dotted and start with the page or module (`overlays.…`). They are the keys in the file, so never rename one without a migration.
- **Sub-sections** (0.1.7): a section id with a slash, `.at(Pages.WEATHER, "storm_fog/rain")`, puts the option in the `storm_fog` section under a sub-heading captioned `lightwork.section.storm_fog.rain`; `<caption key>.tooltip`, when it exists, is the sub-heading's hover text (Haboob's). `PageModel.subheadingIcon` gives it a pixel icon. Sodium's screen has no sub-headings, so a sub-section is a group of its own there, named "Fog and mist per storm: Rain", and its rows' tooltips carry the hover text. The search keeps a match's sub-heading above it. Rows a contributor adds to a section that has sub-sections go above its first sub-heading (diag097), so sub-sections always end their section.
- **Text** comes from translation keys: label `lightwork.option.<id>`, description `lightwork.option.<id>.description`, enum choices `lightwork.option.<id>.<choice in lower case>`, section caption `lightwork.section.<section>`. `.text(labelKey, descriptionKey)` uses other keys. `.credit()` adds a one-line credit under the row from `<label key>.credit`.
- **Builder steps:** `cost`, `feature`, `needs(BoolOption)`, `enabledWhen(BooleanSupplier)` (greys out), `shownWhen(BooleanSupplier)` (hides), `credit()`, `tag(key)` (a small tag on the row beside the cost badge, such as `lightwork.tag.experimental`; in Sodium's screen it follows the name in brackets). Enums also take `choiceCost(choice, cost)`, `choiceTag(choice, key)` ("Experimental") and `choiceFeature(choice, featureId)`. Numbers take `format(ValueFormat)`: `PLAIN`, `PERCENT`, `SIGNED_PERCENT`, `DEGREES`, `STOPS`, `BLOCKS`, `BLOCK_SQUARE`, `ANGLE` (unsigned, to two decimals: "0.5°") and `SECONDS` ("2 s").
- An int option with three values or fewer shows as buttons; more as a slider. An enum with up to three short names shows as buttons; otherwise a dropdown.
- **Rows that need another mod** take `needsMod(RequiredMod)`. Without the mod the row is greyed out with the reason (`lightwork.unavailable.needs_<mod id>`), or, for the mods whose `hidesRows` is set (LambDynamicLights, Milestones), left off its page; the search still finds it and says why.
- **Typed numbers** (shadows-cpu-120): an int option built with `.typed(rounding)` shows a field to type into (`gui.widget.NumberField`, kind `RowValue.Kind.NUMBER`) instead of a slider: digits only, kept when the player presses Enter or leaves the field, after `rounding` (an `IntUnaryOperator`) has made it a value the option takes; the field then shows what was kept. Sodium's screen shows the option as its usual slider over the range and step. `.detail(Supplier<Component>)`, for any type, puts a line under the row while it is usable, asked for each time the row is drawn (the custom shadow size's video memory).
- `.setOnRelease()` is for sliders whose every step is expensive, such as Shadow distance: the value is set when the player lets go.
- Options can be registered at any time, even after the file was read: a value saved earlier is picked up on registration.
- Register options in a class that loads at client start (a static field initialiser like `LightworkOptions` is fine), so their saved values are claimed before the first save. Values for options that never register are kept in the file anyway.

### From a module

A module compiles against the internal API only, so it declares rows through `LightworkApi.rows()` (`api.ModuleSettings`), which makes each one of the options above:

```java
ModuleSettings rows = LightworkApi.rows();
ToggleSetting enabled = rows.row("far_terrain.enabled").at(ModuleSettings.FAR_TERRAIN_PAGE, "far_land")
        .cost(RowCost.MEDIUM).feature("far_terrain").tag("lightwork.tag.experimental").toggle(true);
ChoiceSetting<Distance> distance = rows.row("far_terrain.distance").at(ModuleSettings.FAR_TERRAIN_PAGE, "far_land")
        .needs(enabled).choice(Distance.class, Distance.KM_4);
rows.contribute(ModuleSettings.FAR_TERRAIN_PAGE, page -> page.section("far_land").note(statusLine));
```

A row that does nothing without another mod says so with `.needsMod("milestones")`: the mod ids are those of core's `RequiredMod`.

A row whose default depends on the mods installed (Grass on all sides: on beside LambdaBetterGrass, 1.3.1) is declared with `.defaultFollowsInstalledMods()` before its kind, and works its default out once, from `FabricLoader.isModLoaded`, as it registers. While such an option sits at its default the file notes it under `"installed_mod_defaults"` (below), so a later session with other mods takes that session's default instead of the saved one; a value the player picked, or a value a file saved without a note (1.3.0 noted nothing), is theirs and stays.

The handles (`ToggleSetting.on()`, `NumberSetting.value()`, `ChoiceSetting.get()`) read the option's volatile value, safe on any thread; `onChange` adds a listener. Text keys are core's (`lightwork.option.<id>` and so on) in the module's own language file (`assets/<module namespace>/lang/en_us.json`). Core's tests declare a module's rows through `render.modules.ModuleRows` as the module does in game, so the text and feature checks (`LightworkOptionsTest`) and saved-value checks (`FarTerrainRowsTest`) cover them.

### Progress on the screen

A module can show its work on the game's screen while it runs (1.3.7; far terrain's is the only one): it hands core an `api.WorkProgress` (style, position, the one line, a heading and status, a share from 0 to 1, whether it is done, and a `Readout` or a detail line for the verbose style) through `FarTerrainState.progress()`, null while there is nothing to show. Core's `gui.WorkProgressHud`, a Fabric HUD element after the game's boss bars, draws it: Boss bar (the game's boss bar sprites with the line over them, drawn by Lightwork alone, never a boss event; in the top centre it takes the next boss bar's place under the real ones, which it counts through `BossHealthOverlayAccessor`), Compact (one line and a small bar on a panel) or Verbose (the status row's own picture, `ReadoutPainter`, on a panel). Auto places the boss bar in the top centre and the others in the top left; the top right goes under the effect icons. Nothing is drawn with the HUD hidden (F1) or while the full debug screen (F3) is open. Debug lines pinned to show always don't hide it: wherever it would cover them it goes under them, by the boxes the game drew the two debug columns in last frame (`DebugColumnMixin`, read through `DebugScreenOverlayAccessor` as `gui.DebugColumnExtent`, turned from the Debug GUI scale into the HUD's); a boss bar beside them stays put. The module decides when there is something to show and words it; core only places and draws it.

## Pages, sections and extra rows

```java
Pages.register(new Pages.PageInfo("terrain_tools", "mymodule.page.terrain_tools", "module", 1250)); // between Overlays (1300) and Dimensions? orders are 100 apart
Pages.nameSection(Pages.DIMENSIONS, "dimension/x:y", "x:y"); // literal caption instead of a key

Pages.contribute(Pages.OVERLAYS, page -> page
        .section("status")
        .note(Component.literal(OverlayBuilds.statusLine()))
        .action(label, description, Component.literal("Rebuild now"), OverlayBuilds::rebuild)
        .subScreen(label, description, Component.literal("Edit hierarchy"), parent -> new HierarchyEditorScreen(parent))
        .section("blocks", Component.literal("Blocks"), true)
        .row(CustomRow.choice(blockName, blockDescription, defaultIndex, styleNames, () -> indexOf(entry), value -> apply(entry, value))));
```

- `below(option)` (defaults098) continues the section that holds that option's row and puts the rows added next right under it, in order, until the next `section(…)` call: the Shadows page's Calculate distance sits under Reach this way.
- Built-in page ids are constants on `Pages`. The pages and their order come from `SettingsLayout.PAGES`, 100 apart from 100 on. `SHADOWS` is named Lighting and Shadows and `LIGHTING` Glow and Sunbeams; their ids are older than the names.
- A page shows its options grouped by section, sections in the order their first option registered. A contributor runs every time the screen builds the page (so it can show live data) and can add to any section (appended after its options) or start new ones at the end. Rows added before any `section(…)` call go at the top of the page.
- `Pages.placeSectionFirst(page, section)` puts a contributed section above the page's option sections (General's Getting started).
- `PageContent` rows: `note`, `recommendation(modId, text)` (greyed, shows "Installed" when the mod is loaded), `action`, `confirmedAction` (two clicks), `subScreen` (the opener gets the settings screen as parent), `row(CustomRow)`, and `card(heading, text, button, url, action)`: a boxed entry like the Credits page's, whose wrapped heading and text grow the box to fit; the button opens `url` through Minecraft's "open this link?" confirmation, or else runs `action`, and moves under the text on narrow lists (a null button means none). `card(heading, credit, text, button, url, action)` also has a credit heart. `pageLink(label, description, button, page, section)` is a button that opens another page at a section (General's Recommended mods). The About page's status overview (`gui.ModStatus`) is made of these.
- `CustomRow` (`toggle`, `choice`, `slider`) binds a row to a module's own data with an int getter and setter. It has reset, a changed mark and counts in the changed total like any row; `.cost(…)` and `.state(feature::state)` work as for options. The module saves its own data. `.tag(key)` puts a tag on it as on an option; a translation at `<key>.tooltip`, when there is one, shows over the chip (full or compact).
- `CustomRow.notice(label, description, status)` (0.1.7) is a row with no control: `status` (a `Supplier<Component>`, read every frame) is written where the control would be, in green with a tick while the row's state is Ready, dimmed otherwise, and a not-ready state's reason shows under it as usual. It has no reset, is never changed and saves nothing. General's **Compatibility** section (`gui.CompatibilityNotices`) is made of these, one per temporary fix for a bug between other mods, each with a Temporary tag: "Overlay face culling fix" (`overlays.sodium.QuadFacingFix`) and "Wakes transparency fix" (`render.compat.NoOitRenderTypes`), showing Active, Not needed or Switched off. Neither fix has a setting. Since caps097 the section starts with one real setting, Shader loop safety caps (`general.shader_loop_caps`, on, with a Recommended tag), so it is in Sodium's screen too; the notices follow it. Since diag097 it ends with the Mac troubleshooting sub-section (`compatibility/mac`, eight settings, its own group in Sodium's screen): a contributor's rows in a section go above the section's first sub-heading (`PageModel`), so the notices stay under the caps row and the sub-section's rows stay together. The face culling fix had a switch, `modules.overlays.sodiumFacingFix`, in 0.1.7 development builds only; a saved value loads harmlessly and is kept in the file, unread.

## Module data in the file

`LightworkConfig.module("overlays")` is a `JsonObject` under `"modules"` in `lightwork.json`, created empty on first use. Read and write it yourself and call `LightworkConfig.save()` after changing it. `LightworkConfig.hasModule("overlays")` says whether it holds anything, for a one-time import from an older mod's file.

## The file

`config/lightwork.json`:

```json
{
  "schema": 16,
  "options": { "shadows.reach": 192, "sky.palette": "computed", "lighting.halo_strength": 1.0 },
  "unreadable": { "sky.clouds": "ultra" },
  "installed_mod_defaults": { "far_terrain.grass_sides": false },
  "modules": { "overlays": { }, "dimensions": { "known": ["aether:the_aether"] }, "first_setup": { "done": true } },
  "engine": { "settings": { "world.structures": "off" } }
}
```

- Every registered option is written; enums are their lower-case constant name.
- Values for ids nobody registered (a module that isn't loaded, a newer version) are kept and written back.
- A value that can't be read (wrong type, unknown choice) leaves the option at its default and is kept under `"unreadable"` until the player sets that option. Out-of-range numbers are clamped and snapped instead.
- `"installed_mod_defaults"` (1.3.1, `OptionRegistry.storedAtModDefault`): options built with `defaultFollowsInstalledMods()` that sit at the default this session's mods gave them, with that value. On loading, a stored value equal to its note was a default, not a choice, and the option takes this session's default; the value under `"options"` is still written as always. An option with no note keeps its stored value, even one equal to today's default, until the player changes it. Notes of options not registered this session are kept. No schema change: an older Lightwork keeps the key as unknown.
- Unknown top-level keys are kept. A file that isn't valid JSON is renamed `lightwork.json.broken-<time>` and Lightwork starts from defaults.
- Saving goes through a temporary file. The settings screen saves when it closes; `LightworkConfig.saveIfChanged()` and `save()` are there for code that changes values elsewhere.
- **Ids renamed in 0.1.4 (batch):** the ids, choice names and constants that mirrored ImmersiveVFX's settings got Lightwork's own wording (for example `shadows.resolution` with Potato/Low/Medium/High became `shadows.detail` with Fastest/Fast/Sharp/Sharpest, `lighting.bloom` became `lighting.halo`, `weather.visuals` became `weather.precipitation`). No migration was written, at the user's word that nobody had a saved file yet; the old ids are simply kept as unknown keys if one turns up. Reports from earlier streams (`docs/QA-*.md`) use the old ids.
- **Schemas so far:** 1 the first release; 2 (0.1.5) `water.jump_splash` from a switch to Off, Basic or Advanced; 3 (0.9.7, followb097) a `lighting.glint_softness` other than its old default 0.15 becomes `lighting.glint_water_softness` at the slider place that looks the same (`GlintScale.waterSliderForOldSoftness`, rounded to the 1% step), unless the file already has a water softness.
- **The old files** (`OldSettings`, `SettingsMerge`): `litelights.json` and `vibrancy_vulkanized.json` are read at every start and never written, moved or deleted. The first start takes over everything in them; later ones only what has changed in them since, compared with the copies under `modules.imported`. Where the two disagree about one row, the part that was drawing wins, and where both were, the larger value or "on"; the log names each case and the value that gave way stays in the copy. Entries that aren't understood are listed under `modules.imported.not_understood` and tried again by every version.
- **A Vibrancy that was switched off** beside Lightwork is taken over with its effects off, and what they were at is kept under `modules.former_lighting` (`FormerLighting.isWaiting()`, `turnOn()`, `dismiss()`).
- **Schema 8** is the first of `lightwork.json`; schemas 1 to 7 are Lightwork's own. `shadows.world_shadows` became `lighting.mode`, `shadows.entities` became `shadows.mobs`, and two speed-ups became Automatic, On or Off.
- **Schema 9:** `surfaces.relief_strength` was that of the relief's side light and of its depth. It is the side light's now, and `surfaces.depth_strength` starts from the same value.
- **Schema 11:** `general.pixel_lock`, the switch over all pixel lock rows, is gone. Where it was off, `general.pixel_lock.shadows` and `.sunbeams` are off too, as they looked; where it was on, they stay as they were.
- **Schema 16:** one settings file. `config/headroom.json` is taken into the `engine` part at the first start and renamed `headroom.json.old`; a `lightwork.json` that already has an `engine` part wins over it. Ids that had the name of a former mod have today's, by the table `former-settings.tsv` in `api`, which `tools/rename` writes from the same rules as the code's names.
- **New defaults** reach only new installs and files without that key: every option is written, so a saved file keeps the old default as its value. Don't write a migration to move players to a new default (defaults098).
- **First-time setup** (defaults098, `FirstSetup`): `ConfigFile.startedWithoutFile()` says whether the file existed when it loaded; the title screen asks once when it didn't and `modules.first_setup.done` isn't set. Each answer sets the options in `FirstSetup.PRESETS` (one table, one row per option, a value per answer); the creator's recommended resets those options to their defaults, and since 1.3.1 also the switches in `FirstSetup.RECOMMENDED_SWITCHES` (visual snow, far terrain), which aren't costs a computer's power decides but the creator's look. Add a row there when a new option has a real cost. Since 1.3.1 an answer leads to a second question, `gui.SmoothingSetupScreen`: anti-aliasing Off, FXAA, TAA, FSR 1 or FSR 3 (recommended), and for FSR the render scale (50, 59, 67 or, for FSR 3 alone, 100 %), set through `FirstSetup.chooseSmoothing` (FXAA and TAA with Upscaling off; FSR 1 with TAA under it at the render size; FSR 3 leaves the Anti-aliasing row as it is, as FXAA and TAA stand aside under it). Escape on either question changes nothing more; with Lightwork switched off (OpenGL) the second question is skipped. Under Fabric's client gametests the question is only asked with `-Dlightwork.qa.firstSetup=true`.
- **What has no row but can be turned off** (`config.AlwaysOn`, 2.2.0): `-Dlightwork.off=<id>` with the id its row had, several with commas, a whole group as `weather.*`. "Copy all" names each that is off. For the engine module's rows it is `-Dlightwork.engine.off`.
- **Migrations:** raise `ConfigMigrations.CURRENT_SCHEMA` and add a `Step(fromSchema, what, root -> …)` to `ConfigMigrations.standard()` whenever ids or the layout change. Steps move values and never drop them; before migrating, the old file is copied to `lightwork.json.schema<N>.bak`.

## Previews (time of day, weather, sky events)

The settings footer has three cycling buttons, each starting at Off: time of day (Dawn, Noon, Dusk, Night), weather (Rain, Thunderstorm, Snow, Blizzard, Sandstorm, Haboob) and a sky event (Aurora borealis, Meteor shower, Distant fireworks, Falling stars). Haboob is `PreviewWeather.Weather.THUNDER_SANDSTORM`; its tooltip adds "Arizona's word for a towering dust storm." Choosing a sky event previews the night too, and moving the time away from night turns the event off. All three are cleared when the screen closes. The world's time and weather never change.

- `PreviewTime.overrideDayTime()` is empty normally; during a time preview it holds the day time (0 to 23999) that Lightwork's sky, light and grade should use instead of the world's (`RenderSettings.previewDayTime()` carries it).
- `PreviewWeather.current()` is the previewed weather or null; each has a `fall()` (rain, snow or sand), `rainLevel()` and `thunderLevel()`. It is forced regardless of biome. Render code doesn't read it directly but goes through `render.frame.WeatherPreview`, which blends it in and out over about a second: `rain(worldRain)` and `thunder(worldThunder)` give the levels to draw with, `snowyLand`, `sandyLand` and `wetLand` the land shares, `fall()` what falls, `previewing()` whether a weather is chosen and `active()` whether any of it still shows. The frame's weather (`FrameState.weather`) already carries the blended levels, so anything that reads it follows the preview.
- `PreviewEvent.current()` is the previewed sky event or null. `SkyEvents` shows just that event tonight, anywhere (the aurora too), while the matching switch on the Weather page is on; the meteor shower and falling stars previews are the sky pass's (`SkyFogFeature` aims them through `LightworkTime.zw`).
- Lightwork draws a previewed rain or snow with its own particles whatever the Rain and snow setting, and leaves vanilla's sheets out meanwhile (they can only show the real weather). No vanilla rain, thunder or sound starts. Switches still apply: a previewed sandstorm needs Sandstorms on, snow fog and blizzards Storm atmosphere, the button's tooltip says when one is off.

## Opening the screen

`com.thenathe.lightwork.gui.SettingsScreen.create(parent)` and `SettingsScreen.create(parent, pageId)`. Mod Menu and the keybind (unbound by default, under Controls > Key Binds > Lightwork) open the same screen. Sodium's Video Settings has an "Open Lightwork settings" row on Lightwork's first page and a "Lightwork screen" page that open it too.

The screen saves `lightwork.json` when it goes away (`removed()`), and remembers the open page and docked or full-screen state under `modules.settings_screen`.

## Sodium's Video Settings

With Sodium 0.9.2 or 0.9.3-beta installed, `com.thenathe.lightwork.gui.sodium.SodiumOptions` (the `sodium:config_api_user` entrypoint) adds Lightwork's pages to Sodium's screen through Sodium's public config API. No mixins; without Sodium nothing loads.

- Every registered option that works appears there, grouped like the Lightwork pages, bound to the same option objects. A change applied in Sodium calls `option.set`, so listeners run and the file is saved; a change in the Lightwork screen shows in Sodium's the next time it opens.
- Option ids become `lightwork:<option id>`. Decimal options are integer step counts there (Sodium has no decimal options); the text still reads "150%".
- Cost becomes Sodium's impact (Free has none; enums whose cost depends on the choice show "Varies"). Credit lines and feature states ("Coming soon", "Handled by …", reasons) are in the tooltip. Rows of a feature that isn't ready are disabled, and an enum choice that isn't ready (TAA) is left out of the list. Each row is there once, on its home page; rows that aren't built yet, text rows and rows whose mod is missing are left out.
- Options must be registered before Sodium builds its pages (during client init) to appear there. Modded-dimension switches made later only show in the Lightwork screen until the next start.
- The one exception among actions was Calculate distance (defaults098), an external button after Reach on Sodium's Shadows page that set Reach instead of opening a screen; it went with Voxy and Distant Horizons support in 1.0.8.
- Cost badges, notes, recommendations, actions, sub-screens, custom rows (the overlays rows and the Compatibility notices among them), the preview and Credits are Lightwork-screen only. Sodium's config API has switches, number and choice options and buttons that open a screen, but nothing that only shows a status, so the notices stay on Lightwork's screen (a disabled switch would read as a setting that is off).

## Drawing a sub-screen in the Lightwork style

Module screens (the overlays hierarchy editor) should look like the settings: use `gui.Theme` (colours), `gui.Surfaces` (`panel`, `card`, `well`, `plate`, `chip`, `rounded`), `gui.Glyphs`, and the widgets in `gui.widget` (`PanelButton`, `ArmedButton`, `SearchField`, `PopupList`). Keep the world visible behind a `Theme.WORLD_DIM_FULL` fill rather than the blurred menu background, and return to the parent the opener was given.
