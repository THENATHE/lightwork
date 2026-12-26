# Lightwork

![A Minecraft landscape at dusk with Lightwork](docs/public/banner.png)

Lightwork is a Fabric mod for Minecraft 26.4 that adds shadows, coloured light, better water, sky, weather and far terrain while keeping the look of vanilla, together with a large set of optimizations. Every effect has its own setting, so you can use all of it or only the parts you like. It replaces two older mods, LiteLights and Vibrancy: Vulkanized, and includes a third, Headroom, that was never released on its own.

**This is a test build:** the first beta, `2.1.0-beta+26.4`. It is the fourth alpha with what was built after it: flying no longer stalls with ray traced bounced light, shadow edges can be softened in every mode, relief goes by what a block is made of, shadows can reach as far as the land, and the debug screen says how each effect is really drawn. It works, but some parts are new, some are marked Experimental, and it has only been tried on one graphics card so far. Back up worlds you care about, and see [Known faults and limits](#known-faults-and-limits) before you install it.

## Contents

- [Requirements](#requirements)
- [Install](#install)
- [Coming from LiteLights or Vibrancy: Vulkanized](#coming-from-litelights-or-vibrancy-vulkanized)
- [Features](#features)
- [Compatibility with other mods](#compatibility-with-other-mods)
- [Known faults and limits](#known-faults-and-limits)
- [For servers](#for-servers)
- [For resource pack makers](#for-resource-pack-makers)
- [Credits and pedigree](#credits-and-pedigree)
- [Likeness audits](#likeness-audits)
- [Building from source](#building-from-source)
- [Reporting a fault](#reporting-a-fault)
- [Licence](#licence)

## Requirements

| | |
|---|---|
| Minecraft | Java Edition 26.4 or a later 26.4.x |
| Fabric Loader | 0.20.1 or newer |
| Fabric API | 0.169.2 or newer, for 26.4 |
| Java | 25 or newer |
| Graphics API | Vulkan. Set Video Settings > Graphics API to Prefer Vulkan |
| [Sodium](https://modrinth.com/mod/sodium) | Optional, but recommended. Torch shadows, Realtime and Ray Traced light, bounced light, shiny surfaces, relief, leaf culling and mesh shader terrain need Sodium 0.9.4 or newer |
| Ray tracing | Optional. The Ray Traced choices need a graphics card and driver with Vulkan ray queries |

On OpenGL Lightwork switches itself off for that session and tells you so once. The game then looks as it does without the mod, and your settings are kept.

## Install

1. Install Fabric Loader and put Fabric API in your `mods` folder.
2. Download the Lightwork jar from [Releases](../../releases) and put it in the same folder. Test builds are marked as pre-releases.
3. Add Sodium if you want the features that need it.
4. **Remove the mods it replaces from the folder:**
   - `sodium_leaf_culling` (Sodium Leaf Culling) and `sodium_density_culling` (Sodium Density Culling). **The game won't start while either of them is there.**
   - Old jars of LiteLights, Vibrancy: Vulkanized and Vibrancy.
5. Start the game and set Graphics API to Prefer Vulkan.

On the first start Lightwork asks how powerful your computer is and how edges should be smoothed, and sets itself up to suit. You can ask it to do that again later from the General page. **Set up shadows**, on the same page, asks which kind of shadows you want and how good, strong and far they should be, shows what it would change, and sets shadows, lamps, bounced light, sunbeams and reflections when you press Apply.

The settings open from [Mod Menu](https://modrinth.com/mod/modmenu), from Sodium's Video Settings, or with F7, which goes straight to Lighting and Shadows. There is also a key for the whole settings screen; it isn't bound until you choose one in Controls.

## Coming from LiteLights or Vibrancy: Vulkanized

Lightwork takes the place of both, and nothing you had is lost.

- **Settings** are read from `litelights.json` and `vibrancy_vulkanized.json` on the first start and carried over into `config/lightwork.json`. The old files are only read, never changed or deleted.
- **Far terrain** you had stored, key bindings and resource packs made for either mod carry on working.
- **Old jars** of either mod have to come out of the `mods` folder. If you forget, Fabric Loader leaves them out by itself, and Lightwork names them once in the chat and in the log.
- If you used both mods' suns at once: Realtime and Ray Traced now have Lite's colours by themselves, so the setting "Lite's shade underneath" is gone. Shade is a little brighter than it was with it.
- If you only had Vibrancy, the first start offers "Vibrancy only": your lights, shadows and surfaces as you had them, with everything else switched off.
- If you used Sodium Leaf Culling or Sodium Density Culling, Lightwork has the features of both and takes over their settings once. Remove those two jars, or the game won't start.

## Features

These are grouped the way the settings screen groups them. Unless it says otherwise a feature is on by default, though the first-time setup may choose differently for your computer. **Experimental** means that it is new or has known rough edges.

<details>
<summary><b>General</b>: shadows setup, anti-aliasing, upscaling, colours</summary>

- **Added lights and surfaces:** one switch for torch shadows, sunlight with shadows, bounced light, shiny surfaces and relief.
- **Set up shadows:** see [Install](#install).
- **Your resource pack's pixels:** glints, foam, waves, caustics, puddles, frost, rain on glass and weather particles are always drawn in the pixels of the textures they lie on, at 16, 32, 64 or whatever your pack has. **Pixel-locked shadows** and **Pixel-locked sunbeams** let you choose between that and smooth edges for shadows (of the sun, lamps and mobs) and for sunbeams.
- **Smooth gradients:** takes the bands out of slow fades, such as a wall lit by a far lamp or the evening sky. It costs next to nothing. HDR and Soft highlights don't need it.
- **The debug screen (F3) says how each effect is really drawn.** Under "Performance Impactors" is a block "Lightwork": the lighting mode, whether ray tracing runs and what uses it, shadows of the sun and moon, torches, mobs and held lights, shadow edges, bounced light, reflections, sunbeams, far terrain, clouds, shine, relief, upscaling, anti-aliasing and HDR. Each line has on or off and the method in use at that moment, not the setting; where the two differ it says what is set and why. Turn off "lightwork_effects" in the game's list of debug options (F3 + F6) to hide it.
- **Anti-aliasing:** Off, FXAA or TAA. *Off by default.*
- **Upscaling:** draws the world smaller and brings it up to the size of your window, with the HUD, menus and your hand at full size. The choices are Bilinear, AMD FSR 1 and AMD FSR 3, with a render scale and a sharpness setting. On integrated graphics or an older computer, the first-time setup recommends FSR 1 with FXAA. *Off by default. Experimental.*
- **HDR:** on a screen that is in HDR, the sun, lava, fire, lamps and lightning can be brighter than white, while menus and the HUD stay as they are. Settings for white brightness, peak brightness and how bright light sources get. On Linux it needs a Wayland desktop with HDR on; where there is no HDR the picture stays as it is and the row says why. *Off by default. Experimental.*
- **Soft highlights:** keeps light brighter than white until the picture is finished, so walls, animals and floors among many lamps keep their colour instead of turning white. Works on any screen and needs some more graphics memory (about 32 MB at 1080p). *Off by default.*
- **Modded biome fog colours** and **natural foliage colours**, for softer greens in every biome.
- **Shader loop safety caps**, which stop a shader from hanging the game when it is given broken data.
- **Repair damaged world files:** looks for chunks that a damaged world file has lost track of and puts them back, after copying the file. *Off by default.*

</details>

<details>
<summary><b>Lighting and shadows</b>: the four modes, torch shadows, ray tracing, bounced light</summary>

**The four modes**

| Mode | What you get |
|---|---|
| Vanilla | The game's own light, without shadows |
| Lite (default) | Sun and moon shadows from a map that is kept and redrawn as the sun moves on. The lightest way to have them |
| Realtime | Sunlight and moonlight with shadows that follow the sky all the time and glide from frame to frame, coloured by stained glass. One large shadow map does near and far. Needs Sodium |
| Ray Traced | Torch shadows are traced with the graphics card's ray tracing. The sun and moon have a choice of their own: Realtime, Lite, Off or Ray Traced. Needs Sodium and a card with ray tracing |

The three modes with shadows have the same colours. On the test computer a frame in Realtime takes 3 to 10 % longer than in Lite at 1080p; in the third alpha it was 16 to 25 %. Ray Traced costs about what Realtime does by day, and about one and a half to twice a frame of Lite at night among lamps. All modes, ray tracing included, change while you play, without a restart.

**Light**

- **Torch shadows:** torches, lanterns and other lamps give coloured light with real shadows. They work in every mode and need Sodium. Shadows are only redrawn where something changed, follow what you build within a few frames, and take half the video memory they took in the second alpha.
- **Glow of small lights**, such as candles, magma and froglights: coloured light without shadows, shining from where the flame is. Glow lichen, vaults, trial spawners, brewing stands, candle cakes, amethyst buds, dragon eggs and some other faint blocks glow too.
- **Coloured sunlight through glass**, and **light on water and glass**.
- **Smooth torch light**, which smooths the steps in the game's own light. *Off by default.*
- Settings for torch brightness, flicker, sunlight brightness and sunlight colour. **Sunlight look** chooses between relighting the world from the sun and keeping vanilla's brightness.
- **Shadows from held lights:** the lights LambDynamicLights adds, such as a torch in your hand, dropped glowstone or a burning mob, cast shadows too. **No shadow of yourself** keeps your own body, and what you wear and hold, out of the light you carry. They also cover mobs with the glowing effect and lit TNT.
- **Held lights shine like lamps:** Lightwork draws these lights itself. A torch in your hand, a dropped lantern or a burning mob gives coloured light with real shadows that moves smoothly with you, also on water and behind glass, and no terrain is rebuilt for it. LambDynamicLights still says what glows; set its own Dynamic Lights to Off, and the row tells you while it waits for that. At most 16 such lights, up to 64 blocks away. *Off by default.*

**Shadows**

- **Shadow darkness** for every kind of light, and **Extra darkness** for the sun and moon beyond that.
- **Shadow detail:** Automatic (pixel accurate), five steps from 1024 to 8192 pixels, and **Custom** for a size you type in. Automatic takes the smallest shadow map that is as fine as the pixels of blocks' textures for the distance shadows reach, and says under the row how large that is: 7680 pixels a side and 450 MB of video memory at 192 blocks, where Sharpest is 4096 and 128 MB. It stops at 1 GB or an eighth of what the card has. New installs start with it, except on integrated graphics cards; if you already play with Lightwork your shadow map stays as it is. *Custom is Experimental.*
- **Shadow distance**, **shadows in water**, and **far shadows** on the land beyond the shadow distance.
- **Shadows as far as the land:** the sun and moon cast real shadows on all the land the game draws, as far as your render distance, and far shadows only fall on far terrain. *Off by default.*
- **Soften shadow edges** blurs the edge of every shadow by about one pixel of a texture, so that it is less harsh: shadows of the sun and moon, of lamps, of held lights and of mobs, in Lite, Realtime and Ray Traced. It sends no more rays. It costs 0.02 to 0.08 ms in Lite and Realtime and 0.2 to 0.45 ms in Ray Traced.
- **Softer with distance** makes an edge softer the further its shadow is cast: sharp at the foot of a post, blurred at the far end of its shadow. About twice the cost of Soften shadow edges. *Off by default.*
- **Blur and texels** chooses how both go with Pixel-locked shadows: "Blur, then texels" cuts the blurred shadow to the pixels of the texture, so an edge fades in steps; "Texels, then blur" lays a smooth blur over the locked shadow.
- **Mob shadows** from the sun and moon, from torches, or both, and shadows of chests, signs and banners. The game's round shadow goes away where there is a real one. A mob just outside the picture still casts its shadow into it.
- **Mob shadow distance:** how far away mobs cast shadows, the same in every mode. The sun and moon use it up to 64 blocks, lamps use half of it.
- **Shadows of torches are as dark as the sun's.** Placed torches, lanterns and held lights all keep the same share of light in their shadows, and follow the same darkness settings. Their edges are a little soft and move steadily.
- **Sunlight on mobs**, and **even shading on mobs**. *Even shading is off by default.*
- **Gliding shadows** in Lite, redraw by the sun's movement or by time, and limits for how many lamps are drawn and redrawn.
- **Shadow updates** in Realtime: Gliding (default), or drawn anew 20, 40, 60, 80 or 100 times a second or in every frame. Over Lite, with the sun moving, 20 a second cost 5 to 7 %, Gliding 6 to 10 %, 60 a second 7 to 13 % and every frame 22 to 50 %.
- **Skip hidden light:** lamps in caves and rooms that are sealed off from where you are aren't drawn and need no shadow maps, and with Realtime the sun is left out where the sky can't reach. A lamp around a corner or behind glass still counts. Break the wall and the lamps are lit in the same frame.
- **Light everything in one go:** the ground, mobs, armour stands and chests are lit by all lamps at once instead of one lamp after the other. Some colours come out a tiny step (1 of 255) lighter or darker, too little to see. Turning it off brings the old way back.
- **Shadow offset**, to trade tiny shadows at the ground against speckles on slopes. *Experimental.*

**Ray tracing.** *Off until you choose Ray Traced.*

- **Ray traced sun and moon**, with exact edges up close. They follow the sky in every frame.
- **Soft shadows:** more rays for each shadow, from 1 to 16, and how large a flame counts as.
- **Ray traced mobs**, for mob shadows by rays instead of shadow maps. *Shadow maps by default.*
- **Rays only at shadow edges**, which looks nearly the same for much less work, and limits for how many torches are ray traced and how far away.
- **Fully ray traced sun and moon:** the shadows of the sun and moon are ray traced as far as Shadow distance goes instead of 64 blocks, those of all lamps and mobs are too, and no shadow map is drawn or kept but far terrain's. This is expected to be VERY performance heavy. It needs a ray traced sun and can be switched while playing. Land beyond the sections around you is kept in a ray tracing scene of its own, put together at most four times a second. *Off by default.*
- If the game doesn't reach its first picture with the graphics card prepared for ray tracing, the next start leaves ray tracing out and says so on the Lighting and shadows row. After two such starts it stays off until you press Retry or update the driver. A crash of another mod while loading counts as such a start too.

**Bounced light** (global illumination). *Off by default.*

- Light bounces off blocks, takes on their colour and reaches around corners, also onto walls and ceilings that look away from the sun. It fills shade in up to a point and never past the light beside it. The choices are On and Ray Traced, with settings for its strength, the number of rays and the number of bounces.

</details>

<details>
<summary><b>Glow and sunbeams</b></summary>

- **Bloom** with a strength setting, and **glow heat**, which makes glowing blocks look hot and keeps the dark parts of their textures dark.
- **Night colour tone:** cool blue nights with warm torches.
- **Heat shimmer** over lava, fire, campfires, lit furnaces, magma blocks and hot biomes at midday.
- **Sunbeams** through the air, leaves and past hills, and **underwater sunbeams**. Strength and four quality steps for both. Beams fade in the shade of a cloud, under water too, and the glow where they land has a switch of its own.
- **Ray traced sunbeams:** a fifth quality step above Ultra. Sunlight falls through leaves and bars in beams with sharp edges, takes the colour of stained glass and shows more in haze and mist. It needs the Ray Traced lighting mode; without it you get the Ultra beams. *Medium by default.*
- **Sunbeam spread:** ray traced sunbeams are spread over 1 to 10 frames. Each frame sends a part of the rays and the picture is put together from the last frames. Higher numbers are cheaper, but beams get grainier and can trail when you move fast. *2 by default; at 1 every frame sends all of them.*
- **Lamp shafts:** with ray traced sunbeams, torches and lanterns light up the air around them too, with the shadows of whatever stands in the way.
- **Quick sunbeam edges** and **quick sunbeam shadows**, which cost less and look a little rougher. *Off by default.*

</details>

<details>
<summary><b>Surfaces</b>: shine, relief and glint</summary>

- **Shiny surfaces.** Simple gives metal, shiny blocks and armour highlights from nearby lamps. Full lets blocks and water also reflect lamps, the sun, the moon and the sky at shallow angles. *Simple by default.* You can set the strength of the shine, and the strength and sharpness of the highlights on metal.
- **Surface relief** makes the bricks, boards and stones in textures stand out. *Off by default.* The choices are:
  - Side light, which shades them where light comes from the side;
  - Bumps, which does so more strongly;
  - Deep, which gives them real depth you can look into, with shadows of their own;
  - Deep and side light, for both.
- With Deep, joints and hollows show from every side: a little from straight ahead and more the further you look from the side.
- Relief has **two intensity settings**, one for side light and one for depth, and settings for softness, distance and shadows inside the relief.
- **Relief goes by what a block is made of,** not only by how it is drawn: boards are flat with fine gaps, cobblestone, deepslate and ores have more, bricks are as they were. It goes by a block's sound, tags and map colour, so blocks of other mods are judged the same way.
- **Sliders for each kind of material,** in closed sections under Relief and Shine: how much relief and how much roughness there is on wood, stone, ores, bricks and tiles, metal, wool with sand and dirt, plants, and everything else.
- **Relief around block edges** for Deep: grooves go on around the edge of a block and cut into its outline, so boards, bricks and logs look built from every side. For whole blocks up to 14 blocks away, about 0.5 ms. *Off by default.*
- **LabPBR maps** in resource packs are read, and packs can describe their blocks in `rtx/surface` files. See [For resource pack makers](#for-resource-pack-makers).
- **Glint** where the sun hits water, ice, snow, metal, glass, ores and crystals, and under water. Motion, softness and intensity can be set. *Glint on sand and stone is off by default.*

</details>

<details>
<summary><b>Colour grading</b></summary>

- One grade for the whole day, or one each for dawn, midday, dusk and night that blend as the sun moves.
- Exposure, contrast, dark tones, midtones, highlights, saturation, vibrance, hue, temperature and tint, and the strength and hue of red, green and blue.
- Four tone curves: vanilla-friendly (default), and ones in the style of ACES, AgX and Hable's filmic curve.

</details>

<details>
<summary><b>Sky and clouds</b></summary>

- **Sky colours** worked out from the height of the sun with a light tint for each biome, or vanilla's. Lightwork's own sun, moon and stars.
- **Sun and moon size:** Vanilla, which counts as 5x, or 4x down to 1x for a smaller sun and moon. Light and shadows stay as they are.
- **Falling stars** at night.
- **Clouds:** Off, Flat, Fancy or Layered. *Layered is the default and is Experimental.* Layered clouds fill up to four levels of sky with clumps and tall, billowing clouds, close in under dark storm clouds when it rains, cast shadows on the land and reach up to 8 km or more. Moonlight on them follows the moon's phase.
- Settings for the clouds' height, reach, levels, detail, density, largest size, variation, tall clouds and clear patches.

</details>

<details>
<summary><b>Fog and mist</b></summary>

- **Haze** that thickens with distance and height and takes on the colour of each biome, or vanilla's fog, or none.
- Haze density, biome tint and a warm glow at sunrise and sunset.
- **Mist banks** close to the ground with drifting wisps, and settings for how far and how thick the rolling mist is.

</details>

<details>
<summary><b>Water and lava</b></summary>

- **Water colours:** Vanilla, Enhanced or Natural, with the colour of the biome and darker water with depth.
- **Reflections** in three kinds and three levels of detail. They change while you play. Over a lake that fills the view, Screen-space added 1.1 to 1.2 ms to a frame of 1.3 to 1.4 ms and Ray Traced 2.2 to 2.4 ms; with "Reflections on smooth blocks" off, about half of that. In a street with one pool they added 0.2 to 0.5 ms.
  - Current (default): water and the tops of ice mirror what is on the screen in coarse steps, with a plain sky behind.
  - Screen-space: follows what is on the screen exactly, with the real sky, clouds, stars and moon behind it. Ice on all sides, puddles, metal, gems, polished stone and stained glass reflect too; "Reflections on smooth blocks" turns those off.
  - Ray Traced: also shows what is behind you, above the picture or hidden, with one ray for each pixel up to 80 blocks. Needs Sodium and a graphics card with ray tracing. *Experimental.*
- **Ocean waves** that turn toward the shore, break into foam and run up the beach.
- **Edge foam** where water meets blocks, and foam that drifts with the current.
- **Caustics** under water, **leaves that float** near trees, and a **lava crust** that cracks and glows.
- **Large textures:** water and lava textures stretch over several blocks, so lakes and seas lose the grid.
- **Jump splashes**, and **wakes** behind boats and swimmers with foam and spray.
- **Underwater depth blur.** *Off by default.*

</details>

<details>
<summary><b>Far terrain</b> (Experimental)</summary>

- Draws land you have visited up to 16 km away, far past the render distance. It is made from chunks your game has already received: nothing is generated and nothing is asked of the server.
- In single player it also reads the chunks saved in your world. It never changes them.
- Settings for distance, detail, video memory and background threads, far lights at night, far shading, far water, fading into the fog and grass on all sides of slopes. *Grass on all sides is off by default.*
- **Seed generation:** shows land you haven't visited yet, worked out on your computer from the seed of the world. *Off by default. Experimental.* On a server it needs the seed: from Lightwork on the server, typed in by you, or from `/seed` if you may use it.
- **Keep refining:** works that land out more and more finely in the background, with trees and other features. *Off by default. Experimental.*
- When far land doesn't fit into its video memory, it gets a little coarser with distance instead of going missing; Automatic memory follows the detail setting, up to 1 GB.
- A progress display in three styles.

</details>

<details>
<summary><b>Vegetation</b></summary>

- Grass, plants, crops and leaves sway in the wind, and more in rain and storms.
- Hanging lanterns, chains and hanging signs swing.
- Fallen leaves lie under trees.
- **Leaf culling** leaves out leaves inside a crown that nobody can see: None, Hollow, Solid (default) or Solid Aggressive. Needs Sodium.

</details>

<details>
<summary><b>Particles</b></summary>

- **Fireflies**, **pollen**, **spores** and **falling leaves** that ride the wind.
- **Dust** in sunbeams and by lamps, with one amount above ground and one below.
- **Enhanced fire** with lit smoke and embers, **ember veins** in wood near a fire, and **burn marks** that fade.
- **Enhanced water:** foam and mist where water falls.
- Settings for how many particles there are and how far they reach.

</details>

<details>
<summary><b>Weather</b></summary>

- **Rain and snow:** vanilla's, vanilla's with a layer on top, or Lightwork's own (default). Four densities and four distances. Drops, flakes and drips end where they hit: on walls, slabs and paths, not on the roof above.
- **Storms:** fog and mist for rain, thunderstorms, snow, blizzards, sandstorms and haboobs, each with its own thickness.
- **Lightning in the clouds** and **branching lightning**.
- **Puddles**, **rain drips** from roofs and leaves, and **streaks on walls** and windows.
- **Drifting sand** and **sandstorms** in deserts and badlands.
- **Weather on glass:** frost, snow and sand gather along the edges of windows.
- **Sky events:** aurora borealis, meteor showers, rainbows after rain and far-off fireworks.

</details>

<details>
<summary><b>Visual snow</b></summary>

- Snow that is drawn on the land without placing a single block: on stairs, slabs, walls and fences, over the edges of blocks, under trees and overhangs.
- Grass turns white in snow, and leaves frost over while it snows.
- Each part has its own switch.

</details>

<details>
<summary><b>Outlines, Nether, End and Overlays</b></summary>

- **Enchantment outlines:** a soft glow around enchanted items in hand and enchanted armour, instead of the moving shimmer. Colour, intensity, size, saturation and softness can be set, and trimmed armour glows in the colour of its trim.
- **Nether:** a haze of ash in basalt deltas.
- **End:** a dark distance haze, a glow in the sky, a purple tint, drifting motes and low mist. In Realtime the End's flashes cast shadows.
- **Overlays:** soft blocks such as grass and sand spill over the edges of harder ones, with textures made from the resource packs you use. There are six edge styles, an editor for which block goes over which, and an export as a resource pack. *This needs [Continuity](https://modrinth.com/mod/continuity), which has no build for 26.4 yet, so for now it does nothing.*

</details>

### Optimizations

This is the Headroom part of the mod. Each optimization has its own switch, and most look and play exactly as before. Ones that change how the game looks, sounds or plays say so in the settings and start off, apart from Leaf culling and "Skip tiny armour and held items".

Many of these rows are set to Automatic. That means on, unless another mod you have already does the same thing or your computer wouldn't gain from it. **What was measured.** Everything was timed on one computer (Ryzen 7 5800X3D, Radeon RX 9070 XT, 1080p, render distance 12), so take the numbers as a guide. In open land a frame takes 0.27 ms with Sodium alone and about 1.3 ms with Lightwork as it installs; with every effect switched off Lightwork adds 0.09 ms. The optimizations that paid most: lighting everything in one go together with leaving out hidden lamps (since the second alpha a frame is 50 to 63 % shorter in a cave full of lamps, 29 to 41 % among 81 torches and 16 to 32 % in a crowd by lamplight), dropped items at rest (2.2 instead of 9.2 ms a tick with 3,000 stacks), lit TNT (1.3 instead of 6.3 ms a tick with 1,500 waiting, and half the tick with 25 going off every second), sharing the models of mobs (a frame among 300 mobs is 21 to 31 % longer without it), and upscaling. With 40 players and 400 mobs the server rows together make a tick 25 % shorter. Mesh terrain is level with Sodium in Lite too, and 3 to 7 % ahead while turning at render distance 20. The fourth alpha was timed after its release, and those numbers are in this README and in [docs/TIMINGS-ALPHA-4.md](docs/TIMINGS-ALPHA-4.md). They also show two things that got slower: lamps cost more than in the second alpha (a frame before 81 torches takes 1.5 ms where it took 0.9), and Lite is 5 to 7 % slower in open land than it was in the middle of the pass, and more in a village. Both are the price of features added since, lamp shadows in the game's own light most of all. The beta was not timed as a whole; what it measured is that flying with ray traced bounced light no longer stalls (in a 20 second flight at render distance 16, the frames in which Lightwork held the game up for longer than 1/60 s went from 135 to 0), that redrawing the sun's shadow map in Lite costs the processor about a third of what it did, and that lamp shadows are 0.01 to 0.13 ms cheaper with the same picture. Most of the small rows made no difference that could be measured on this computer, and do no harm either.

"No gain measured" in the tables means that it is built and works, but made no measurable difference on that computer, so it stays off.

<details>
<summary><b>Rendering, terrain and mobs</b></summary>

| Optimization | What it does | Default |
|---|---|---|
| Leaf culling | See Vegetation | Solid |
| Skip tiny armour and held items | Leaves out shimmer, trims and held items on mobs only a few pixels tall | On |
| Build mobs once for all shadows | Shadows use the shape of a mob that was already worked out for the picture | On |
| Fewer frames in the background | Limits the frame rate while you are in another window | Automatic |
| Fewer frames while loading | Loading screens at 30 frames a second | Automatic |
| Graphics card hint | Notes in the log when the game runs on the slower of two graphics cards | Automatic |
| Skip hidden light | See Lighting and shadows | On |
| Light everything in one go | See Lighting and shadows | On |
| Render distance up to 64 | The slider goes to 48 with 4 GB of memory for the game and to 64 with 6 GB. For real chunks that far away; far terrain shows land much further for far less | On |
| Far terrain keeps to a share of the frame | Spreads far terrain's work over more frames while land fills in | On |
| Faster block entity lookup | Remembers how chests, signs and banners are drawn | Automatic |
| Skip empty sign lines | Doesn't prepare the empty lines of signs | Automatic |
| Mesh shader terrain | Another way to draw terrain with Sodium's data, for cards with mesh shaders. The debug screen (F3) says whether it is drawing, below Sodium's own line | Automatic leaves terrain to Sodium. On the AMD card both are equally fast since the third alpha; switching no longer rebuilds the world |
| Draw mobs of a kind together | Works out the corners of mobs on the graphics card | Off, gain too small to tell |
| Draw moving chests together | The same for chests, bells and the like | Off, gain too small to tell |
| One texture for mobs | With "Draw mobs of a kind together": copies mob textures onto one sheet, so different kinds are drawn in one go as well | Off |
| Slower animation far away | Far mobs move their limbs less often | Off, no gain measured |
| Light updates in small portions | Spreads the light of new land over several frames | Off, no gain measured |
| Clear the depth once | Leaves out a second clearing before menus | Off, no gain measured |
| Density culling | Draws only some of many mobs or items in one place, with settings for distances, counts and exceptions | Off |
| Cheaper glowing outlines | Works out the outline of glowing creatures at half size | Off |
| Cheaper menu blur | Blurs the world behind menus at half size | Off |
| Hold the picture behind the pause menu | Keeps the picture instead of drawing it again | Off |

</details>

<details>
<summary><b>Particles, sound, text and menus</b></summary>

| Optimization | What it does | Default |
|---|---|---|
| Remember ambient particles per biome | Looks up a biome's floating particles once a tick | Automatic |
| Quicker explosion particles | Finds a particle's explosion without going through all of them | Automatic |
| Skip sound updates while standing still | Doesn't repeat your position to the sound system | On |
| Remember text layouts | Keeps the layout of text that hasn't changed | Automatic |
| Faster menus and HUD | Fewer searches for which parts of a screen overlap | Automatic |
| Remember the sidebar, the player list and friends | Works them out again only when they change (three rows) | Automatic |
| Remember boat checks | A boat checks its surroundings only after something changed | Automatic |
| Fewer explosion sounds at once | Only a few explosions are heard at the same moment | Off |

</details>

<details>
<summary><b>Memory and loading</b></summary>

| Optimization | What it does | Default |
|---|---|---|
| Prepare shaders when needed | Builds shaders you haven't used yet only when something needs them | Automatic |
| Faster mipmaps | Makes the smaller sizes of textures on several threads | Automatic |
| Smaller font data | Keeps the font for rare letters in a compact form | Automatic |
| Tidy memory in menus | Cleans up once after you leave a world or load resources | Automatic |
| Lower priority for background work | Puts the frame you see first | Automatic |
| Faster server list | Asks 24 servers at a time instead of 5 | Automatic |
| Close the shader compiler when idle | Frees its memory after half a minute | Off |
| Limit texture size | Makes very detailed textures smaller to save graphics memory | Off |
| Load models later | The title shows before block and item models are ready, and they go on loading behind it. Joining a world waits for them | Automatic |
| Keep translated shaders | Shaders are translated for the graphics driver once and kept between starts. About 0.4 s less at each start | Automatic |
| Prepare shaders while a world loads | The shaders your last worlds needed are ready when the world is, so the picture no longer stops the first time you turn around (longest frame 17 ms in place of 177) | On |
| Faster sign letters | Doesn't sort sign letters when that can't be seen, and remembers the outlines of glowing signs | Automatic, leaves it to ImmediatelyFast |
| Skip clouds outside the view | Layered clouds behind you are not drawn | On |
| Sunbeams over two frames | Ultra sunbeams look at half as many points each frame and join the last frames. About 5 % less work for the graphics card | On |
| Sun rays only at shadow edges | The Ray traced sun only sends rays where the Realtime map can't tell whether a spot is lit. Saves 7 to 8 % of a frame with soft shadows and nothing without; tiny spots of light under leaves go missing | Off |
| Group distant drops and flakes | At the Heavy and Dense weather densities, drops and flakes more than about eight blocks away are drawn two or four at a time. Just as many fall, and each still lands by itself. 23 % less processor work for a frame in a Dense blizzard, 11 % in Dense rain | On |
| Detail follows upscaling | With upscaling on, far land gets coarser a little nearer to you, to match the smaller picture. Bigger steps can show on slopes and trees | Off |
| Graphics memory given back | Lamp shadow pages, mob shadow maps, far terrain pages and effect textures leave the card when nothing needs them any more (always on, no row) | On |
| Free idle graphics memory | Large pictures of menus and creatures leave the graphics card when they haven't been drawn for five minutes | On |
| Free texture copies | Packs the copies of textures the game keeps in memory while nobody reads them. Worth it with large resource packs | Off |
| Quicker texture filtering | Terrain reads its textures at one size instead of mixing two. Lines can show on the ground | Off, no gain measured |

</details>

<details>
<summary><b>World and server</b></summary>

These also work on a dedicated server.

| Optimization | What it does | Default |
|---|---|---|
| Structure search without a freeze | `/locate`, eyes of ender, dolphins and maps search in the background | Automatic |
| Faster structures | Less work to put villages and other structures together | Automatic |
| Faster lookups, Faster block setup | Less work for new chunks and at the start (two rows) | On |
| Read only the data asked for | Commands that read one field don't prepare the rest | Automatic |
| Locator bar once a tick | Updates the locator bar once, not at every move | On |
| Quieter chunk tickets | Counts down only what can run out, also in dimensions with players in them | Automatic |
| Quicker explosions | An explosion looks at each block around it once in place of dozens of times. The same blocks break in the same order | Automatic, leaves it to Lithium |
| Lighter chunk packing | Keeps the memory for packing chunks between saves | Automatic |
| Quick region packing | Packs chunks faster, with files about a tenth larger | Automatic (only with one or two processor cores) |
| Plain random numbers | A simpler source for the variants of sounds | Automatic |
| Faster entity tracking | Leaves out players who are too far away before anything else | Automatic |
| Resting dropped items, Resting TNT | They do less while nothing around them changes (two rows) | On |
| Limit early saves | At most 4 changed chunks a tick between the big saves | Off, no gain measured |
| Faster inventory checks | Stops looking at the first missing item | Off, no gain measured |
| Sort nearby mobs faster | Works out each distance only once | Off, no gain measured |
| Save players in the background | The world doesn't wait for the disk | Off |
| Slower thinking for far mobs | Mobs far from every player look for something to do less often, villagers and piglins included. Changes gameplay | Off |
| Items in other dimensions | Items stand still while nobody is in their dimension. Changes gameplay | Off |

</details>

<details>
<summary><b>Network</b></summary>

| Optimization | What it does | Default |
|---|---|---|
| Accurate ping | Leaves out the time a message waits inside the server | On |
| Act the moment you press | Sends attacks and uses in the frame you click in | On |
| Remember registries | Joining costs the server less | On |
| Faster compression | Compresses without copying first | Automatic |
| Share chunk packets | Prepares and compresses a chunk once for everyone who gets it, also beside Krypton | Automatic |
| Pace slow connections | Holds chunks back while a connection is busy | On |
| Chunk order | Sends the chunks in front of a player first | Automatic |
| Skip positions that stay | Doesn't repeat where a still mob is | On |
| Packets in portions | Handles a flood of packets over several frames | Off, no gain measured |
| Leave out light that is the same | Skips light the game has already worked out | Off, no gain measured |
| Share mob packets | Prepares a mob's movement once for everyone | Off, no gain measured |
| Remember pack checks | Doesn't read an unchanged server resource pack again at every join | Off |
| Compact chunks, Remember chunks | Less data for chunks when server and game both have it on (two rows) | Off |
| Quicker, larger packets | Less processor time, more data | Off |
| Fewer updates for far mobs, Leave out walking speed, Fewer particle packets | Less data, with small visible differences (three rows) | Off |

</details>

<details>
<summary><b>Measuring</b></summary>

- **Profiler:** writes how long frames and server ticks take to a file once a second, and shows where graphics memory goes, part by part. *Off by default.*
- **Traffic per player:** writes how many bytes go to and from each player to a file once a second, for servers and singleplayer. *Off by default.*
- **Check mode:** does some work a second time in the game's own way and compares the two, to find faults. *Off by default.*
- **Show hidden mobs:** draws outlines around mobs that density culling leaves out. *Off by default.*

</details>

## Compatibility with other mods

When another mod does the same thing as a part of Lightwork, that part steps aside, and its row in the settings says which mod it was left to. You don't have to change anything. The About page lists the mods it found.

**Run together with Lightwork 2.0.0 on 26.4:** Sodium 0.9.4, Lithium, ScalableLux, FerriteCore, C2ME, Better Block Entities, Joinery, Vanilla+ Features, LambDynamicLights, LambdaBetterGrass and Entity Culling. A larger folder of 29 mods, with BadOptimizations and Particle Core among them, started without trouble on 26.4.1. Sodium Extra and Reese's Sodium Options ran beside the last versions of LiteLights.

**The game won't start with these.** Fabric Loader shows a window that names the mod.

| Mod | Why |
|---|---|
| Iris, Opal Shaders | They replace the same drawing of terrain, sky, water and shadows |
| Vectors | Two pieces of its code are in Lightwork, and its speed-ups work in the same places |
| Sodium Leaf Culling, Sodium Density Culling | Lightwork has their features and takes over their settings |

<details>
<summary><b>Where Lightwork steps aside</b></summary>

The game starts with any of these. The log has one line about each.

| Mod | What Lightwork leaves to it |
|---|---|
| Afterburner | Leaf culling, structure search and 14 other optimizations |
| AntiXray, Polymer (on servers) | Compact, remembered and shared chunk packets. With Polymer also remembered registries and shared mob packets |
| Async Locator | Structure search |
| BadOptimizations | Faster block entity lookup |
| Bellows | Read only the data asked for |
| Big Water | Large water textures |
| Blindspot | The remembered friends list, sidebar, player list and boat checks |
| CrankShaft | Building and drawing mobs, slower far animation |
| Distant Horizons, Voxy | Far terrain and far shadows |
| Dynamic Overlays | Overlays |
| Falling Leaves | Falling leaves |
| ImmediatelyFast | Faster menus and HUD |
| Immersive Storms | Sandstorms, drifting sand and storm atmosphere |
| Krypton | Compression |
| Meshelium, Nvidium | Mesh shader terrain |
| Moonrise | Shared chunk packets, random numbers, entity tracking, quieter chunk tickets, the limit for early saves and the repair of damaged world files |
| More Culling | Leaf culling |
| Particle Rain | Rain and snow, sandstorms, wall streaks |
| Polydium | Remembered text layouts |
| Snow | Snowy leaves |
| Snow! Real Magic | Snow on blocks and over edges |
| Squall | Lightning in the clouds |
| Streams Reflowing | Mist and foam at waterfalls |
| Structure Layout Optimizer | Faster structures |
| Swinging Lanterns | Swaying lanterns |
| Tempestra | Branching lightning |
| Wakes | Wakes |

**Tried with the real mod on 26.4:** ImmediatelyFast 1.18.0, More Culling 1.10.0-beta.1, Krypton 0.3.3, Distant Horizons 3.4.1, BadOptimizations 3.0.2, Moonrise 1.3.0, Polymer 0.19.1 and Structure Layout Optimizer 1.1.8. With each of them a world was opened, drawn and closed again, once. Nvidium 0.4.5-beta1 starts too, but only on an AMD card, where it does nothing.

The others were checked with a stand-in that only has the mod's name and version. That shows that Lightwork steps aside, not that the two get along in play. Some of them have no 26.4 build yet.

Lithium, ScalableLux and C2ME also take over a few rows. Weather Glass is looked for by likely names, as its real one isn't published on its page.

</details>

[docs/COMPATIBILITY.md](docs/COMPATIBILITY.md) has the versions, the runs and the reasons.

## Known faults and limits

**What has been tested**

- Only one graphics card: an AMD Radeon RX 9070 XT on Linux with the Mesa driver (RADV). NVIDIA and Intel cards, Windows and AMD's own drivers have not been tried. Reports from them are very welcome.
- Performance has been measured on that one computer only. The older mods, LiteLights and Vibrancy: Vulkanized, were not timed against it.
- Realtime and Lite were timed with the sun and the player moving. Nothing else was, and nothing has been timed with a held light, in rain (apart from grouped drops), or beside Lithium. The server rows for packets were timed by the tick only, on a flat world.
- HDR was checked by reading back the signal. Nobody has looked at it on an HDR screen yet. If highlights look flat, set Peak brightness by hand.
- Lightwork has not been run on a Mac.

**Light and shadows**

- In Lite, snow in full sunlight is close to white and shows little of its texture.
- Lights that LambDynamicLights makes for particles, beams (guardians, beacons, end gateways) and other mods' special cases have no shadows.
- Water and glass stay lit where a held light has a shadow, unless "Held lights shine like lamps" is on. With that on, the beams, fireflies and other special lights of LambDynamicLights are gone while its own lights are off, and far terrain gets none of the held light.
- Held or burning lights that stand close together share six places for leaving their own carrier out of ray traced shadows; lights that can't reach each other's carriers share a place. Past that, shadow maps are used around them.
- In Lite, a mob hidden behind a wall inside the picture casts no shadow, and neither does your own body in first person.
- In Realtime with "Skip hidden light" on, something standing free in a very wide hall (about 46 blocks or more) that the sky doesn't light can lose its sun shadow while a low sun shines in through an open side. A hole in the roof, or a higher sun, brings it back.
- Among very many lamps (about a hundred torches close together) floors, walls and animals turn white. "Soft highlights" eases that.
- With Entity Culling installed, it saves less near lamps, because Lightwork still needs the mobs whose shadows show.
- With the terrain shader of another mod, smooth torch light and bounced light switch off. The log and the settings say so.
- Shiny surfaces don't show on far land. Far water and ice do reflect.
- At low shadow detail with a high sun, shadows of grass and ferns are mostly lost.
- Ultra shadow detail takes about 530 MB of video memory.
- Ray traced shadows see blocks as flat, also with Deep relief.
- Gliding shadows in Realtime move without jumps but not at a perfectly even speed: over two degrees of the sun's way an edge strays about 3 pixels.
- A light held in the hand still wavers slightly at its shadows' edges. With LambDynamicLights drawing held lights itself, their shadows still move in steps in Realtime.
- The shadow that a swaying plant casts on the ground stands still.
- Lamps cost more than in the second alpha, and Lite costs somewhat more than in the middle of the fourth alpha's pass. Both are the price of features added since, lamp shadows in the game's own light most of all; part of the lamps' share was won back in this beta.
- With "Fully ray traced sun and moon" on: End flashes and sunbeams under water have no shadows, torches gain a glow in the air unless Lamp shafts is off, far land takes some seconds to get its shadows after switching on, a shadow cast by far land can take a quarter of a second to follow a change there, and the sun's shadows get the plain softening only.
- Soften shadow edges: with ray traced shadows the blur stops at block borders, so an edge that runs along one stays hard there, and the ray traced sun is softened on Sodium's terrain only. With more than one ray per shadow the older soft test is used instead.
- Shadow detail Automatic takes 450 MB of video memory at a shadow distance of 192 blocks, and in Realtime the frame that draws the map takes about 3 ms longer with it. Pick Sharpest if you notice either.
- Stained glass colours the sun's light from a map of at most 4096 pixels, so with larger shadow maps its coloured shadows are a little coarser far away.
- With Ray Traced lamps, shadow maps for lamps and mobs are kept as well while shadow darkness is above 0, so "Ray traced mobs" no longer saves video memory.
- **Ray traced reflections:** mobs, chests, items and particles are only in them while they are on the screen. Clear glass doesn't reflect. Only Sodium's nearby terrain is traced; far water mirrors the screen. Places off the screen are lit more simply, without lamp shadows, bounced light, relief or fog, and there are no reflections inside reflections.
- Screen-space and Ray Traced reflections with "Reflections on smooth blocks" on take a copy of the picture in every frame, also when nothing in view reflects. They were not tried with HDR, with each upscaler, or in the Nether and End.
- With "Most torch lights" near its top of 1000, some lamps can be without a shadow map for a frame and stay dark until they get one. The default of 400 is far from that.
- With HDR on and FXAA off, sunbeams slightly darken pixels that are brighter than white.

**Relief**

- Relief is worked out from the pictures of blocks, so it can guess wrong for textures drawn very differently. Pack makers can correct it.
- Depth stops at the edge of a block, and only works on textures whose sides are powers of two, up to 256 pixels.

**World and weather**

- Ocean waves are only a picture. They don't lift boats, and they reach about 120 blocks.
- Weather on glass follows the weather where you stand, so frost can follow you across a biome border for some seconds.
- Heavy and Dense weather cost noticeably more. A Dense blizzard with grouped flakes still has more particles than Medium.
- With Improved Transparency, seen from above the clouds, a cloud covers glass or particles that lie between you and the cloud.
- Overlays do nothing until Continuity has a 26.4 build.
- The progress display of far terrain can stop at 99% although the land is there.
- At a render distance of 64 the outermost ring of far terrain's height field is missing.
- Any wooden block at the water's level stays dry of shore foam, also planks laid on sand.
- "Slower animation far away" is off and needs a longer trial. If you turn it on, a far mob may stand wrongly for a moment.
- FSR 3 can leave a faint trail behind moving creatures.
- Packs finer than 256 pixels a block, and packs by other authors, have not been tried with the effects that follow the pack's pixels. Hand-drawn 16-pixel art in them gets more pixels, not more detail.

## For servers

Players can join any server with Lightwork, and players without it can join a server that has it. On a dedicated Fabric server it does two things, and none of the graphics load there:

- **Optimizations** under World and server and Network. The server reads `config/headroom.json`.
- **Seed helper:** sends the seed of the world to players whose Lightwork asks for it, so that seed generation works for them. A seed lets players find structures and ores. You can limit it to operators or to players you name, or switch it off, in `config/litelights-seed-helper.json`.

## For resource pack makers

- **LabPBR** maps beside a block's texture are read: `_n` for how the surface leans and its height, `_s` for smoothness.
- **`assets/<namespace>/rtx/surface/<block>.json`** sets `roughness`, `relief`, `shape` and `height` for a block.
- **`assets/<namespace>/rtx/block_light/<block>.json`** describes the coloured light of a block. The formats of Vibrancy 4.3.8 are read as well, so packs made for it work.

The formats are described in [vibrancy/docs/changes/surface-relief.md](vibrancy/docs/changes/surface-relief.md), [surface-shading.md](vibrancy/docs/changes/surface-shading.md) and [settings-and-resources.md](vibrancy/docs/changes/settings-and-resources.md).

## Credits and pedigree

Lightwork joins three projects. Each keeps its own name in the code, so you can see what came from where.

- **Vibrancy**, by **The Typhothanian**. The coloured block light with real shadows, the renderer it began with, the light data and many textures are his. He shared all of it under the MIT licence, and his code is part of this mod. **Thank you.** If you enjoy these lights, please visit [the original](https://modrinth.com/mod/vibrancy). His code came here through **Vibrancy: Vulkanized**, THENATHE's fork, which added hardware ray tracing, bounced light and the surface effects.
- **LiteLights**, by THENATHE: sun shadows, water, sky, fog, weather, visual snow, overlays and far terrain.
- **Headroom**, by THENATHE: the optimizations.

### Code and textures by others

All of them are in the jar with their notices, and [THIRD-PARTY-NOTICES.md](THIRD-PARTY-NOTICES.md) has each licence in full.

| What | By | Licence |
|---|---|---|
| [Vibrancy](https://github.com/TheTypholorian/vibrancy) | The Typhothanian | MIT |
| [FSR 1 and the FSR 3.1 upscaler](https://github.com/GPUOpen-LibrariesAndSDKs/FidelityFX-SDK) | AMD | MIT |
| Two small pieces of [Vectors](https://modrinth.com/mod/vectors) | xsoras | MIT |
| ["Hash without Sine"](https://www.shadertoy.com/view/4djSRW) | Dave Hoskins | MIT |
| The AgX tone curve, from ["Minimal AgX Implementation"](https://web.archive.org/web/20251220005522/https://iolite-engine.com/blog_posts/minimal_agx_implementation), after Troy Sobotka's [AgX](https://github.com/sobotka/AgX) | Benjamin Wrensch | MIT |
| A [Catmull-Rom texture filter](https://gist.github.com/TheRealMJP/c83b8c0f46b63f3a88a5986f4fa982b1), used by anti-aliasing | MJP | MIT |
| How density culling picks who is left out, adapted from [Sodium Density Culling](https://modrinth.com/mod/sodium-density-culling) | ol1v3 | MIT |
| Water and lava textures from [Big Water](https://modrinth.com/mod/big-water) | Tec | CC0 1.0 |

A few parts are made from Minecraft's own files: some shaders are changed copies, the small rain splashes have the shapes of vanilla's, and the icon is drawn from vanilla's oak textures. Those parts are Mojang's and not under the MIT licence.

### Ideas by others

These mods had the idea first, and Lightwork has its own version of each. **For every mod in this table only the idea was used: no code, shaders or data were copied**, whatever its licence. Many of them are All Rights Reserved, GPL, LGPL or PolyForm and don't allow it. If you like a feature, please visit the mod it came from. Thank you to every one of these authors.

<details>
<summary><b>The mods, their authors and licences</b></summary>

| Idea | Mod | By | Its licence |
|---|---|---|---|
| Cached shadow map, forward-shaded effects, biome atmosphere | [ImmersiveVFX](https://www.curseforge.com/minecraft/mc-mods/immersivevfx) | Shinyflvres | All Rights Reserved |
| What inspired those atmosphere effects | [Realistic Biomes](https://www.minecraft.net/en-us/article/lets-play-realistic-biomes) | Oreville Studios | Marketplace content |
| Leaf culling | [Sodium Leaf Culling](https://modrinth.com/mod/sodiumleafculling) | ol1v3 | MIT |
| Large water textures | [Big Water](https://modrinth.com/mod/big-water) | Tec | CC0 1.0 in its repository, CC BY 4.0 on Modrinth |
| Jump splash | [Particular](https://modrinth.com/mod/particular) | Chai | LGPL-3.0 |
| Wakes | [Wakes](https://modrinth.com/mod/wakes) | Goby56 | GPL-3.0 |
| Storm atmosphere | [Immersive Storms](https://modrinth.com/mod/immersive-storms) | TheDeathlyCow | LGPL-3.0 |
| Lightning in the clouds | [Squall](https://www.curseforge.com/minecraft/mc-mods/squall) | comedy | MIT |
| Branching lightning | [Tempestra](https://modrinth.com/mod/tempestra) | Moth_SKW | Butterfly Source License 1.0 |
| Weather on glass | [Weather Glass](https://www.curseforge.com/minecraft/mc-mods/weather-glass) | duffopuffo | PolyForm Shield 1.0.0 |
| Rain drips and wall streaks | [Particle Rain](https://modrinth.com/mod/particle-rain) | pigcart | MIT |
| Rainbows | [You Must Have The Rain](https://modrinth.com/mod/you-must-have-the-rain) | AppleNButter | MIT |
| Snowy leaves, snow under trees | [Snow](https://modrinth.com/mod/snow) | IMB11 | All Rights Reserved |
| Snow on blocks | [LambdaBetterGrass](https://modrinth.com/mod/lambdabettergrass) | LambdAurora | Lambda License |
| Snow over edges | [Snow! Real Magic](https://modrinth.com/mod/snow-real-magic) | Snownee | MIT |
| Falling leaves | [Falling Leaves](https://modrinth.com/mod/fallingleaves) | Fourmisain | MIT |
| Swaying lanterns | [Swinging Lanterns](https://modrinth.com/mod/swinging-lanterns) | Rilith | All Rights Reserved |
| Heat shimmer | [Lava Particles \| More](https://www.curseforge.com/minecraft/mc-mods/lava-particles-more) | stepqq | LGPL-3.0 |
| Clouds and weather in step | [ProtoManly's Weather](https://modrinth.com/mod/protomanlys-weather) | ProtoManly | All Rights Reserved |
| No rain over the clouds, drifting cloud shadows | [Create: Sky](https://www.curseforge.com/minecraft/mc-mods/create-sky) | LockBoss | All Rights Reserved |
| How the Layered clouds' storms ripen and thin out | [Dynamic Clouds](https://modrinth.com/mod/dynamic-clouds) | Möbius | All Rights Reserved |
| The clouds of earlier versions, since removed | [Simple Clouds](https://www.curseforge.com/minecraft/mc-mods/simple-clouds) | nonamecrackers2 | PolyForm Perimeter 1.0.1 |
| Far terrain | [Voxy](https://modrinth.com/mod/voxy) | MCRcortex | All Rights Reserved |
| Far terrain | [Distant Horizons](https://modrinth.com/mod/distanthorizons) | the Distant Horizons team | LGPL-3.0 |
| Far land from the seed | [Voxy SeedGen](https://www.curseforge.com/minecraft/mc-mods/voxy-seedgen), [Distant Horizons SeedGen](https://modrinth.com/mod/distant-horizons-seedgen) | Möbius | All Rights Reserved |
| Far land from the seed | [Turbo for Distant Horizons](https://modrinth.com/mod/turbo-for-distant-horizons) | Pocky-l | MIT |
| Mesh shader terrain | [Meshelium](https://modrinth.com/mod/meshelium) | ded811 | LGPL-3.0 |
| Mesh shader terrain | [Nvidium](https://modrinth.com/mod/nvidium) | MCRcortex | LGPL-3.0 |
| Mobs built on the graphics card, slower far animation | [CrankShaft](https://modrinth.com/mod/crankshaft) | movblock | MIT, one module LGPL-3.0 |
| Mobs built on the graphics card | [Flywheel](https://github.com/Engine-Room/Flywheel) | Jozufozu | MIT |
| Loading, memory, network, world and many small savings | [Afterburner](https://modrinth.com/mod/afterburner) | HamdanProfessional | MIT |
| Remembered sidebar, player list, friends and boat checks | [Blindspot](https://modrinth.com/mod/blindspot) | Cheter0410 | LGPL-3.0 |
| Structure search in the background | [Async Locator](https://modrinth.com/mod/async-locator) | bright_spark | MIT |
| Read only the data asked for | [Bellows](https://modrinth.com/mod/smithed-bellows) | Smithed-MC | MIT |
| Splashes that follow the Particles setting | [Particle Core](https://modrinth.com/mod/particle-core) | fzzyhmstrs | MIT |
| Leaves that are safe on other threads | [AsyncParticles](https://modrinth.com/mod/asyncparticles) | Harvey_Husky | LGPL-3.0 |
| "In water" read from the world | [Entity Culling](https://modrinth.com/mod/entityculling) | tr7zw | Its own licence |
| Four more speed-ups besides the two pieces above | [Vectors](https://modrinth.com/mod/vectors) | xsoras | MIT |

</details>

**The settings screen** loosely follows the menu styling of VoxelSprout UI, the library in Buildprint and Sorted, by **L4stIdi0t**, with his written permission. VoxelSprout is All Rights Reserved. The colours are our own, and none of its files or assets are included. Thank you.

**Mods it is made to run with:** Sodium by CaffeineMC, LambDynamicLights and LambdaBetterGrass by LambdAurora, Continuity by Pepper_Bell, Mod Menu by TerraformersMC, Visuality by PinkGoosik and Subtle Effects by MincraftEinstein. It is built on Fabric Loader and Fabric API by FabricMC, Mixin by SpongePowered and MixinExtras by LlamaLad7. None of these is included. Thank you.

None of the people named here is involved in Lightwork or has endorsed it. Please report its problems here and not to them. If one of these is your work and something looks wrong to you, please open an issue and it will be treated as a priority. [CREDITS.md](CREDITS.md) says more about each of them.

## Likeness audits

A likeness audit compares the mod with the projects it took ideas from, to catch anything that might have been copied by accident: names, structure, shaders, tables of numbers, texts and pictures. Whatever stands out is read by hand.

- **Lightwork 2.0.0-alpha.1+26.4**, with Vibrancy: Vulkanized and Headroom in it, was compared with 71 other projects on 2026-12-23. No code copied from a mod whose licence forbids it was found. Two published pieces of MIT code, the AgX tone curve and a texture filter used by anti-aliasing, were missing their notices. Density culling followed ol1v3's MIT mod more closely than the credits said, and eleven option descriptions were worded too much like ImmersiveVFX's. All of this is put right from the version after that one: the notices and credits are there, and the descriptions are written anew.
- **LiteLights 1.3.0+26.4** was compared with 33 other mods on 2026-12-09. No copied code was found. A few low likenesses were noted; the largest, low to medium, was the stand-in for Sodium's terrain shader, which has to fit the same place.

## Building from source

You need a JDK 25. Newer ones can't run the build script yet.

```
JAVA_HOME=/path/to/jdk-25 ./gradlew build
```

This compiles every module, runs the unit tests and puts the jar in `build/libs/`. The first build downloads Minecraft and the libraries, among them Joinery from THENATHE's GitHub releases, which is only compiled against.

| Folder | What is in it |
|---|---|
| `api` | What the modules share |
| `core` | LiteLights: lighting, water, weather, the settings screen (`com.thenathe.litelights`) |
| `seasons-api` | Declarations of a mod with seasons that some classes are compiled against. Not in the jar |
| `farterrain`, `clouds` | Far terrain and the clouds' drawing |
| `vibrancy` | Block lights, ray tracing, bounced light, surfaces (`net.typho.vibrancy`, `com.thenathe.vibrancyvulkanized`) |
| `headroom` | The optimizations and the Vulkan layer (`com.thenathe.headroom`) |
| `layered-clouds` | The library that works out the Layered clouds. It is nested in the jar |

[docs/ARCHITECTURE.md](docs/ARCHITECTURE.md) explains how it fits together, [docs/SETTINGS-API.md](docs/SETTINGS-API.md) the settings, and [vibrancy/docs](vibrancy/docs/README.md) the Vibrancy part.

## Reporting a fault

Please open an [issue](../../issues) with:

- your `latest.log`, or the crash report;
- your graphics card, driver version and system;
- the list of your mods, and whether it also happens with only Fabric API, Sodium and Lightwork;
- the lighting mode you use, and a picture if it is something you can see.

If a picture goes wrong, trying **Added lights and surfaces** off (General page) tells us which half of the mod to look at.

## Licence

MIT, see [LICENSE](LICENSE), with the copyright lines of THENATHE and The Typhothanian. What others made keeps its own licence, listed in [THIRD-PARTY-NOTICES.md](THIRD-PARTY-NOTICES.md).

Not an official Minecraft product. Not approved by or associated with Mojang or Microsoft.
