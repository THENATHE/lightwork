# Credits

Most of Lightwork is new code. The parts that aren't are listed under "Code and assets by others", with their authors and licences. Everything under "Ideas by others" was written new: no code, shaders or data were copied from those projects. The licence texts are in [THIRD-PARTY-NOTICES.md](THIRD-PARTY-NOTICES.md).

None of the people named here is involved in Lightwork or has endorsed it. Please report its problems here, not to them.

## The projects in this mod

Each keeps its own name in the code, so you can always see what came from where.

- **LiteLights**, by THENATHE: shadows, water, sky, fog, weather, visual snow, overlays and far terrain (`com.thenathe.lightwork`).
- **Vibrancy**, by **The Typhothanian**: coloured block light with real shadows. His code is in `com.thenathe.lightwork.lighting`. It came here through **Vibrancy: Vulkanized**, THENATHE's fork, whose own code (hardware ray tracing, smooth vanilla light, Global Illumination, surface effects) is in `com.thenathe.lightwork.lighting`.
- **Headroom**, by THENATHE: the work on speed: optimizations with a switch each, and the Vulkan layer that ray tracing uses (`com.thenathe.lightwork.engine`). It was never released on its own.

## The Typhothanian and Vibrancy

This fork exists because The Typhothanian built Vibrancy and chose to share it under the MIT licence. Thank you.

The hard part of it is his. In particular:

- the idea, and the restraint behind it: coloured light and true shadows that still look like Minecraft;
- the shadow-mapped block light renderer in v6, which draws from Sodium's own terrain buffers instead of building a second copy of the world;
- the software ray tracer of the 4.x versions, which traces shadows to the texel in a fragment shader;
- subtle lights, entity shadows, tinted light through coloured blocks, specular reflections, and sun and moon shadows;
- the light data for the game's blocks, and hundreds of hand-prepared material, reflection and transmission textures, which the rules for making them now follow;
- the light data of the Glowing Ores pack in `lighting/resource_packs/glowing_ores`. His banners and pictures are in his own repository, not in this one;
- Big Shot Lib, the rendering library behind the 4.x versions, whose fog handling is a reference for this fork.

His public repository, with its full history and experimental branches, made it possible to understand not only how things work but why they changed.

- Source: https://github.com/TheTypholorian/vibrancy
- Modrinth: https://modrinth.com/mod/vibrancy
- Big Shot Lib: https://github.com/TheTypholorian/big_shot_lib

If you enjoy this fork, please visit the original.

Vibrancy is Copyright (c) 2026 The Typhothanian, MIT licence. The full text is in [licenses/vibrancy-LICENSE.txt](licenses/vibrancy-LICENSE.txt) and in [THIRD-PARTY-NOTICES.md](THIRD-PARTY-NOTICES.md), and must stay with every copy. The upstream history also contains commits by "Starman"; thank you too.

The original author is not involved in this fork and has not endorsed it. Its faults are ours.

[lighting/CREDITS.md](lighting/CREDITS.md) has the fork's own credits: the projects it builds on and the tools it was made with.

## Code and assets by others

- **Vibrancy** by The Typhothanian: MIT. Version 6 at commit `b71936c5`, and parts of 4.3.8 at `2429b5dc` and `b8ea42a3`: code (rewritten from Kotlin to Java), shaders, light data, textures and option texts. Those of its textures that were made from Minecraft's are not included: the mod makes them from the player's own game when it loads (`lighting/docs/changes/generated-textures.md`). See above.
- **FSR 1 and FSR 3 upscaling** (Upscaling on the General page, Experimental): ported from AMD's FidelityFX SDK 1.1.4, FSR 1 (EASU and RCAS) and the FSR 3.1 upscaler (not its frame generation), MIT licensed, Copyright (C) 2024 Advanced Micro Devices, Inc., with one correction of RCAS from version 2.4.0, Copyright (C) 2026 Advanced Micro Devices, Inc. The compute passes are rewritten as fragment passes for the game's render API; AMD's licence text ships in the jar as `META-INF/AMD-FidelityFX-LICENSE.txt`. Nothing was taken from any other FSR port. Thank you.
- **Two small pieces of Vectors** by xsoras: MIT, version 1.6.0. See "What came from Vectors" below. Thank you.
- **"Hash without Sine"** by Dave Hoskins (MIT, Copyright (c)2014 David Hoskins, https://www.shadertoy.com/view/4djSRW): the three small hash functions in `shaders/include/noise.glsl` and `shaders/include/particle/haze.glsl` are his widely shared snippet. Thank you.
- **"Minimal AgX Implementation"** by Benjamin Wrensch (MIT, Copyright (c) 2024 Missing Deadlines (Benjamin Wrensch), https://iolite-engine.com/blog_posts/minimal_agx_implementation): the matrices, range and polynomial of the AgX-style tone curve, in `shaders/post/tonemap.fsh` and `ColourGradeMath.java`. He took their values from Troy Sobotka's AgX (https://github.com/sobotka/AgX). In the mod since November 2026, without this credit until the likeness audit of 2026-12-23 found it. Thank you.
- **MJP's Catmull-Rom texture filter** (MIT, Copyright (c) 2019 MJP, https://gist.github.com/TheRealMJP/c83b8c0f46b63f3a88a5986f4fa982b1): anti-aliasing reads its earlier frames with it (`shaders/post/taa.fsh`), with five reads instead of nine. Credited since the same audit. Thank you.
- **Sodium Density Culling** by ol1v3 (MIT, Copyright (c) 2026 ol1v3, version 1.0.1): density culling follows his step by step in how it picks who is left out of a crowd and how its distances and counts are read (`DensityPlan.java`, `DensityTiers.java`). The lines are written anew. Earlier versions called this an idea only, which was too little. Thank you.
- **Big Water's vanilla-style water and lava textures** (`assets/lightwork/textures/fluid/`) by Tec: CC0 1.0 Universal. What was changed (lossless recompression, and only the shown frames of `lava_flow.png` kept) is in `assets/lightwork/textures/fluid/license-bigwater-textures.txt`, beside them. Thank you.
- **Minecraft's core shaders:** the files in `shaders/core/` are modified copies of Mojang's vanilla shaders, and three in `shaders/particle/` (`soft.vsh`, `soft.fsh`, `ember_vein.vsh`) began as its particle shader. Five more shaders have a part of one of Mojang's in them: `farterrain/far_land.fsh`, `include/lightmap.glsl`, `include/skyfog/atmosphere.glsl`, `include/hooks/sky_fog.glsl` and `particle/ember_vein.fsh`. What is Mojang's isn't covered by the MIT licence; only the changes are. `shaders/core/readme.txt` says the same.
- **Soft rain splash sprites** (`textures/particle/rain_splash_soft_0` to `_3`): the same shapes as vanilla's rain splashes, recoloured white. They are a few pixels each, and we treat them as free use.
- **Mod icon:** an oak tree made from vanilla's oak log and leaf textures (`tools/render_icon.py`). Our position is that it's a transparent, actively artistic free use of them.
- **Panelwork** (nested in the jar), the interface kit the settings screen is drawn with, is THENATHE's own work, MIT.
- **Layered Clouds** (nested in the jar) and the **overlays module** (first released as Dynamic Overlays) are THENATHE's own work, MIT.

### What came from Vectors

The features below were taken and adapted from **Vectors by xsoras** (published on Modrinth by their organisation Lamapi, https://modrinth.com/mod/vectors), **version 1.6.0** (`vectors-1.6.0-mc26.4-fabric.jar`, SHA-256 `3b4eae7ef21a2858397ee09b945a830d78720b0e256620b97c6ce5e19d514eb4`), which was licensed as **MIT** at the time of retrieval (2026-12-12). Its MIT notice is in `THIRD-PARTY-NOTICES.md`. Each feature says whether Vectors' code was adapted or only its idea was used; where code was adapted, the file says so at the top of the adapted part. All of them arrived in 1.3.4+26.4.

- **Fewer texture reads with RGSS filtering** (code adapted). With the game's RGSS texture filtering on, the terrain shaders blend four or eight extra texture reads into every pixel, by a weight that is zero for ground close enough that a pixel covers a texel or less. Lightwork now works out that weight first and only takes the extra reads where it is above zero, so the picture is exactly the same and near ground costs less. Where: Lightwork's terrain shader for Sodium (`shaders/sodium/block_layer_opaque.fsh`), its vanilla terrain shader (`shaders/core/terrain.fsh`, its own copy of vanilla's RGSS read) and far water (`farterrain/far_land.fsh`).
- **Far land's animated textures keep moving under Sodium** (idea only). Sodium's Animate Only Visible Textures animates only the textures its own visible chunks use, so far water and lava could stand still when no near chunk with them was on screen. Vectors showed that Sodium's public sprite API can mark a texture as in use; Lightwork's far terrain now marks the animated textures of the far land it draws each frame. Where: `farterrain`, `land/AnimatedFarSprites.java`.
- **Part of the particle limit kept for particles near the camera** (idea only). When a kind of particle (weather, fire and so on) is near its limit, the last quarter of its room goes only to particles within 16 blocks of the camera, so far-off drops can't crowd out the ones you see largest. Where: `particles/SpawnQueue.java`.
- **Ambient particles looked up once per biome** (idea only). Every tick the game checks over a thousand random blocks for floating particles such as ash and spores, and asks for each one which particles its biome has. Lightwork remembers the answer per biome for the rest of that tick, and only when the answer can't depend on anything but the biome. Vectors remembers it per group of blocks, which is no longer exact now that biomes are stored per block, so the rule here is Lightwork's own. Where: `speedups/AmbientParticleCache.java` and `mixin/speedups/ClientLevelAmbientMixin.java`.
- **No sound listener update while the camera stands still** (code adapted). Every frame the game tells the sound system where the camera is and which way it faces. When neither has changed since the last update and the sound system already holds those values, Lightwork skips the update. The comparison with the last update is adapted from Vectors; the check against what the sound system holds (so a restarted sound system still gets the camera) is Lightwork's own. Where: `speedups/StillSoundListener.java` and `mixin/speedups/SoundEngineMixin.java`.
- **Quicker block entity renderer lookup** (idea only). Chests, signs and other block entities each look up how they are drawn every frame. Vectors copies the lookup table into a faster kind of map; measured, that was no quicker, so Lightwork instead lets each kind of block entity remember its renderer until the next resource reload. Where: `speedups/RendererSlot.java` and `mixin/speedups/BlockEntityRenderDispatcherMixin.java`.

## Ideas by others

These projects had the idea first. Lightwork's version of each is its own. If you like a feature, please visit the mod it came from.

### Shadows, light and speed

- **Rendering ideas** (cached shadow map, forward-shaded effects, biome atmosphere): idea by Shinyflvres (ImmersiveVFX), whose atmosphere effects were in turn inspired by Oreville Studios' Realistic Biomes. Thank you.
- **Heat shimmer** (the air wavering over lava, fire and hot ground): idea by stepqq (Lava Particles | More), from its heat waves over lava geysers. Thank you.
- **The sidebar, player list, friends list and boat checks remembered instead of worked out every frame:** ideas by Cheter0410 (Blindspot). Written from its public description only; no code used. When Blindspot is installed, Lightwork leaves these to it. Thank you.
- **Quicker starting and loading, less memory, and small savings on the screen** (remembered text, shaders built when they are used, smaller texture sizes made on every thread, a packed fallback font, a limit for texture sizes, idle shader compilers let go, quicker screen layers and explosions, half size outline and menu blur, frame limits, more servers asked at once): ideas by HamdanProfessional (Afterburner). Written from the names and descriptions of its settings; no code used. Thank you.
- **Shaders that stay ready through updates, and a world that opens when its parts are there:** the study of DashLoader by alphaqu led to these. Its ideas only, read from its LGPL-3.0 source to learn how it caches; no code used, and what Lightwork keeps (translated shaders, the list of those a world needs, block surfaces) is its own. Thank you.
- **Mobs built on the graphics card all at once, and slower animation far away:** ideas by movblock (CrankShaft) and Jozufozu (Flywheel). Written from the ideas only, in another way (a compute shader that fills the game's own vertex buffer, and the last pose of a far mob used again); no code used. When CrankShaft is installed, Lightwork leaves mobs to it. Thank you.

### World and server

- **Looking for a structure without stopping the world** (`/locate`, eyes of ender, dolphins and treasure maps): idea by bright_spark (Async Locator), also in Afterburner by HamdanProfessional. Written from the idea and the game's own classes; no code used. Thank you.
- **Player files that would stay the same are not written again, and items that lie still do less in every tick:** ideas by HamdanProfessional (Afterburner). Written from the ideas only; no code used. Thank you.
- **Less work and less data between server and players** (a true ping, clicks at once, remembered registries and pack checks, packets in portions, light that is there already, smaller and remembered chunks, packets that are made once for everyone, compression without copies, slow connections, chunks ahead first, fewer updates for still and far mobs): ideas by HamdanProfessional (Afterburner). Written from the names and descriptions of its settings; no code used. Thank you.
- **Making, saving and ticking the world with less work** (structures, strongholds and their pieces, biome lists, chunk tickets, packing chunks, early saves, sounds, who sees which mob, inventory checks, nearby mobs, lit TNT, far mobs, items in empty dimensions, block setup): ideas by HamdanProfessional (Afterburner). Written from the names and descriptions of its settings; no code used. Thank you.
- **Only the data a command asks for is read:** idea by Smithed-MC (Bellows). Written from the idea only, in another way (one filter for everything an entity saves); no code used. Thank you.

### Water

- **Large water textures:** idea by Tec (Big Water). Vanilla-style water and lava textures by Tec, from Big Water, CC0-1.0. Thank you.
- **Jump splash:** idea by Chai (Particular). Thank you.
- **Wakes** (behind boats and swimmers, rings where things fall in, bow spray): wake idea by Goby56 (Wakes). Written from scratch from Wakes' public description and the textbook wave equation; no code, shaders or textures used. Thank you.

### Sky and clouds

- **Lightning in the clouds** (flashes flickering inside the clouds, lighting them and the land): idea by comedy (Squall). Thank you.
- **Branching lightning** (jagged, forking bolts instead of straight ones): idea by Moth_SKW (Tempestra). Thank you.
- **Rainbows** (after rain and thunderstorms): rainbow idea by AppleNButter (You Must Have The Rain). Written from scratch from its public description; no code, shaders or textures used. Thank you.
- **The sky's clouds and weather in step** (the drawn clouds, and the rain and thunder shown under them, worked out from one shared description of the sky that every player's game works out alike): idea by ProtoManly (ProtoManly's Weather). No code, shaders, data or wording used. Thank you.
- **No rain over the clouds' tops, and cloud shadows drifting over the land:** ideas by LockBoss (Create: Sky). No code, shaders, data or wording used. Thank you.
- **Storm maturity, thinning toward the horizon and the cloud height wave** (Layered clouds): ideas by Möbius (Dynamic Clouds). Written as new code from a description of the ideas only; none of that mod's code, data or wording was used. Thank you.
- **Fewer clouds over dry land, more over wet, and fewer at night** (Layered clouds): ideas by Rivmun (SuperFancyClouds: Refabricated, after SuperFancyClouds by ami-wishes). Its code was read, which its MIT licence allows, but none was used: how the climate is read, spread past the loaded land and applied is new, and so are the steps from day to night. Thank you.
- **Dynamic clouds, in earlier versions** (big voxel clouds of real height, in formations that grow and shrink, with wider cubes far away): idea by nonamecrackers2 (Simple Clouds), the mod the cloud idea came from. Simple Clouds was studied for the idea. Those clouds and their cloud field were Lightwork's own; the layout of cube sizes by distance (8-block cubes that double in rings, the near ring's radius and the cloud shadow map's size) had the same values as Simple Clouds', which Lightwork then checked against its own measurements. No code, shaders, data or wording were copied. The Dynamic clouds were retired in 1.3.0; the current build has nothing of them. Thank you.

### Weather and snow

- **Storm atmosphere** (sandstorm fog, blizzards, swamp and pale garden fog, ambient wind, dark pale-garden rain): ideas by TheDeathlyCow (Immersive Storms). Thank you.
- **Weather on glass** (frost, stuck snow, dust after sandstorms): glass weather idea by duffopuffo (Weather Glass). Thank you.
- **Rain drips and wall streaks** (on walls and glass): drip and streak ideas by pigcart (Particle Rain). Thank you.
- **Snowy leaves and ground** (leaves whitening while it snows, a dusting under trees): idea by IMB11 (Snow, formerly Snow Under Trees). Written from scratch from its public description; no code, shaders or textures used. Thank you.
- **Snow on blocks** (visual snow: snow on stairs, slabs, walls and fences, and plants and fences standing in snow): idea by LambdAurora (LambdaBetterGrass), whose better snow draws snow on blocks that can't hold it. Written from scratch from what it draws in game; no code, models, textures or block lists used (Lightwork finds the blocks by the game's own classes and shapes). Thank you.
- **Snow over edges** (visual snow: snow weeping down the sides of blocks under any snow's edge): idea by Snownee (Snow! Real Magic). Written from scratch from its public description; no code, shaders, models or textures used (the drips are Lightwork's own geometry with the game's snow texture). Thank you.

### Plants and particles

- **Falling leaves** (from every kind of tree, drifting on the wind): idea by Fourmisain (Falling Leaves). Written from its public description only; Lightwork's falling leaves are vanilla's own leaf particles, steered by Lightwork's wind. Thank you.
- **Layers with thickness** (3D Details: a skin's second layer, armour, saddles and clothes standing out from the body): idea by tr7zw (3D Skin Layers). Written from scratch from its public description; no code used. Thank you.
- **Swaying lanterns** (hanging lanterns, their chains and hanging signs swinging in the wind): idea by Rilith (Swinging Lanterns). Written from scratch from its public description; no code used. Thank you.
- **Splashes with boxes as large as they are drawn, and particle amounts that follow the game's own Particles setting:** ideas by fzzyhmstrs (Particle Core), from a study of how the mod works. No code used. Thank you.
- **Falling leaves that are safe on other threads, and fewer particle groups for fire:** ideas by Harvey_Husky (AsyncParticles), from a study of how the mod works. No code used. Thank you.
- **"In water" read from the world** (whether a creature is in water, for splashes and wakes, instead of a flag that can be out of date): idea by tr7zw (Entity Culling), from a study of how the mod works. No code used. Thank you.

### Culling

- **Leaf culling** (the inside of trees left out, with the choices None, Hollow, Solid and Solid (Aggressive)): idea by ol1v3 (Sodium Leaf Culling). Its source was read, and its rules for which faces go were written down in words; the code here was written from those and is its own. Thank you.
- **Density culling** (only some mobs of a crowd drawn from a distance, with its steps, choices and default numbers): idea by ol1v3 too (Sodium Density Culling), and more than the idea, see "Code and assets by others". Thank you.

### Far terrain

- **Far terrain** (the land drawn far past the render distance): follows the idea of far terrain in Voxy by MCRcortex and Distant Horizons by the Distant Horizons team. Lightwork's far terrain is written from scratch; no code, shaders, data or wording of either was used. Thank you.
- **Seed generation** (far land not visited yet, predicted from the world's seed): idea by Möbius (Voxy SeedGen). Written from the game's own classes and the author's own earlier seed-generation projects (`voxy-seedgen-companion`, whose lessons are the author's own work); nothing of Voxy SeedGen's code, data or wording, or of its port, was used. Thank you.
- **A quick near estimate before the exact search, and a check of the prediction against the world's own generator** (seed generation): ideas by Möbius (Distant Horizons SeedGen). No code, data or wording used. Thank you.
- **Accuracy readings only where they are needed** (seed generation): idea by Pocky-l (Turbo for Distant Horizons). No code used. Thank you.

### Published formulas

Used as their authors published them, and named in the code where they are used. None comes from another mod.

- **PCG3D hash** (`pixel_lock.glsl`): Mark Jarzynski and Marc Olano, "Hash Functions for GPU Rendering", Journal of Computer Graphics Techniques, 2020.
- **ACES filmic fit** and **filmic curve** (`tonemap.fsh`): Krzysztof Narkowicz, and John Hable.
- **OKLab colour space** (`NaturalFoliageColors`): Björn Ottosson.
- **Interleaved gradient noise** (`smooth_gradients.glsl`, the mist, the HDR output and the sunbeams): Jorge Jimenez.

## How likeness is checked

Code likeness audits compare the mod with the projects it took ideas from: names, code structure, shaders, tables of numbers, texts and images, with everything that belongs to Minecraft itself left out. Unrelated mods are measured the same way, to see how much two mods look alike by chance, and whatever stands out is read by hand. Projects whose code is used here on purpose are not compared. The README says when the last audit was and what it found.

## Projects this mod works with

- **VoxelSprout UI** by L4stIdi0t, the library in Buildprint and Sorted: the general layout of the settings screen loosely follows its menu styling, with his written permission. The colours are Lightwork's own, and none of its files or assets are included. VoxelSprout is All Rights Reserved. Thank you.
- **Overlays module:** draws through Continuity (Pepper_Bell); on Minecraft 26.4 it never starts until Continuity has a 26.4 build. Thank you.
- **Recommended:** LambDynamicLights and LambdaBetterGrass by LambdAurora, Visuality by PinkGoosik, and Subtle Effects by MincraftEinstein. Thank you.
- **Sodium** (CaffeineMC, PolyForm Shield 1.0.0) is not included and none of its code is copied. When it is installed, Lightwork's Sodium terrain shader and Vibrancy's shaders include Sodium's own shader files from Sodium's jar at run time, Vibrancy's lights are drawn from Sodium's chunk meshes, and Lightwork's pages in Sodium's Video Settings use its public config API.
- **Continuity** is not included; the overlays module calls its public API when it is installed.
- **Mod Menu** by TerraformersMC opens the settings from the mod list.
- **Fabric Loader** and **Fabric API** by FabricMC, **Mixin** by SpongePowered and **MixinExtras** by LlamaLad7 are what the mod is built on.

## Which of them were opened

- **Squall**, **Tempestra**, **Weather Glass**, **Particle Rain** and **Wakes** (with its port Wakes Reforged): none of their code, shaders or textures were opened by whoever built those features. They were read once, on 2026-12-23, for the likeness audit, after everything here was written. Lightning in the clouds, branching bolts, weather on glass, drips, wall streaks and wakes were written from their public descriptions (for Wakes also its changelog and pictures) only.
- **3D Skin Layers** was opened once, on 2026-12-30, for a likeness audit, after 3D Details was written.
- Others were studied to learn how they work, or to run well beside them. Where an entry above says so, that is how the idea came here. Studying never meant copying.

## Links

| Project | Author | Used | Licence, as read in December 2026 | Link |
|---|---|---|---|---|
| Vibrancy | The Typhothanian | Code, shaders, light data and textures | MIT | https://modrinth.com/mod/vibrancy |
| Big Shot Lib | The Typhothanian | Reference for fog in the Vibrancy module | MIT | https://github.com/TheTypholorian/big_shot_lib |
| Hash without Sine | Dave Hoskins | Code: three hash functions | MIT | https://www.shadertoy.com/view/4djSRW |
| Minimal AgX Implementation | Benjamin Wrensch | Code: the AgX tone curve | MIT | https://iolite-engine.com/blog_posts/minimal_agx_implementation |
| Catmull-Rom texture filter | MJP | Code: a texture filter, adapted | MIT | https://gist.github.com/TheRealMJP/c83b8c0f46b63f3a88a5986f4fa982b1 |
| ImmersiveVFX | Shinyflvres | Ideas: cached shadow map, forward-shaded effects, biome atmosphere | All Rights Reserved | https://www.curseforge.com/minecraft/mc-mods/immersivevfx |
| Realistic Biomes | Oreville Studios | Inspiration behind ImmersiveVFX's atmosphere effects | Marketplace content; none found | https://www.minecraft.net/en-us/article/lets-play-realistic-biomes |
| Big Water | Tec | Idea (large water and lava textures) and its vanilla-style textures (CC0-1.0) | CC0-1.0 (repository), CC-BY-4.0 (Modrinth) | https://modrinth.com/mod/big-water |
| Particular | Chai | Idea (jump splash) | LGPL-3.0 | https://modrinth.com/mod/particular |
| Immersive Storms | TheDeathlyCow | Ideas (storm atmosphere) | LGPL-3.0-or-later | https://modrinth.com/mod/immersive-storms |
| Squall | comedy | Idea (lightning in the clouds) | MIT | https://www.curseforge.com/minecraft/mc-mods/squall |
| Tempestra | Moth_SKW | Idea (branching lightning) | Butterfly Source License 1.0 | https://modrinth.com/mod/tempestra |
| Weather Glass | duffopuffo | Idea (weather on glass) | PolyForm Shield 1.0.0 | https://www.curseforge.com/minecraft/mc-mods/weather-glass |
| Particle Rain | pigcart | Ideas (rain drips, water streaks on walls) | MIT | https://modrinth.com/mod/particle-rain |
| Wakes | Goby56 | Idea (wakes behind boats and swimmers) | GPL-3.0-only | https://modrinth.com/mod/wakes |
| Falling Leaves | Fourmisain | Idea (falling leaves on the wind) | MIT | https://modrinth.com/mod/fallingleaves |
| You Must Have The Rain | AppleNButter | Idea (rainbows after rain) | MIT | https://modrinth.com/mod/you-must-have-the-rain |
| Snow | IMB11 | Idea (snowy leaves, snow under trees) | All Rights Reserved | https://modrinth.com/mod/snow |
| 3D Skin Layers | tr7zw | Idea (a skin's second layer with thickness) | Its own licence | https://modrinth.com/mod/3dskinlayers |
| DashLoader | alphaqu | Ideas (shaders kept through updates, a world that opens when its parts are ready) | LGPL-3.0 | https://modrinth.com/mod/dashloader |
| Swinging Lanterns | Rilith | Idea (swinging lanterns and chains) | All Rights Reserved | https://modrinth.com/mod/swinging-lanterns |
| Lava Particles \| More | stepqq | Idea (heat shimmer) | LGPL-3.0-only | https://www.curseforge.com/minecraft/mc-mods/lava-particles-more |
| Snow! Real Magic | Snownee | Idea (snow over edges) | MIT | https://modrinth.com/mod/snow-real-magic |
| Simple Clouds | nonamecrackers2 | Idea (the Dynamic clouds, retired in 1.3.0) | PolyForm Perimeter 1.0.1 | https://www.curseforge.com/minecraft/mc-mods/simple-clouds |
| ProtoManly's Weather | ProtoManly | Idea (the clouds and the weather shown in step) | All Rights Reserved | https://modrinth.com/mod/protomanlys-weather |
| Create: Sky | LockBoss | Ideas (no rain over the clouds' tops, drifting cloud shadows) | All Rights Reserved | https://www.curseforge.com/minecraft/mc-mods/create-sky |
| SuperFancyClouds: Refabricated | Rivmun, after SuperFancyClouds by ami-wishes | Ideas (clouds by climate and time of day) | MIT | https://modrinth.com/mod/superfancyclouds-refabricated |
| Dynamic Clouds | Möbius | Ideas (storm maturity, thinning toward the horizon, cloud height wave) | All Rights Reserved | https://modrinth.com/mod/dynamic-clouds |
| Voxy | MCRcortex | Idea (far terrain) | All Rights Reserved | https://modrinth.com/mod/voxy |
| Distant Horizons | the Distant Horizons team | Idea (far terrain) | LGPL-3.0-only | https://modrinth.com/mod/distanthorizons |
| Voxy SeedGen | Möbius | Idea (far terrain predicted from the seed) | All Rights Reserved | https://www.curseforge.com/minecraft/mc-mods/voxy-seedgen |
| Distant Horizons SeedGen | Möbius | Ideas (near estimate, check against the generator) | All Rights Reserved | https://modrinth.com/mod/distant-horizons-seedgen |
| Turbo for Distant Horizons | Pocky-l | Idea (accuracy readings only where needed) | MIT | https://modrinth.com/mod/turbo-for-distant-horizons |
| Particle Core | fzzyhmstrs | Ideas (splash boxes, amounts by the Particles setting) | MIT | https://modrinth.com/mod/particle-core |
| AsyncParticles | Harvey_Husky | Ideas (leaves safe on other threads, fewer particle groups) | LGPL-3.0-only | https://modrinth.com/mod/asyncparticles |
| Entity Culling | tr7zw | Idea ("in water" read from the world) | Its own licence | https://modrinth.com/mod/entityculling |
| Sodium Leaf Culling | ol1v3 | Idea (leaf culling) | MIT | https://modrinth.com/mod/sodiumleafculling |
| Sodium Density Culling | ol1v3 | Code (density culling, adapted) and its idea | MIT | https://modrinth.com/mod/sodium-density-culling |
| Blindspot | Cheter0410 | Ideas (sidebar, player list, friends list and boat checks remembered) | LGPL-3.0 | https://modrinth.com/mod/blindspot |
| Afterburner | HamdanProfessional | Ideas (faster start and loading, less memory, small savings on the screen, structure search, unchanged player files left alone, resting items, network, world generation and saving) | MIT | https://modrinth.com/mod/afterburner |
| CrankShaft | movblock | Ideas (mobs built on the graphics card, slower animation far away) | MIT, one module LGPL-3.0 | https://modrinth.com/mod/crankshaft |
| Flywheel | Jozufozu | Idea (mobs built on the graphics card) | MIT | https://github.com/Engine-Room/Flywheel |
| VoxelSprout UI | L4stIdi0t | Menu styling, loosely followed with written permission | All Rights Reserved | |
| Async Locator | bright_spark | Idea (structure search that doesn't stop the world) | MIT | https://modrinth.com/mod/async-locator |
| Bellows | Smithed-MC | Idea (reading only the data asked for) | MIT | https://modrinth.com/mod/smithed-bellows |
| FidelityFX SDK (FSR 1, FSR 3.1 upscaler) | AMD | Code: the upscaling shaders, ported (MIT) | MIT | https://github.com/GPUOpen-LibrariesAndSDKs/FidelityFX-SDK |
| Vectors | xsoras (Lamapi) | Code (RGSS read skip, still sound listener, adapted; MIT) and ideas (far sprites under Sodium, near particle reserve, ambient particle cache, renderer lookup) | MIT | https://modrinth.com/mod/vectors |
| Continuity | Pepper_Bell | Draws the overlays | LGPL-3.0-only | https://modrinth.com/mod/continuity |
| LambDynamicLights | LambdAurora | Recommended companion | Lambda License | https://modrinth.com/mod/lambdynamiclights |
| LambdaBetterGrass | LambdAurora | Idea (snow on blocks); recommended companion | Lambda License | https://modrinth.com/mod/lambdabettergrass |
| Visuality | PinkGoosik | Recommended companion | MIT | https://modrinth.com/mod/visuality |
| Subtle Effects | MincraftEinstein | Recommended companion | All Rights Reserved | https://modrinth.com/mod/subtle-effects |
