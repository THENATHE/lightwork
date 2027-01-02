# Working beside other mods

What the mod does beside each mod it knows, how that was checked, and the runs behind it. The fixes that LiteLights 1.3.0
got from a study of six performance mods are further down.

## What `fabric.mod.json` says

- `breaks`: Fabric Loader doesn't start the game. Its window says "Mod 'Lightwork' is incompatible with any version of mod
  'Iris'", so the player knows which two can't be together. Loader has no place for a reason; the About page and the README
  give it. Only for mods that replace the same code, so that two would draw or
  count the same thing twice with no way for ours to step aside, or that Lightwork takes the place of.
- `conflicts`: the game starts, and Loader writes one line to the log. The mod does something Lightwork does too. Ours
  steps aside by itself, and the row in the settings says "Handled by" and the name of the mod.
- `suggests`: Lightwork was run with it, or uses it when it is there. Loader says nothing if it is missing. Under
  `recommends` it would, at every start and for each of them.

No entry asks for an exact version. A mod that isn't in the list is one that nothing is known against, not one that was
tested.

A row with Automatic, On and Off leaves its work to the other mod on Automatic. On has ours do it as well, except where
the table says "also with On". A row that is a plain switch or a look can't be changed while the other mod is there, and what was chosen
is kept for when it is gone.

"Stand-in" below is a jar with nothing but a `fabric.mod.json`, with the id, version and `provides` of the released jar
(`qa/compat_runs.py`). It shows that the mod is found and the rows step aside. It doesn't show that the two mods get
along, as nothing of the other one runs.

### `breaks`

What the player sees is always Loader's window, and the game doesn't start.

| Mod (id) | Why | How it is known |
|---|---|---|
| Iris (`iris`) | Shader packs replace the terrain, sky, water and shadow drawing that this mod is about | From both mods' work; the message with a stand-in of 1.12.5+mc26.4.1 |
| Opal Shaders (`opal`) | A shader engine of its own that switches Sodium off | From its description; the message with a stand-in |
| Vectors (`vectors`, `vector`) | Lightwork has two pieces of its code and its speed-ups, in the same places, so the work would be done twice | Built from it (CREDITS.md); the message with stand-ins of 1.6.9 and of the other id |
| Sodium Leaf Culling (`sodium_leaf_culling`) | Replaced: Leaf culling has its four modes, in the same method of Sodium's, and takes its setting over once | Built from its idea; the message with a stand-in of 2.0.1 |
| Sodium Density Culling (`sodium_density_culling`) | Replaced: Density culling has all of its settings and takes them over once. Two would each hide mobs by a count of their own | Built from its idea; the message with a stand-in of 1.0.1 |

The old jars of LiteLights, Vibrancy: Vulkanized and Vibrancy need no entry. Lightwork `provides` their ids, so Loader leaves
them out, whatever their version is: with LiteLights 1.3.8+26.4 and Vibrancy: Vulkanized 0.3.1+26.4 in the folder, and with
stand-ins of all three, one of them Vibrancy 4.3.8.0, whose number is higher than ours, only Lightwork was loaded. The log
and one line in the chat say which jars can go.

### `conflicts`

Each was started once with a stand-in on 26.4. The game started, Loader's line was in the log, and exactly the rows named
here said "Handled by" (or why they can't be used, for CrankShaft, Polymer and AntiXray). They step aside because Lightwork has the same thing, in most cases built from that mod's idea.

Since 2.2.0 a row can stand for several things, and some have no row and are always on ("The settings are tidied" in
DECISIONS.md). They still step aside one by one. A row of which only a part is left to the mod says "On: partly" and which
mod has it, and Copy all lists the ones without a row by their ids.

| Mod (id) | Rows that step aside | Notes |
|---|---|---|
| Afterburner (`afterburner`) | Leaf culling, Structure search without a freeze, and 16 things of the Optimizations page, most of them without a row: empty sign lines, explosion particles, menus and the HUD, the frame limit in the background, and the twelve for starting and memory | Only what it does without being asked. Quicker texture filtering, which starts off here, goes to it too once it is on. What is off in both until somebody picks it stays free |
| AntiXray (`antixray`) | Compact chunks and Share chunk packets, also with On | On servers. It changes chunks as they are sent, so these rows say "Unavailable" with that as the reason. The version of the stand-in is made up |
| Async Locator (`asynclocator`) | Structure search without a freeze | No 26.4 build yet |
| BadOptimizations (`badoptimizations`) | The block entity lookup (no row) | |
| Bellows (`bellows`) | Read only the data asked for | |
| BetterF3 (`betterf3`) | Lighter debug screen | It draws a debug screen of its own. Not run together |
| Big Water (`bigwater`) | Large water textures and their two sizes | |
| Blindspot (`blindspot`) | The friends list, the sidebar and the tab list of Remember menus and text, and the blocks under a boat (no row) | |
| CrankShaft (`crankshaft`) | Build mobs once for all shadows, Slower animation far away, Draw mobs of a kind together, also with On | It draws mobs in its own way. These rows say "Unavailable" with that as the reason, not "Handled by" |
| Distant Horizons (`distanthorizons`), Voxy (`voxy`) | No row; the Far Terrain page says why it is off | Far terrain and Far shadows stay off. Voxy has no 26.4 build yet |
| Dynamic Overlays (`dynamic_overlays`) | No row; the Overlays page says why it is off | The overlays module is the same mod |
| Falling Leaves (`fallingleaves`) | Falling leaves | |
| Immersive Storms (`immersive-storms`) | Sandstorms, their dust and fog, drifting sand, sand drifts, Storm atmosphere | 2.0.0 is `immersive_storms` and still provides the old id |
| ModernFix (`modernfix`) | Load models later | The version of the stand-in is made up |
| Moonrise (`moonrise`) | Share chunk packets, the entity tracking of Less work for many players, the plain random numbers (no row); also with On: Quieter chunk tickets, Limit early saves, Repair damaged world files, Render distance up to 64 | It has methods of its own where the last four would patch the game's, which ended the game as soon as a world was opened. They say "Unavailable" with that as the reason |
| Particle Rain (`particlerain`) | Rain and snow, sandstorms and their dust, wall streaks, snow and sand sprites | |
| Polydium (`polydium`) | The text of Remember menus and text | |
| Polymer (`polymer-core`) | Remember registries, Compact chunks, Share chunk packets and Share mob packets, also with On | On servers. It sends each player something else, so these rows say "Unavailable" with that as the reason. The version of the stand-in is made up |
| Snow (`snow`) | Snowy leaves | |
| Snow! Real Magic (`snowrealmagic`) | Snow on blocks, Snow over edges | Real snow in the same places |
| Squall (`squall`) | Lightning in the clouds | |
| Streams Reflowing (`streamsreflowing`) | No row | Our mist and foam at waterfalls step aside while its spray is on. No 26.4 build yet |
| Structure Layout Optimizer (`structure_layout_optimizer`) | The structures of Faster structures and new land | The version of the stand-in is made up |
| Swinging Lanterns (`swinginglanterns`) | Swaying lanterns | |
| 3D Skin Layers (`skinlayers3d`) | Players' second skin layer | Our other 3D details stay on |
| Tempestra (`tempestra`) | Branching lightning | No 26.4 build yet |
| Wakes (`wakes`) | Wakes, their strength and foam | No 26.4 build yet |

Weather Glass is looked for by three likely ids, as its page doesn't name the real one. It has no entry for that reason, and
its rows step aside if one of them is right.

### `suggests`

All of these ran with Lightwork on 26.4, unless it says otherwise.

| Mod (id) | Version | What is different with it |
|---|---|---|
| Sodium (`sodium`) | 0.9.4+mc26.4 | Needed for Realtime and Ray Traced light and leaf culling; those rows say so without it |
| Lithium (`lithium`) | 0.27.1+mc26.4 | It has the ambient particles of biomes (no row), and the explosions of Resting items and quicker explosions |
| ScalableLux (`scalablelux`) | 0.3.0-alpha.0.11+26.4.1 | It has the limit on light updates, both halves of a row that starts off |
| FerriteCore (`ferritecore`) | 9.0.0 | Nothing |
| C2ME (`c2me`) | 0.4.2-alpha.0.172+26.4.1 | Far terrain builds its structures on several threads. It has the order of Pace slow connections, Quieter chunk tickets, Lighter chunk packing, Limit early saves and Render distance up to 64 |
| Better Block Entities (`betterblockentities`) | 1.5.0+mc26.4 | Its chests, signs and beds get Lightwork's shading and shadows |
| Joinery (`joinery`) | 0.9.0+26.4 | Every block of a shared space casts its shadow from where Joinery draws it, and lamps in one shine from where they stand (0.2.0 or newer). Visual snow lies on each block where it is drawn |
| Vanilla+ Features (`vanilla_plus_features`) | 1.3.1+26.4 | Nothing |
| Milestones (`milestones`) | 0.4.2+26.4 | Land predicted from the seed shows its planned roads, and villages' streets, before the chunks exist (Roads and village paths, on; FAR-TERRAIN). In single player and on a LAN world's host; on a server nothing is drawn yet. From 0.4.2, the first that tells its plans; with an older one Lightwork runs as without it, and the log says so once. Neither mod needs the other |
| Groundwork (`groundwork`) | 0.5.2+26.4 | Its village paths show on predicted land through Milestones, which tells them as the villages' streets; without Milestones nothing of Groundwork is predicted. Its shaped ground round structures and its entrance buildings aren't on predicted land: they appear with the chunks |
| LambDynamicLights (`lambdynlights`) | 4.14.1+26.4 | See the README. "Held lights shine like lamps" waits until Dynamic Lights is Off in its settings, which are read from `config/lambdynlights.toml` and never written |
| LambdaBetterGrass (`lambdabettergrass`) | 2.10.0 | See the README |
| ImmediatelyFast (`immediatelyfast`) | 1.18.1+26.4.1 | It has the layers of menus and the HUD (part of Remember menus and text) and the order of sign letters (no row). Each goes by its own switch in `config/immediatelyfast.json`, so what is off there Lightwork does. The outlines of glowing signs stay with Lightwork unless `experimental_sign_text_buffering` is on. See "Beside ImmediatelyFast, More Culling and Krypton" |
| More Culling (`moreculling`) | 1.10.0-beta.1 | Nothing as it comes. Once `leavesCullingMode` in `config/moreculling.toml` is anything but `DEFAULT`, it has Leaf culling. It draws maps in item frames a hair to the side and hides part of a player's marker on them, without Lightwork too. See below |
| Krypton (`krypton`) | 0.3.3 | It has Faster compression, also with On, as it puts a compressor of its own in the place of the game's. Share chunk packets and Share mob packets go on, as it does neither, and use its compressor once for all players who get the same |
| Mod Menu, Continuity 3.0.1 or newer, Visuality, Subtle Effects | not run here | See the README. Continuity has no 26.4 build yet |

## Beside ImmediatelyFast, More Culling and Krypton

Until 2.3.0 the three were under `conflicts`. That only made Loader write a line to the log: the game started with them and
both mods ran. Their code was not looked at. What is here comes from their settings files, from which classes their mixin
lists name, and from runs.

- **Who does what is read once, as the game starts.** The two settings files are never written. A file that can't be read
  counts as "the other mod does it". A switch changed in the other mod counts here from the next start.
- **Leaf culling beside More Culling.** More Culling has leaf modes but comes with none picked, and Leaf culling stepped aside
  anyway, so nobody left out any leaves.
- **More Culling answers first for every block face.** Lightwork asked at the end of the same two methods, Sodium's
  `shouldDrawSide` and the game's `Block.shouldRenderFace`, and was passed over when More Culling had answered at their start.
  Leaf culling then did nothing, and the faces around a lamp that is a full block, such as a lit redstone lamp, were missing
  from the chunk, where the lighting module keeps them for its lights. Both hooks are around the whole method now, so it doesn't matter who answers inside.
- **No part of the three is switched off or changed.**

The numbers are in docs/QA.md under the same title.

## The runs (2026-12-22, for 2.0.0)

`qa/compat_runs.py` has them all: `stack`, `conflicts`, `breaks`, `old-jars`, and `with` for real jars. The versions and
hashes were written down with the runs. The run scripts under `qa/` are not part of the public repository.

| Run | With | What it showed |
|---|---|---|
| `stack` | Sodium 0.9.4, Lithium, ScalableLux, FerriteCore, C2ME, Better Block Entities, Joinery, Vanilla+ Features, all at once | A normal world, a walk in Vanilla, Grid, Realtime and Ray Traced, the rows left to Lithium and ScalableLux with their names on the settings screen, then every row that has a switch turned on, by day and by night. Under the validation layer the only message is from the game itself, when the test makes the window larger |
| `conflicts` | A stand-in for each of the 31 mods | Above |
| `breaks` | A stand-in for each of the six ids | Above |
| `old-jars` | Stand-ins, then the real jars | Above |
| `with` | LambDynamicLights, LambdaBetterGrass and Entity Culling, one at a time | The game starts, and nothing steps aside |
| `with --game=26.4.1` | A player's folder of 29 mods, on 26.4.1: the stack without Better Block Entities, the three above, BadOptimizations 3.0.2, Particle Core 0.3.3, Continuity 3.0.1+26.3, Not Enough Animations, 3D Skin Layers, Jade, AppleSkin, Ixeris, Mod Menu, Tally, Temper and others | The rows for Lithium and BadOptimizations step aside, and nothing of Lightwork's is in the log |
| `qa/seed_server.py` | Lithium, C2ME, FerriteCore, ScalableLux, Joinery and Vanilla+ Features on a dedicated server, the same and Better Block Entities on a client | The server starts without an error, the client joins and gets the seed. The one check that fails is the fingerprint one that also fails without them |

### Real jars of mods in the list (2026-12-22, hardening round)

`compat_runs.py with`: a world is opened, drawn and closed again, and the rows on the screen are compared with the table
above.

| Mod | Version | Result |
|---|---|---|
| ImmediatelyFast | 1.18.0+26.4 | Runs. Faster menus and HUD steps aside |
| More Culling, with Cloth Config 26.4.173 | 1.10.0-beta.1 | Runs. Leaf culling steps aside |
| Krypton | 0.3.3 | Runs. Faster compression steps aside. Share chunk packets did too until 2.0.0-alpha.3; since then see "a3-server" in QA.md |
| Distant Horizons | 3.4.1 | Runs. Far terrain is off |
| BadOptimizations | 3.0.2 | Runs. Faster block entity lookup steps aside |
| Moonrise | 1.3.0+359e7c2 | Runs since this round. Before, opening a world ended the game (the three rows above), and a world never finished closing, as far terrain went on asking for saved chunks |
| Polymer (bundled) | 0.19.1+26.4.1 | Runs. Its five rows are unavailable |
| Structure Layout Optimizer, with Resourceful Config 7.0.0 | 1.1.8+26.4.1 | Runs. Faster structures steps aside |

Not run: the other mods behind the stand-ins; Voxy and the others without a 26.4 build.

## The 26.4 fixes of 1.3.0

Four fixes came from a study of how six performance mods work (2026-12-09), for 1.3.0+26.4. Each was built from that
study's prose only: no other mod's jar or source was opened, and none of these mods was run here (they are not in the QA
stacks). What each fix guards against is therefore from reading, not from a run; the fixes themselves are covered by
unit tests and Lightwork's own runs. The study's other ideas were not chosen and are not built.

For the general list of mods Lightwork works with, see the Compatibility section of the [README](../README.md).

### Vulkan only

On 26.4 Lightwork draws on the Vulkan backend only. When the game runs on OpenGL (Video
Settings > Graphics API set to OpenGL, the `--graphicsBackend opengl` launch argument, or Default where Vulkan
couldn't start), Lightwork switches itself off for the session as the graphics device is created:

- the game draws its own picture, alone or with Sodium, exactly as without Lightwork (checked against vanilla on
  OpenGL, `vo-glplain5` against `vo-vanilla-gl`);
- one toast on the first title screen and one line in the log say so; nothing else is logged;
- Lightwork's settings screen (its key, Mod Menu, Sodium's button) and the single Lightwork page left in Sodium's
  Video Settings open a short explanation of how to switch to Vulkan;
- `lightwork.json` is not written (nor are the old `litelights.json` and `vibrancy_vulkanized.json`, ever), so every setting is back on the next start on Vulkan; far terrain never
  starts, so no far-land store is opened or written.

How it is built: docs/ARCHITECTURE.md, "Vulkan only".

### Run beside on 26.4 (1.3.0+26.4)

All on Vulkan (RADV), Linux, one run each.

| Mod | Version | How it was run |
|---|---|---|
| Sodium | 0.9.4+mc26.4 | Every Sodium run, with Improved Transparency too; Lightwork's 14 pages in its Video Settings |
| Reese's Sodium Options | 2.2.9+mc26.4 | With Sodium |
| Lithium | 0.27.0+mc26.4 | With Sodium |
| Sodium Extra | 0.9.9+mc26.4 | `extra264b`, and the release's full-stack run |
| LambDynamicLights | 4.14.0+26.4 | `ldl264b` (a held torch lights the player and the ground), and the release's full-stack run |
| Layered Clouds | 1.7.1 | Nested in Lightwork; Fabric Loader keeps one copy if another mod brings it too |
| Continuity | none for 26.4 | The overlays module compiles against 3.0.1+26.3 and never starts on 26.4 |

Not run on 26.4: Krypton, ScalableLux, Better Block Entities, FerriteCore, Mod Menu, the weather and water mods that
take over Lightwork's own (Particle Rain, Immersive Storms, Weather Glass, Wakes, Big Water, Streams Reflowing), and
the three mods below.

### Falling leaves on other threads (AsyncParticles, Particle Core)

AsyncParticles runs vanilla's block animation tick (where leaves are dropped) and the particle tick on its own threads,
in "Split" mode several at once; Particle Core ticks large particle groups in parallel. Lightwork's falling leaves hook
both: `LeavesBlockMixin` may drop an extra leaf at the end of a leaf block's animation tick, and `FallingParticleMixin`
steers every falling leaf on the wind.

Up to 1.2.4 `FallingLeaves` assumed the client thread: one shared answer array for `steer`, one shared random, a shared
block position, plain counters and a plain count of the tick's extra leaves. Now:

- the tick's wind is one immutable `Gusts` record in a volatile field, replaced whole by the client tick;
- `steer` returns a new array, so two leaves steered at once keep their own moves;
- the extra leaves are an `AtomicInteger` that is never overspent; the QA counters are adders;
- the leaf drop uses the animation tick's own random (vanilla keeps it per thread) and its own block position;
- `afterLeavesTick` never throws: a failure is logged once and turns Lightwork's extra leaves off until restart,
  because an animation tick hook that throws makes AsyncParticles turn its threaded animation tick off for every mod;
- `LeafColours`' texture averages, read by the leaves and by the water's canopy colours, are in a concurrent map.

Unit test: `FallingLeavesThreadsTest` (eight threads steering and taking leaves at once).

### "In water" from the world (EntityCulling)

EntityCulling's tick culling (on by default) skips most of the tick of entities that are hidden or off camera; their
movement and interpolation go on. The skipped part is where an entity's in-water flag is brought up to date, so for such
a mob `isInWater()` stops changing while its position does. `SplashTracker` (jump splashes) and `WakeSources` (wakes and
entries) decided from that flag when a mob went into or came out of water, so an unseen mob that fell in threw no
splash, and one that swam out of view could throw a phantom splash when it came back.

Both now ask `WaterContact.feetInWater`: the block at the entity's feet holds water (waterlogged blocks included, by the
water fluid tag as vanilla's flag) and the feet are below that water's surface. That is one or two fluid lookups per
entity a tick, within the splash range (48 blocks) and the wake window. It differs from vanilla's flag only for a mob
whose box hangs over water while its middle stands on land, which suits both effects, as both are placed at the feet.
Nothing in Lightwork reads an entity's water flags any more.

Unit test: `WaterContactTest` (a pond, the surface of a top block and of a block under more water, a waterlogged stair,
a thin flow, lava).

### Splashes (Particle Core, the game's Particles setting)

Lightwork's water particles (`SurfaceParticle`, `SquareRingParticle`, `SplashCrownParticle`, `DropletParticle`,
`MistParticle`) are added straight to vanilla's particle engine, with no particle type, so Particle Core's per-type
dials can't reach them, and they ignored the game's own Particles setting. The study's fix was
taken on one condition: splashes must still never be left out because a particle limit is reached.

**Taken, because the condition holds.** Checked in vanilla 26.4's code: `ParticleEngine.add` counts a particle against
a limit only when the particle names one (`Particle.getParticleLimit`), and Lightwork's splash particles name none;
Lightwork's own cap (`ParticleBudget`) counts only the particles it simulates itself. Neither half of the fix adds a
limit:

- **Boxes at the drawn size.** Each ring's box now spans its quad at its largest (the rings' turned by their roll), the
  square ring's its whole sprite, and the plume's the quad as it turns to the camera. Vanilla culls particles by their
  position only, so this changes nothing without mods; Particle Core's Bounding Box mode tests the box, and the rings
  (up to five blocks across) were culled as 0.2-block boxes when their middle left the screen.
- **The game's Particles setting** (`SplashPlan.gameParticlesScale`): All 1, Decreased 2/3 (vanilla skips a third of
  its own there), Minimal 1/15 (the share vanilla still makes of the particles it always shows). It multiplies
  Lightwork's Particle amount for the splash droplets, the waterfall churn and the bow spray, which are made at a rate
  or in a number. A jump splash's ring, ripples and plume are made whatever the setting, so a splash is never dropped.

One count rule does reach them, as it reaches every vanilla particle and did before: vanilla keeps at most 16,384
particles of one render group alive and refuses new ones at random above 12,288. The splashes share vanilla's quad group
with all its other quad particles, so only a scene with more than 12,288 vanilla particles alive could refuse one.
This fix doesn't change that; giving the splashes a group of their own would, but was not asked for.

Unit test: `SplashPlanTest.theGamesParticlesSettingThinsTheDropletsButKeepsTheSplash`.

### Fire decals and AsyncParticles' GPU particles

The study suspected that AsyncParticles, which draws the particles it builds on the graphics card at the end of each
particle group that vanilla's dispatcher draws (matched by translucency), would draw them more than once on frames with
fire's decals, but did not trace vanilla's grouping. **Checked in vanilla 26.4's code: it can happen.**

- `SubmitNodeStorage` keeps one `SubmitNodeCollection` per submit order, each with its own phases, and
  `FeatureRenderDispatcher` makes the groups per phase per order. `submitQuadParticleGroup` puts a particle submit in
  both the order's `solid` phase and its `afterTerrain` phase (`oitTranslucent` with Improved Transparency).
- `QuadParticleFeatureRenderer.prepareGroup` keeps a group even when none of its layers belongs in that phase, and
  `executeGroup` runs for it.
- Lightwork submitted burn marks in order 1 and ember veins in order 2, so a fire in view made two extra solid groups
  and two extra (empty) translucent groups. With AsyncParticles' GPU particles drawn at the end of each, solid ones would
  be drawn three times (same depth and colour, wasted work) and blended ones three times over each other, which shows.
  Lightwork's `MistParticle` and `SoftRainSplash` are blended and, per the study, qualify for its GPU path.

**Fix** (`DecalSubmits`): the soot goes in order 0 with every other particle, and the veins in order 1, put only into
that order's solid phase. Vanilla draws a group's layers in identity-hash order, so the two decals still can't share a
group (fire097), but the soot doesn't need to come after anything in order 0's group: it writes no depth and lies on a
block face, so anything drawn in front of it covers it either way. A fire in view now adds one solid particle group and
no translucent one, and the soot is still laid before the veins. If the collector is not vanilla's (a mod wrapping it),
the veins go through `submitQuadParticleGroup` as before.

Unit test: `DecalSubmitsTest` (groups per phase with and without Improved Transparency, soot before veins).
