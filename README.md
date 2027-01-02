# Lightwork

![A Minecraft landscape at dusk with Lightwork](docs/public/banner.png)

Lightwork is a Fabric mod for Minecraft 26.4 that adds shadows, coloured light, better water, sky, weather and far terrain while keeping the look of vanilla, together with a large set of optimizations. Every effect has its own setting, so you can use all of it or only the parts you like. It replaces two older mods, LiteLights and Vibrancy: Vulkanized, and includes a third, Headroom, that was never released on its own.

**This is version `2.2.1+26.4`.** Clouds are heaped from rounded puffs in eleven kinds, and flying through one follows its shape. Torches in Ray Traced take a tenth of the time they did, still lava casts shadows, sunbeams are worked out at most 60 times a second, and land in the dark costs less. Worlds open without the long stop at the start, and every piece in one of Joinery's shared spaces casts its own shadow. Since 2.2.0 every shadow comes from a ray through a copy of the world's blocks that the graphics card holds, so there are no shadow maps. It has been tried on one graphics card only, and parts of it were looked at in a scene or two, not across the board. Back up worlds you care about, and see [Known faults and limits](#known-faults-and-limits) before you install it.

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
| [Sodium](https://modrinth.com/mod/sodium) | Optional, but recommended. Torch shadows, the added sunlight and moonlight, Ray Traced, bounced light, shiny surfaces, relief and leaf culling need Sodium 0.9.4 or newer |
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
- **Coming from Lightwork 2.2.3 or older:** `config/headroom.json` is taken into `config/lightwork.json` at the first start, which is the one settings file from 2.3.0 on, and is kept as `headroom.json.old`. Stored far terrain, key bindings and resource packs carry on working. Start options that began with `-Dheadroom.`, `-Dvibrancy.` or `-Dlitelights.` now begin with `-Dlightwork.engine.`, `-Dlightwork.lighting.` and `-Dlightwork.`.
- **Far terrain** you had stored, key bindings and resource packs made for either mod carry on working.
- **Old jars** of either mod have to come out of the `mods` folder. If you forget, Fabric Loader leaves them out by itself, and Lightwork names them once in the chat and in the log.
- If you used both mods' suns at once: every mode has Lite's colours by itself now, so the setting "Lite's shade underneath" is gone.
- The modes Lite and Realtime are one mode now, Grid. If you played in Realtime, the row "Sunlight and moonlight" is on for you, so the sun still lights the land as it did. Shadows no longer come from shadow maps, so Shadow detail and the rows for redrawing them are gone; your other settings are kept.
- If you only had Vibrancy, the first start offers "Vibrancy only": your lights, shadows and surfaces as you had them, with everything else switched off.
- If you used Sodium Leaf Culling or Sodium Density Culling, Lightwork has the features of both and takes over their settings once. Remove those two jars, or the game won't start.

## Features

These are grouped the way the settings screen groups them. Unless it says otherwise a feature is on by default, though the first-time setup may choose differently for your computer. **Experimental** means that it is new or has known rough edges.

<details>
<summary><b>General</b>: shadows setup, anti-aliasing, upscaling, colours</summary>

- **Added lights and surfaces:** one switch for torch shadows, sunlight with shadows, bounced light, shiny surfaces and relief.
- **Set up shadows:** see [Install](#install).
- **Your resource pack's pixels:** glints, foam, waves, caustics, puddles, frost, rain on glass and weather particles are always drawn in the pixels of the textures they lie on, at 16, 32, 64 or whatever your pack has. Shadows are locked to those pixels too, and **Pixel-locked sunbeams** lets you choose between that and smooth beams.
- **Smooth gradients:** takes the bands out of slow fades, such as a wall lit by a far lamp or the evening sky. It costs next to nothing. HDR and Soft highlights don't need it.
- **The debug screen (F3) says how each effect is really drawn.** Under "Performance Impactors" is a block "Lightwork": the lighting mode, whether ray tracing runs and what uses it, shadows of the sun and moon, torches, mobs and held lights, shadow edges, bounced light, reflections, sunbeams, far terrain, clouds, shine, relief, upscaling, anti-aliasing and HDR. Each line has on or off and the method in use at that moment, not the setting; where the two differ it says what is set and why. Turn off "lightwork_effects" in the game's list of debug options (F3 + F6) to hide it.
- **Anti-aliasing:** Off, FXAA or TAA. *Off by default.*
- **Upscaling:** draws the world smaller and brings it up to the size of your window, with the HUD, menus and your hand at full size. The choices are Bilinear, AMD FSR 1 and AMD FSR 3, with a render scale and a sharpness setting. FSR 3 costs the graphics card about a quarter less than in the beta. On integrated graphics or an older computer, the first-time setup recommends FSR 1 with FXAA. *Off by default. Experimental.*
- **HDR:** on a screen that is in HDR, the sun, lava, fire, lamps and lightning can be brighter than white, while menus and the HUD stay as they are. Settings for white brightness, peak brightness and how bright light sources get. On Linux it needs a Wayland desktop with HDR on; where there is no HDR the picture stays as it is and the row says why. *Off by default. Experimental.*
- **Soft highlights:** keeps light brighter than white until the picture is finished, so walls, animals and floors among many lamps keep their colour instead of turning white. Works on any screen and needs some more graphics memory (about 32 MB at 1080p). *Off by default.*
- **World colours:** softer, more natural greens for grass and leaves in every biome, and fog colours that suit the biomes of other mods.
- **Safe start:** if a start dies before the first picture, the next one has Vanilla lighting, without shadows or ray tracing, and a screen says so. Your settings are kept. Start with `-Dlightwork.safe=true` to ask for that yourself; [docs/IF-IT-DOES-NOT-START.md](docs/IF-IT-DOES-NOT-START.md) has the other switches.
- **Repair damaged world files:** looks for chunks that a damaged world file has lost track of and puts them back, after copying the file. *Off by default.*

</details>

<details>
<summary><b>Lighting and shadows</b>: the three modes, torch shadows, ray tracing, bounced light</summary>

**The three modes**

| Mode | What you get |
|---|---|
| Vanilla | The game's own light, without shadows |
| Grid (default) | The game's light with shadows of the sun, the moon and lamps. Each shadow is found by a ray through a copy of the world's blocks that the graphics card holds (grid rays). There is no shadow map, nothing to redraw as the sun moves, and no ray tracing hardware is needed |
| Ray Traced | Grid's shadows, with the graphics card's ray tracing for bounced light, reflections, sunbeams and the real shape of mobs in shadows. Needs Sodium and a card with ray tracing |

**Sunlight and moonlight** has the sun and moon add light of their own in Grid: lit ground is brighter, and surfaces get the sun's highlights and relief. This is what the mode Realtime was; off, it is what Lite was. The shadows are the same either way. *Off by default. Needs Sodium.*

Lite and Realtime have become Grid, and the shadow maps they drew are gone. Shadows are sharp at any distance and stay locked to the pixels of blocks' textures, and they need no video memory that grows with the distance. All modes, ray tracing included, change while you play, without a restart.

**Light**

- **Torch shadows:** torches, lanterns and other lamps give coloured light with real shadows. Glowstone, candles, fire and other blocks that only glowed before cast shadows too. Very dim lights, plants, ores and redstone parts cast none. They work in Grid and Ray Traced and need Sodium.
- **Which lights cast shadows:** ender chests and brewing stands, respawn anchors, vaults and trial spawners, amethyst, end rods, lava cauldrons and sea pickles each have a row.
- **Lava casts shadows:** pillars, walls, mobs and you cast shadows in the light of still lava, soft by a lake and clear by a small pool. The nearest 32 patches of lava cast them, about 25 blocks around you on an open sea, and flowing lava casts none. Lava's light itself is the same at any distance. *On by default*, with a row under Which lights cast shadows.
- **No light is ever left out.** Past "Most torch shadows" (400 by default) a lamp still shines as brightly as the others, on everything in its reach, only without a shadow.
- **Walls of lamps:** redstone lamps and copper bulbs that touch share their shadows, so a lit ceiling or a wall of them costs little more than one.
- **Placing or breaking a block** no longer makes the lamps around it blink.
- **Glow of small lights**, such as candles, magma and froglights: coloured light shining from where the flame is. Glow lichen, vaults, trial spawners, brewing stands, candle cakes, amethyst buds, dragon eggs and some other faint blocks glow too.
- **Light on water and glass**, and **coloured sunlight through glass** where hardware rays find the shadows (Ray Traced with "Grid rays first" off).
- **Smooth torch light**, which smooths the steps in the game's own light. *Off by default.*
- Settings for torch brightness, flicker, sunlight brightness and sunlight colour. **Sunlight look** chooses between relighting the world from the sun and keeping vanilla's brightness.
- **Shadows from held lights:** the lights LambDynamicLights adds, such as a torch in your hand, dropped glowstone or a burning mob, cast shadows too. **No shadow of yourself** keeps your own body, and what you wear and hold, out of the light you carry. They also cover mobs with the glowing effect and lit TNT.
- **Held lights shine like lamps:** Lightwork draws these lights itself. A torch in your hand, a dropped lantern or a burning mob gives coloured light with real shadows that moves smoothly with you, also on water and behind glass, and no terrain is rebuilt for it. LambDynamicLights still says what glows; set its own Dynamic Lights to Off, and the row tells you while it waits for that. At most 16 such lights, up to 64 blocks away. *Off by default.*

**Shadows**

- **Shadow darkness** for every kind of light, and **Extra darkness** for the sun and moon beyond that.
- **Shadows as far as the land:** the sun and moon cast real shadows on all the land the game draws, as far as your render distance. With grid rays the distance costs little, so this is on. Off, they stop at **Shadow distance** (192 blocks by default, up to 512).
- **Far shadows** on far terrain: from hills on screen, or with Advanced (default) also from hills that aren't, such as a mountain behind you.
- **Shadows in water.**
- **Soften shadow edges:** the sun's and the moon's shadows get a soft edge that is wider the further a shadow falls from what casts it: sharp at the foot of a post, blurred at the far end of its shadow. No more rays are sent for it. **Soften torch shadow edges** does the same for lamps' shadows on blocks. *Off by default for torches.*
- **Shadow blur reach** sets how far apart the steps of that blur are, from 25 % for crisp edges to 400 % for very wide and soft ones, for the sun, the moon and torches alike. It costs the same at every setting. *100 % by default.*
- Distant sun shadows stay steady: far away each pixel's shadow is gathered from many rays over several frames, at every shadow resolution and with upscaling on. Shadows there are a little softer, and near shadows are as crisp as before.
- **Mob shadows** from the sun and moon, from torches, or both. The shadow is that of the box around the mob, and the game's round shadow goes away where there is a real one.
- **Mob shadow distance:** how far away mobs cast shadows.
- **Sunlight on mobs**, and **even shading on mobs**. *Even shading is off by default.*

**Speed.** These rows trade a little exactness for a lot of speed, and say what they change.

| Row | What it does | Default |
|---|---|---|
| Torch shadow resolution | How many pixels share one answer of the lamps' shadow rays: Full, Half (a quarter of the rays) or Quarter (a sixteenth). Shadows stay locked to the pixels of textures, so most pixels get the same answer anyway | Quarter |
| Torch light resolution | The light of lamps on blocks is worked out once for every two by two pixels, where the graphics card can do that. Edges inside a texture, such as the joints of bricks, can run in steps of two pixels | Half |
| Share torch shadows | Lamps within the same few blocks cast one shadow together, from the one nearest their middle. Each still gives its own light | 5 x 5 |
| Mobs share torch rays | Mobs take lamps' shadows from the rays sent for the whole screen. Much faster with many mobs near many torches | On |
| Torch shadow culling | At every spot only the 8, 16, 32 or 64 lamps that light it most send a shadow ray | 32 |
| Most torch shadows | The nearest lamps cast shadows, up to this many | 400 |
| Sun shadow resolution | The same choice as for torches, for the sun's and the moon's rays | Full |
| Shadow resolution follows the window | With upscaling on, Half and Quarter of Sun shadow resolution go by the window's size, so a low Render scale doesn't make the sun's shadows coarser. Costs more the lower the scale | Off |
| Reuse last frame | The sun's rays are sent once the world is drawn and used in the next frame. Much faster, and every shadow is a frame late | Off |
| Shadow refresh | Half or Quarter of the screen sends new rays each frame and the rest keeps its answer. Mobs' shadows and changed blocks are always found at once | Every frame |
| Torches take turns half as often, Misc torch optimizations | Two rows that aren't meant to be seen | On |

Relief and shine are worked out once for all torches, lamps and held lights together, on blocks, water, glass and mobs, in Grid and in Ray Traced. Every light keeps its own colour, flicker and shadow. Torch shadows start on their fastest settings; turn the first three rows up for finer edges. Among 50 torches that part of a frame costs about a quarter less, and the shadows of glowstone and other glowing blocks cost about half as much on blocks.

**Ray tracing.** *Off until you choose Ray Traced.*

- **Sun and moon shadows** in Ray Traced: Grid with sunlight, Ray Traced, Grid, or Off.
- **Faster torch rays** (default): the rays to torches and lamps are sent for the whole screen in one go before their light is drawn, as in Grid. Every torch row (Torch shadow resolution, Torch light resolution, Share torch shadows and the others) works in Ray Traced with it, and among dozens of torches their light takes a tenth of the time or less. Mobs still cast the shadow of their real shape. Off: every pixel sends its own rays to every torch around it, which is very slow among many torches and has the sharpest edges.
- **Grid rays first** (default): a grid ray answers first, and a hardware ray is only sent where a mob is in the way, so mobs cast the shadow of their real shape. Off sends a hardware ray for every shadow near you, and stained glass colours the light. On is usually faster for the shadows of the sun and among leaves, Off for torches with many mobs around them.
- **Grid rays for all shadows:** no hardware ray is sent for shadows at all. Usually the cheapest. *Off by default.*
- **Grid rays beyond hardware rays** (default): with "Grid rays first" off, hardware rays answer near you and grid rays further away. Off sends hardware rays as far as Shadow distance goes, which is expected to be VERY performance heavy.
- **Most lamps with hardware rays** and **Hardware ray distance for lamps** limit how many lamps send them and how far away.
- If the game doesn't reach its first picture with the graphics card prepared for ray tracing, the next start leaves ray tracing out and says so on the Lighting and shadows row. After two such starts it stays off until you press Retry or update the driver. A crash of another mod while loading counts as such a start too.

**Bounced light** (global illumination). *Off by default.*

- Light bounces off blocks, takes on their colour and reaches around corners, also onto walls and ceilings that look away from the sun. It fills shade in up to a point and never past the light beside it. The choices are On, which the processor works out and needs no ray tracing card, and Ray Traced, with settings for its strength, the number of rays and the number of bounces.

</details>

<details>
<summary><b>Glow and sunbeams</b></summary>

- **Bloom** with a strength setting, and **glow heat**, which makes glowing blocks look hot and keeps the dark parts of their textures dark.
- **Night colour tone:** cool blue nights with warm torches.
- **Heat shimmer** over lava, fire, campfires, lit furnaces, magma blocks and hot biomes at midday.
- **Sunbeams** through the air, leaves and past hills, and **underwater sunbeams**. Strength and four quality steps for both. Beams fade in the shade of a cloud, under water too, and the glow where they land has a switch of its own. In 2.2.0 the beams have smooth edges on every quality and cost less, up to about half on Low, which now looks nearly like Medium. The dearest view is a low sun over open land on High or Ultra. New players start on Low. In rain the beams take about half the work, and once a storm has set in none.
- **Sunbeam updates:** Every frame, 120, 60 or 30 a second. *60 by default.* The beams are worked out that often and carried along with the camera in between, so they no longer cost more the more frames you have. After a quick turn, fast flight or a teleport they are worked out at once.
- **Ray traced sunbeams:** a fifth quality step above Ultra. Sunlight falls through leaves and bars in beams with sharp edges, takes the colour of stained glass and shows more in haze and mist. It needs the Ray Traced lighting mode; without it you get the Ultra beams. *Medium by default.*
- **Sunbeam spread:** ray traced sunbeams are spread over 1 to 10 frames. Each frame sends a part of the rays and the picture is put together from the last frames. Higher numbers are cheaper, but beams get grainier and can trail when you move fast. *2 by default; at 1 every frame sends all of them.*
- **Lamp shafts:** with ray traced sunbeams, torches and lanterns light up the air around them too, with the shadows of whatever stands in the way.
- **Quick sunbeam edges**, which cost a little less and look a little rougher. *Off by default.*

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
- **Clouds:** Off, Flat, Fancy or Layered. *Layered is the default and is Experimental.* Layered clouds fill up to four levels of sky with clouds heaped from rounded puffs, with uneven heads, overhangs, shelves and undersides that rise and fall. One sky holds small heaps and streaks, twin heads, rows of turrets, long rolls, high towers, great stepped masses and anvils; the storm-like ones stand in fair weather too, and stay dry. No two are alike, and each keeps its shape as it drifts. They close in under dark storm clouds when it rains, cast shadows on the land and reach up to 8 km or more. Moonlight on them follows the moon's phase.
- Settings for the clouds' height, reach, levels, detail, density, largest size, variation, tall clouds, clear patches and opacity.
- **Flying through a cloud follows its shape:** how white it gets depends on how much cloud lies in front of you in each direction, from the side, the top and the base alike.
- **Clouds follow the climate** (50 %): fewer over deserts, savannas and badlands, more over jungles and swamps. **Clearer nights** (30 %): some clouds go at night, so more of the stars and the aurora shows.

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
- **Reflections** in three kinds. They change while you play.
  - Simple (default): water and the tops of ice take the colour of the sky by the angle you look at them from, with the glint of the sun or moon. No picture of the world is mirrored, and it costs next to nothing.
  - Screen-space: mirrors what is on the screen exactly, with the real sky, clouds, stars and moon behind it. Ice on all sides, puddles, metal, gems, polished stone and stained glass reflect too; "Reflections on smooth blocks" turns those off. Over a lake that fills the view it added about 1.1 ms to a frame when it was last timed, and 0.2 to 0.5 ms in a street with one pool.
  - Ray Traced: also shows what is behind you, above the picture or hidden, with one ray for each pixel as far as "Reach of the rays". About twice the cost of Screen-space. Needs Sodium and a graphics card with ray tracing. *Experimental.*
- **Ocean waves** that turn toward the shore, break into foam and run up the beach.
- **Edge foam** where water meets blocks, and foam that drifts with the current.
- **Caustics** under water, **leaves that float** near trees, and a **lava crust** that cracks and glows, with switches of its own for lava underground and in the Nether.
- **Large textures:** water and lava textures stretch over several blocks, so lakes and seas lose the grid.
- **Jump splashes**, and **wakes** behind boats and swimmers with foam and spray.
- **Underwater depth blur.** *Off by default.*

</details>

<details>
<summary><b>Far terrain</b> (Experimental)</summary>

- Draws land you have visited up to 16 km away, far past the render distance. It is made from chunks your game has already received: nothing is generated and nothing is asked of the server.
- In single player it also reads the chunks saved in your world. It never changes them.
- Settings for distance, detail, video memory and background threads, far lights at night, far shading, far water, fading into the fog and grass on all sides of slopes.
- **Seed generation:** shows land you haven't visited yet, worked out on your computer from the seed of the world. *Off by default. Experimental.* On a server it needs the seed: from Lightwork on the server, typed in by you, or from `/seed` if you may use it.
- **Roads and village paths:** with Milestones 0.4.2 or later installed, land predicted from the seed shows Milestones' planned roads at their height and paving, and most of a village's streets, up to 4 km away (as a simple line further out), so a road no longer appears only when the real chunks load. Roads and bridges stay clear of snow, as the real ones do. Village streets are approximate, and differ most where a village stands in water. Single player and LAN host for now; not on servers. Its own row under Seed generation, on by default; the row shows only with Milestones installed. If Milestones is removed, the roads go from predicted land by themselves.
- On a server with Lightwork, far structures stand where the server really builds them, even if its mods or data packs changed their spacing, removed some or moved them to other biomes. Villages, outposts and other structures built from templates show there too, made from your own packs. With an older Lightwork on the server, far terrain goes by your own packs as before.
- **Keep refining:** works that land out more and more finely in the background, with trees and other features. *Off by default. Experimental.*
- Far terrain stays out of the way while you play. It builds new land only once you have gone 128 blocks (**Build new land after**: Every step, 64, 128 or 256 blocks), and while you move fast it builds only coarse land ahead and fills in the detail when you slow down (**Hold back while moving fast**, on by default). With Seed generation it reuses its memory, so the game pauses less often to clean up. It also takes much less of each frame while you fly or look around. New far land is ready sooner as well: predicting it takes about an eighth less processor time and leaves over a third less for Java to clean up.
- Distant land stays calm while you move: blocks too small to show are smoothed instead of sparkling, and stay sharp through a spyglass. Hair-thin cracks between far faces are closed, and FSR 3 now steadies far water and shores.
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
<summary><b>3D Details</b>: thick armour and clothes, 3D blocks, branches and cactus arms</summary>

Small things get a shape of their own instead of being flat pictures. *Every row is off by default.* The shapes come from the textures in use, so resource packs and most modded armour get them too.

- **Worn layers:** armour on players, mobs and armour stands has thick edges down to the body. Saddles, harnesses, animal armour and collars stand out from the animal, and so do villagers' clothes, the rags of strays and drowned, and sheep's wool. Thickness and distance can be set.
- **3D mace** in the hand, in an item frame or on the ground.
- **Blocks:** ladders, rails, sugar cane, and "Vines, crystals, chains and more" (vines, glow lichen, sculk veins, resin, lily pads, pointed dripstone, amethyst, chains) are solid shapes, with a thickness setting. Grass, flowers and crops stay flat.
- **Extras on cacti and trees:** some tall cacti grow arms, and trees get short branches, roots at the trunk, knots, bracket fungi and fallen twigs. Each has a switch and a "how many" slider.
- **Extras on the ground, in caves and in water:** pebbles, hanging moss and roots, cobwebs in corners, small icicles, barnacles and sea stars.
- The extras are only drawn: you can't touch them, they never stand where another block is, and each place always gets the same ones.
- Among many mobs with 3D armour, "Draw mobs of a kind together" (on by default) keeps the cost down.

</details>

<details>
<summary><b>Outlines, Nether, End and Overlays</b></summary>

- **Enchantment outlines:** a soft glow around enchanted items in hand and enchanted armour, instead of the moving shimmer. Colour, intensity, size, saturation and softness can be set, and trimmed armour glows in the colour of its trim. **Outlines in menus** gives enchanted items in the hotbar, the inventory and other menus the same outline, with a size of its own.
- **Nether:** a haze of ash in basalt deltas.
- **End:** a dark distance haze, a glow in the sky, a purple tint, drifting motes and low mist. With "Sunlight and moonlight" on, the End's flashes cast shadows.
- **Overlays:** soft blocks such as grass and sand spill over the edges of harder ones, with textures made from the resource packs you use. There are six edge styles, an editor for which block goes over which, and an export as a resource pack. *This needs [Continuity](https://modrinth.com/mod/continuity), which has no build for 26.4 yet, so for now it does nothing.*

</details>

### Optimizations

This is the engine part of the mod. Each optimization has its own switch, and most look and play exactly as before. Ones that change how the game looks, sounds or plays say so in the settings and start off, apart from Leaf culling and "Skip tiny armour and held items". The page also gathers the speed rows of other pages, such as upscaling and the torch rows, so that everything that buys frames is in one place.

Many of these rows are set to Automatic. That means on, unless another mod you have already does the same thing or your computer wouldn't gain from it.

**What was measured.** Everything was measured on one computer (Ryzen 7 5800X3D, Radeon RX 9070 XT), so take the numbers as a guide. For 2.2.0 the parts of a frame were read from the graphics card itself with the GPU breakdown below; whole frames were not timed by a script. Rows that say "no gain measured" are built and work, but made no measurable difference on that computer, so they stay off.

<details>
<summary><b>Shadows and light</b></summary>

The rows for torches and for the sun's rays are listed under Lighting and shadows above, with what each one trades.

| Optimization | What it does | Default |
|---|---|---|
| Torch shadow resolution, Torch light resolution, Share torch shadows | See Lighting and shadows | Quarter, Half, 5 x 5 |
| Mobs share torch rays | See Lighting and shadows | On |
| Faster torch rays | In Ray Traced, torch and lamp rays are sent for the whole screen in one go, as in Grid | On |
| Grid rays first | In Ray Traced, hardware rays are only sent where a mob is in the way. See Ray tracing for when Off is faster | On |
| Coarser land in the dark | Blocks in the dark or deep in the fog are worked out once for every two by two pixels, which takes about a third off them. Outlines stay sharp, and so does everything in the light; up close in a dark cave textures are a little softer. Needs Sodium and a card that supports it | On |
| Sunbeam updates | Sunbeams are worked out up to 60 times a second and carried with the camera in between | 60 a second |
| Quick sunbeam edges | See Glow and sunbeams | Off |
| Light updates in small portions | Spreads the light of new land over several frames | Off, no gain measured |

</details>

<details>
<summary><b>Rendering and terrain</b></summary>

| Optimization | What it does | Default |
|---|---|---|
| Upscaling and render scale | See General | Off |
| Leaf culling | See Vegetation | Solid |
| Fewer frames in the background | Limits the frame rate while you are in another window, and loading screens run at 30 frames a second | Automatic |
| Render distance up to 64 | The slider goes to 48 with 4 GB of memory for the game and to 64 with 6 GB. For real chunks that far away; far terrain shows land much further for far less | On |
| Far terrain keeps to a share of the frame | Spreads far terrain's work over more frames while land fills in | On |
| Shaders prepared while loading | Shaders for lamps, lit mobs, mist, particles and sunbeams are made while a world loads, so the first one you meet no longer stops the picture | Always |
| Clouds reuse their memory | The game pauses less often for Java's clean-up, most of all in rain and storms | Always |
| Clouds redo only what changed | While it rains or thunders, only the parts of the cloud layer that a storm changed are worked out again, for less than half the processor time | Always |
| Arriving land shares one slice of the frame | Everything Lightwork does for newly arrived chunks (water, lamps, Grid lighting) fits a small slice of each frame and the rest carries over for a few frames, so flying over new land has fewer slow frames. Water is mapped on a thread of its own | Always |
| Cheaper glowing outlines | Works out the outline of glowing creatures at half size | Off |
| Cheaper menu blur | Blurs the world behind menus at half size | Off |
| Hold the picture behind the pause menu | Keeps the picture instead of drawing it again | Off |
| Quicker texture filtering | Terrain reads its textures at one size instead of mixing two. Lines can show on the ground | Off, no gain measured |

</details>

<details>
<summary><b>Mobs and items</b></summary>

| Optimization | What it does | Default |
|---|---|---|
| Draw mobs of a kind together | The graphics card works out the corners of all mobs in one go, and those of chests, bells and the like. 5 to 11 % less time for a frame among many mobs | On |
| Build mobs once for all shadows | Shadows and coloured lights use the shape of a mob that was already worked out for the picture | On |
| Skip tiny armour and held items | Leaves out shimmer, trims and held items on mobs only a few pixels tall | On |
| Slower animation far away | Far mobs move their limbs less often | Off, no gain measured |
| Density culling | Draws only some of many mobs or items in one place, with settings for distances, counts and exceptions | Off |

</details>

<details>
<summary><b>Menus, text and sound</b></summary>

| Optimization | What it does | Default |
|---|---|---|
| Remember menus and text | The layout of text, which parts of a menu overlap, the sidebar, the player list and friends are worked out again only when they change | Automatic |
| Fewer explosion sounds at once | Only a few explosions are heard at the same moment | Off |

</details>

<details>
<summary><b>Memory and loading</b></summary>

| Optimization | What it does | Default |
|---|---|---|
| Keep and prepare shaders | Shaders are translated for the graphics driver once and kept between starts, and the ones your last worlds needed are ready when the world is, so the picture no longer stops the first time you turn around. They stay ready after an update of any mod | Automatic |
| Block surfaces prepared while loading | What Relief, Shine and Surface relief need to know about every block texture is worked out beside the game while a world loads, and kept for the next world as long as the resource packs are the same. The first picture of a world no longer waits for it | Always on, no row |
| Open worlds when they are ready | The loading screen stays until the shaders, block surfaces and nearby shadows are there and the picture runs evenly, for about 2.5 seconds at most | Off |
| Load models later | The title shows before block and item models are ready, and they go on loading behind it. Joining a world waits for them | Automatic |
| Close the shader compiler when idle | Frees its memory after half a minute | Automatic (on with little memory) |
| Free idle graphics memory | Large pictures of menus and creatures leave the graphics card when they haven't been drawn for five minutes | On |
| Free texture copies | Packs the copies of textures the game keeps in memory while nobody reads them. Worth it with large resource packs | Off |
| Limit texture size | Makes very detailed textures smaller to save graphics memory | Off |

</details>

<details>
<summary><b>World and server</b></summary>

These also work on a dedicated server.

| Optimization | What it does | Default |
|---|---|---|
| Structure search without a freeze | `/locate`, eyes of ender, dolphins and maps search in the background | Automatic |
| Faster structures and new land | Less work to put villages and other structures together and for new chunks | Automatic |
| Read only the data asked for | Commands that read one field don't prepare the rest | Automatic |
| Less work for many players | Updates the locator bar once a tick, not at every move | On |
| Resting items and quicker explosions | Dropped items and lit TNT do less while nothing around them changes, and an explosion looks at each block around it once. The same blocks break in the same order | On |
| Quieter chunk tickets | Counts down only what can run out | Automatic |
| Lighter chunk packing | Keeps the memory for packing chunks between saves | Automatic |
| Quick region packing | Packs chunks faster, with files about a tenth larger | Automatic (only with one or two processor cores) |
| Limit early saves | At most 4 changed chunks a tick between the big saves | Off, no gain measured |
| Faster checks of inventories and nearby mobs | Stops looking at the first missing item, and works out each distance only once | Off, no gain measured |
| Save players in the background | The world doesn't wait for the disk | Off |
| Slower thinking for far mobs | Mobs far from every player look for something to do less often. Changes gameplay | Off |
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
| Skip positions that stay | Doesn't repeat where a still mob is | On |
| Packets in portions | Handles a flood of packets over several frames | Off, no gain measured |
| Share mob packets | Prepares a mob's movement once for everyone | Off, no gain measured |
| Remember pack checks | Doesn't read an unchanged server resource pack again at every join | Off |
| Compact chunks | Less data for chunks when server and game both have it on | Off |
| Fewer updates for far mobs, Fewer particle packets | Less data, with small visible differences (two rows) | Off |

</details>

<details>
<summary><b>Measuring</b></summary>

- **GPU breakdown:** shows on the debug screen (F3) what the graphics card spends each frame on, as a pie and a list like the game's own profiler chart: the level, and each of Lightwork's parts by name, in milliseconds. F3 + 5 shows and hides it. *Off by default.*
- **Arrow keys and mouse for the charts:** steers the profiler chart and the GPU breakdown without the number keys, which change the hotbar as well.
- **Lighter debug screen:** puts the debug screen and its charts together 30 times a second instead of in every frame.
- **Name Lightwork's work:** Lightwork's own work shows under its own names in the game's profiler chart instead of under "unspecified".
- **Profiler:** writes how long frames and server ticks take to a file once a second, and shows where graphics memory goes, part by part. *Off by default.*
- **Check mode:** does some work a second time in the game's own way and compares the two, to find faults. *Off by default.*
- **Show hidden mobs:** draws outlines around mobs that density culling leaves out. *Off by default.*

</details>

## Compatibility with other mods

When another mod does the same thing as a part of Lightwork, that part steps aside, and its row in the settings says which mod it was left to. You don't have to change anything. The About page lists the mods it found.

**Run together with Lightwork 2.0.0 on 26.4:** Sodium 0.9.4, Lithium, ScalableLux, FerriteCore, C2ME, Better Block Entities, Joinery, Vanilla+ Features, LambDynamicLights, LambdaBetterGrass and Entity Culling. A larger folder of 29 mods, with BadOptimizations and Particle Core among them, started without trouble on 26.4.1. Sodium Extra and Reese's Sodium Options ran beside the last versions of LiteLights.

**[Joinery](https://github.com/THENATHE/joinery)** (0.2.0 or newer, optional): every piece in a shared block space casts its own shadow from where you see it, such as a lantern on a slab or four posts in the corners of one block. Torches and lanterns that share a space shine from where they stand, and the pieces beside them cast shadows in their light. Visual snow lies on each piece where it is drawn.

**ImmediatelyFast, More Culling and Krypton** can stay installed. Lightwork leaves to them what they already do, and says so in its settings:

| Mod | What Lightwork leaves to it |
|---|---|
| ImmediatelyFast | The layers of menus and the HUD, and the order of sign letters, as long as they are on in its settings |
| More Culling | Leaf culling, but only once you pick one of its leaf modes. It comes with none picked, and then Lightwork does it |
| Krypton | Compression |

Their settings are read when the game starts, so a change there counts from the next start. Tried on 26.4 with ImmediatelyFast 1.18.1, More Culling 1.10.0-beta.1 and Krypton 0.3.3, one at a time and together, and Krypton on servers as well. More Culling draws maps in item frames slightly to the side; it does that without Lightwork too.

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
| Immersive Storms | Sandstorms, drifting sand and storm atmosphere |
| Moonrise | Shared chunk packets, random numbers, entity tracking, quieter chunk tickets, the limit for early saves and the repair of damaged world files |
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

**Tried with the real mod on 26.4:** Distant Horizons 3.4.1, BadOptimizations 3.0.2, Moonrise 1.3.0, Polymer 0.19.1 and Structure Layout Optimizer 1.1.8. With each of them a world was opened, drawn and closed again, once.

The others were checked with a stand-in that only has the mod's name and version. That shows that Lightwork steps aside, not that the two get along in play. Some of them have no 26.4 build yet.

Lithium, ScalableLux and C2ME also take over a few rows. Weather Glass is looked for by likely names, as its real one isn't published on its page.

</details>

**Build missing chunks** (General, Compatibility and tools; on by default): with ScalableLux and Sodium, some chunks near you can stay missing in the first world after the game starts, leaving a hole in the land. Lightwork notices them within a few seconds and has them built. It does nothing without ScalableLux, and will be removed once the fault is repaired there.

[docs/COMPATIBILITY.md](docs/COMPATIBILITY.md) has the versions, the runs and the reasons.

## Known faults and limits

**What has been tested**

- Only one graphics card: an AMD Radeon RX 9070 XT on Linux with the Mesa driver (RADV). NVIDIA and Intel cards, Windows and AMD's own drivers have not been tried. Reports from them are very welcome.
- Performance has been measured on that one computer only, and for 2.2.0 by the graphics card's own breakdown, part by part. No whole frame of 2.2.0 was timed against the beta by a script.
- Many of 2.2.0's later changes were looked at in one or two scenes only. The release notes list what was not run.
- HDR was checked by reading back the signal. Nobody has looked at it on an HDR screen yet. If highlights look flat, set Peak brightness by hand.
- Lightwork has not been run on a Mac.

**Light and shadows**

- **The graphics card's connection was lost a few times in scripted test runs, and the cause is not found.** It happened five times in some hundreds of runs, never while playing. If the game stops with a "device lost" error, please report it with the log.
- Mobs cast the shadow of the box around them from grid rays. Their real shape only shows with hardware rays in Ray Traced, and 3D Details' thick armour and clothes add nothing to a shadow.
- Along the outline of a mob among torches, at a leg or an ear, a few pixels can be too dark or too bright while "Mobs share torch rays" is on.
- A mob can show a little of a lamp's light on the floor right under it.
- At most 16 moving lights (held, dropped or burning) have shadows at once, and the light of a fast arrow can show through a wall for a moment.
- Very dim lights such as a brewing stand cast shadows too faint to see.
- In a new world the first frames have no torch shadows, until the graphics card has its copy of the blocks.
- In Ray Traced with "Faster torch rays" off, the torch speed rows (Torch light resolution, Share torch shadows and the others) do nothing for lamps whose shadows come from hardware rays, and Soften torch shadow edges leaves those hard.
- In Ray Traced with a hardware ray for the sun, the terrain shader is larger than a Radeon card shades at full speed, so that choice costs more than its rays alone. With "Faster torch rays" off, so is the light of lamps.
- With a hardware ray for the sun and Soften shadow edges off, tall grass is a little darker below the full Sun shadow resolution.
- Ray traced reflections don't mirror mobs, chests or block models within the rays' reach, and only Sodium's nearby terrain is traced. Clear glass doesn't reflect, and there are no reflections inside reflections.
- Screen-space and Ray Traced reflections with "Reflections on smooth blocks" on take a copy of the picture in every frame, also when nothing in view reflects.
- Lights that LambDynamicLights makes for particles, beams (guardians, beacons, end gateways) and other mods' special cases have no shadows. With "Held lights shine like lamps" on, those special lights are gone while its own lights are off, and far terrain gets none of the held light.
- Among very many lamps (about a hundred torches close together) floors, walls and animals turn white. "Soft highlights" eases that.
- With Entity Culling installed, it saves less near lamps, because Lightwork still needs the mobs whose shadows show.
- With the terrain shader of another mod, smooth torch light and bounced light switch off. The log and the settings say so.
- Shiny surfaces don't show on far land. Far water and ice do reflect.
- The shadow that a swaying plant casts on the ground stands still.
- Far terrain can show holes on worlds made with Tectonic. This has not been looked at again since it was reported.
- Among dozens of torches close together, the joints of bricks and other deep textures are a little darker at their sides than in the beta, and much darker among very many held or burning lights. Every place is still lit.
- Flat water and glass show the highlight of one torch at a time, the one seen best.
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
- With the game's Improved Transparency on, rain and particles are not drawn over the mist as they are without it.
- A beacon's beam on far terrain can be missing after you teleport away from a beacon you stood at for more than half a minute.
- **3D Details:** farmed cacti get arms like wild ones; a wall of logs that touches living leaves counts as a tree and can grow branches; roots, twigs and pebbles vanish under real snow layers; and moving one of the "how many" sliders builds the chunks around you again.
- FSR 3 can leave a faint trail behind moving creatures.
- Right after a fast flight a few small holes can show in far land for a moment, while the chunks near you are still arriving.
- The quicker prediction of the farthest land switches itself off where another mod changes the game's rules for water underground. This was seen with the whole performance stack installed; which mod does it has not been tracked down. Far terrain then works as it did in 2.2.2.
- Packs finer than 256 pixels a block, and packs by other authors, have not been tried with the effects that follow the pack's pixels. Hand-drawn 16-pixel art in them gets more pixels, not more detail.

## For servers

Players can join any server with Lightwork, and players without it can join a server that has it. On a dedicated Fabric server it does two things, and none of the graphics load there:

- **Optimizations** under World and server and Network. The server reads the `engine` part of `config/lightwork.json`.
- **Seed helper:** sends the seed of the world to players whose Lightwork asks for it, so that seed generation works for them. A seed lets players find structures and ores. You can limit it to operators or to players you name, or switch it off, in `config/lightwork-seed-helper.json`.
- With the seed it also sends where the server's structures generate (its structure sets and their biomes, about 2 KB), to the same players only. A mod that changes structure rules while the server runs can tell Lightwork with one call: see [docs/FAR-TERRAIN-API.md](docs/FAR-TERRAIN-API.md).

## For resource pack makers

- **LabPBR** maps beside a block's texture are read: `_n` for how the surface leans and its height, `_s` for smoothness.
- **`assets/<namespace>/rtx/surface/<block>.json`** sets `roughness`, `relief`, `shape` and `height` for a block.
- **`assets/<namespace>/rtx/block_light/<block>.json`** describes the coloured light of a block. The formats of Vibrancy 4.3.8 are read as well, so packs made for it work.

The formats are described in [lighting/docs/changes/surface-relief.md](lighting/docs/changes/surface-relief.md), [surface-shading.md](lighting/docs/changes/surface-shading.md) and [settings-and-resources.md](lighting/docs/changes/settings-and-resources.md).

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
| Fewer clouds over dry land, more over wet, and fewer at night | [SuperFancyClouds: Refabricated](https://modrinth.com/mod/superfancyclouds-refabricated) | Rivmun, after ami-wishes | MIT |
| Layers with thickness in 3D Details | [3D Skin Layers](https://modrinth.com/mod/3dskinlayers) | tr7zw | Its own licence |
| Shaders kept through updates, a world that opens when its parts are ready | [DashLoader](https://modrinth.com/mod/dashloader) | alphaqu | LGPL-3.0 |
| The clouds of earlier versions, since removed | [Simple Clouds](https://www.curseforge.com/minecraft/mc-mods/simple-clouds) | nonamecrackers2 | PolyForm Perimeter 1.0.1 |
| Far terrain | [Voxy](https://modrinth.com/mod/voxy) | MCRcortex | All Rights Reserved |
| Far terrain | [Distant Horizons](https://modrinth.com/mod/distanthorizons) | the Distant Horizons team | LGPL-3.0 |
| Far land from the seed | [Voxy SeedGen](https://www.curseforge.com/minecraft/mc-mods/voxy-seedgen), [Distant Horizons SeedGen](https://modrinth.com/mod/distant-horizons-seedgen) | Möbius | All Rights Reserved |
| Far land from the seed | [Turbo for Distant Horizons](https://modrinth.com/mod/turbo-for-distant-horizons) | Pocky-l | MIT |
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

- **Lightwork 2.2.1+26.4**, with Layered Clouds 1.9.1, was compared with 79 other projects on 2026-12-30. No code copied from a mod whose licence forbids it was found, and everything the audit before had asked for was in place but one pair of numbers. A few low likenesses and two missing credits were noted, and the credits are added. Projects under MIT and similar licences were checked for their notices only.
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
| `core` | Water, sky, weather, the settings screen and the jar (`com.thenathe.lightwork`) |
| `seasons-api` | Declarations of a mod with seasons that some classes are compiled against. Not in the jar |
| `farterrain`, `clouds` | Far terrain and the clouds' drawing |
| `lighting` | Block lights, ray tracing, bounced light, surfaces (`com.thenathe.lightwork.lighting`) |
| `engine` | The optimizations and the Vulkan layer (`com.thenathe.lightwork.engine`) |
| `layered-clouds` | The library that works out the Layered clouds. It is nested in the jar |
| `panelwork` | Panelwork, the interface kit the settings screen is drawn with, shared with our other mods. It is nested in the jar; when several of them are installed, one copy is loaded |

[docs/ARCHITECTURE.md](docs/ARCHITECTURE.md) explains how it fits together, [docs/SETTINGS-API.md](docs/SETTINGS-API.md) the settings, and [lighting/docs](lighting/docs/README.md) the lighting part, which began as Vibrancy.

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
