# Generated textures

Vibrancy's material and transmission textures say how shiny a block is and what light becomes when it passes through one. Most of them were made from the game's own textures, which are Mojang's and can't be passed on under the MIT licence. They are no longer part of the mod. It works them out when resources load, from the block textures the player has and a short rule for each.

- Fork base: `97c7e96b`
- State: complete
- New classes are in `src/main/java/com/thenathe/vibrancyvulkanized/`, the rules in `src/main/resources/assets/minecraft/rtx/`

## What is shipped and what is not

| | Before | Now |
|---|---|---|
| `textures/rtx/material/block/` | 257 textures | None. 256 rules in `rtx/material/block/`. `cauldron_bottom` was black, which is the same as having none |
| `textures/rtx/transmission/block/` | 11 textures | 8 textures without anything from the game, and 3 rules in `rtx/transmission/block/` for the two lanterns and the redstone torch. 6 are blank, for fire. `water_still` and `water_flow` are patterns that `caustics.kts` draws |
| `textures/block/grass_block_side.png` | The game's texture with 45 texels made transparent, in place of the game's for everyone | None, see "The sides of grass" |

A rule holds ranges and values that were chosen for this mod, and in 53 files a drawing of which texels are meant. None holds a colour or a brightness of the game's textures. `GeneratedOverlaysTest` fails if a texture that isn't blank or plain white is added again.

## Added

- **Rules for overlay textures**: `overlay/OverlayRule.java` reads them, `overlay/OverlayPainter.java` applies them, `overlay/GeneratedOverlays.java` connects both to the atlases. They are applied while the atlases are put together, off the render thread, and again on every resource reload. The result depends on nothing but the rule and the texture, so it is the same on every start. It is kept only in the atlas.
- **Tools**: `tools/classify_textures.py` compares the textures with the game's and made the table at the end. `tools/fit_material_rules.py` worked out the material rules from the old textures. `tools/compare_overlays.py` compares what two test clients saved in the scenario `shading-overlays`.
- **Test pack**: `qa/overlay_pack/` changes a block texture, a material texture and a rule. Its textures are drawn by hand.

### For resource packs

Everything that worked before still does. A texture at `textures/rtx/material/block/<name>.png` or `textures/rtx/transmission/block/<name>.png` in any pack is used as it is, and the rule for it is left out. For blocks without one, the rule is applied to the block texture that is in use, so a pack that changes the block texture changes its material with it, at any resolution.

A rule is `rtx/material/block/<name>.json` or `rtx/transmission/block/<name>.json`, named after the block texture. Packs can replace the mod's or add their own:

```json
{
  "layers": [
    { "shine": [20, 60, 110, 150, 200] },
    { "where": { "saturation": [0.4, 1], "hue": [20, 60] }, "shine": 230 }
  ]
}
```

Layers are painted over each other in the order they are written. A material starts black, which is dull. A transmission texture starts as the block's own texture.

| Entry | Meaning |
|---|---|
| `shine` | The red channel, from 0 to 255: how strong highlights are. One value, or several that are spread evenly from the darkest to the brightest texel of the texture |
| `glow` | The green channel. The shaders don't read it yet, as in v6 |
| `color` | All channels, as `#RRGGBB` or `#RRGGBBAA`. One, or several like for `shine`. Meant for transmission |
| `where` | Which texels the layer covers. All if it is left out |
| `where.brightness` | From 0 for the darkest texel of the texture to 1 for the brightest |
| `where.saturation`, `where.hue` | From 0 to 1, and from 0 to 360 with red at 0 and green at 120 |
| `where.alpha` | From 0 to 1 |
| `where.mask` | Rows of text, `#` for texels that count. Stretched to the size of the texture |
| `holes`, beside `layers` | `true` to cover transparent texels too. They are left out otherwise |
| `animated`, beside `layers` | `true` to make a frame for each frame of the texture. Otherwise the first one is used throughout |
| `same_as`, instead of `layers` | The block texture whose rule is used, such as `minecraft:block/glass` |

Ranges include their first value but not their last, except where that is the largest there is.

## Changed

- **The sides of grass**: a grass block's side is two faces in the same place, dirt with a green edge and over it the same edge in the colour of the biome. Vibrancy adds its light to what is on screen, once per face, so the edge got twice the light. Upstream's `grass_block_side.png` (`24cf807d`) cut the edge out of the lower face. That replaced the texture for the whole game, and won over the game's own even with all lights off. Now the light shaders leave out the lower face where the upper one covers it. Which sprites these are comes from the model in use, so it follows resource packs, and nothing is left out for models with one face. It also holds for grass blocks drawn as entities. Files: `render/CoveredSprite.java`, `shaders/include/covered_sprite.glsl`, `render/LightPipelines.java`.
- **Overlay atlases**: `net/typho/vibrancy/mixin/atlas/AtlasManagerMixin.java` asks for a rule before it falls back to a black material or the block's own texture.

## Adopted

None. The values in the rules follow The Typhothanian's textures, and the hand-drawn masks are shapes he drew. Both are his work under the MIT licence.

## Removed or deferred

| What | State |
|---|---|
| The textures listed below as anything but "original", and the originals among the materials, which are simple rules too | Removed. They stay in the history of the repository up to `97c7e96b` |

## Differences from the old textures

Measured on what was in the atlases of a running game, over the texels that can be seen, with the game's own textures. "Difference" is that of the channel that differs most, out of 255.

Of the 257 materials, 153 are exactly as before, 224 differ by at most 1 on average and 253 by at most 3. These are the other four, and those with single texels that are far off:

| Texture | Mean | Largest | What it is |
|---|---|---|---|
| `redstone_torch` (material) | 34 | 255 | 4 of 30 texels, only in the glow that no shader reads. The old texture was made for another shape of the torch |
| `redstone_block` (material) | 25 | 32 | Its shine is the same. The rest was the game's colour in channels that nothing reads |
| `weathered_copper_trapdoor` | 5.6 | 15 | Slightly less contrast |
| `water_flow` | 4.5 | 158 | One texel in 13 is off by more than 32. The old texture doesn't follow today's |
| `weathered_chiseled_copper` | 2.8 | 14 | Slightly less contrast |
| `redstone_torch` (transmission) | 2.5 | 34 | The yellow of the flame is a gradient of our own |
| `green_glazed_terracotta`, `smoker_front_on`, `frosted_ice_1`, `respawn_anchor_top_off`, `spawner`, `vault_front_off`, `end_portal_frame_side`, `raw_copper_block` | up to 1.6 | 35 to 255 | One to three single texels each |

No difference could be seen in the pictures of `shading-overlays`.

## Optimizations

None.

## Tested

All on Vulkan with a Radeon RX 9070 XT, in the jar with LiteLights. "Before" is the jar at `97c7e96b`.

| Run in `qa/runs/` | What | Result |
|---|---|---|
| `tx-before`, `tx-after`, `tx-after-again` | `shading-overlays`: metals, copper, stones, patterned blocks, glass and ice, armour, grass by night and day | Same pictures before and after. Both runs after it made exactly the same overlays from the rules. The transmission of leaves, which has no rule and is the game's own image, differs in transparent texels only, whose colour the game fills in while mip levels are made |
| `tx-pack` | The same with `qa/overlay_pack` | Iron is striped, 32 texels wide, and so is its shine. Gold has the pack's material texture, diamond the pack's rule. No other sprite changed |
| `tx-raking`, `tx-rt` and the same with `-before` | With Faux PBR and raking light, and with ray tracing | Same pictures before and after |
| `tx-nocover` | With a pack that turns `isCovered` off | The edge of grass gets twice the light, so the new code is what prevents it |
| `tx-all` | `all` | 22 checks passed |
| `tx-settings` | `settings` with `qa/legacy_pack` and `resource_packs/glowing_ores` | 14 checks passed |
| `tx-shading`, `tx-shading-before` | `shading` | 9 of 25 checks fail before and after, the same ones: "nothing is left of it" compares pictures byte for byte, which the stars and fireflies of LiteLights rule out. The pictures look right |

Not tested: LambdaBetterGrass, which has no version for 26.4 in the test setup. Resource packs made by other people.

## Known risks

- A pack that draws a block in a very different way gets a material that follows its brightness, but masks stay where they are, as the old textures did.
- Packs that replace the light shaders without `covered_sprite.glsl` get twice the light on the edge of grass again.
- The classes in the table come from comparing pixels. They measure likeness, not how a texture was made. "Drawn" textures have shapes that the game's colours don't explain, such as rivets on copper, so they are probably The Typhothanian's own, but they outline things in the game's textures. For these 45 it can't be settled from the files alone whether they are derived. They are rules now as well, with his drawing as a mask.

## Every texture that was shipped

| Class | Meaning |
|---|---|
| game pixels | A part of it is copied from the game's texture |
| game shading | More than four values that follow the colours of the game's texture |
| game shapes | Up to four values, with a border wherever the game's colour changes |
| game outline | One value, with the holes of the game's texture |
| drawn | Up to four values with shapes of their own. Can't be settled, see above |
| original | Nothing from the game |

| Atlas | game pixels | game shading | game shapes | game outline | drawn | original | All |
|---|---|---|---|---|---|---|---|
| Material | 1 | 90 | 97 | 12 | 45 | 12 | 257 |
| Transmission | 3 | 0 | 0 | 0 | 0 | 8 | 11 |
| Override | 1 | 0 | 0 | 0 | 0 | 0 | 1 |

"By the game's colour" is how many texels have the usual value for the colour that the game's texture has there.

| Atlas | Texture | Class | Why |
|---|---|---|---|
| override | grass_block_side | game pixels | 100% of the texels are the game's, holes of its own |
| material | amethyst_block | game shading | red: 6 values, 100% by the game's colour, correlation 0.95 |
| material | amethyst_cluster | game shading | red: 7 values, 100% by the game's colour, correlation 0.97; the game's holes |
| material | ancient_debris_side | game shapes | red: 4 values, 100% by the game's colour, correlation 0.94 |
| material | ancient_debris_top | game shading | red: 5 values, 100% by the game's colour, correlation 0.97 |
| material | anvil | game shading | red: 6 values, 100% by the game's colour, correlation 0.98 |
| material | anvil_top | game shapes | red: 4 values, 100% by the game's colour, correlation 0.97; the game's holes |
| material | basalt_side | game shading | red: 5 values, 100% by the game's colour, correlation 1.00 |
| material | basalt_top | game shading | red: 7 values, 100% by the game's colour, correlation 0.99 |
| material | beacon | original | green: 255 everywhere |
| material | bedrock | game shading | red: 5 values, 100% by the game's colour, correlation 1.00 |
| material | black_glazed_terracotta | game shapes | red: 3 values, 100% by the game's colour, correlation 0.69 |
| material | black_stained_glass | game shapes | red: 2 values, 100% by the game's colour, correlation 0.00 |
| material | blast_furnace_front | drawn | red: 4 values, 79% by the game's colour, correlation 0.78 |
| material | blast_furnace_front_on | drawn | red: 4 values, 79% by the game's colour, correlation 0.71; green: 2 values, 100% by the game's colour, correlation 0.12 |
| material | blast_furnace_side | drawn | red: 3 values, 84% by the game's colour, correlation 0.83 |
| material | blast_furnace_top | drawn | red: 2 values, 90% by the game's colour, correlation 0.79 |
| material | blue_glazed_terracotta | game shapes | red: 3 values, 100% by the game's colour, correlation 0.89 |
| material | blue_ice | game shading | red: 5 values, 100% by the game's colour, correlation 0.98 |
| material | blue_stained_glass | game shapes | red: 2 values, 100% by the game's colour, correlation 0.00 |
| material | bone_block_side | game shapes | red: 4 values, 100% by the game's colour, correlation 1.00 |
| material | bone_block_top | game shading | red: 6 values, 100% by the game's colour, correlation 0.92 |
| material | brown_glazed_terracotta | game shapes | red: 3 values, 100% by the game's colour, correlation 0.58 |
| material | brown_stained_glass | game shapes | red: 2 values, 100% by the game's colour, correlation 0.00 |
| material | calibrated_sculk_sensor_amethyst | game shading | red: 6 values, 100% by the game's colour, correlation 0.99; the game's holes |
| material | calibrated_sculk_sensor_input_side | game shading | red: 5 values, 100% by the game's colour, correlation 0.87; the game's holes |
| material | calibrated_sculk_sensor_top | game shading | red: 5 values, 100% by the game's colour, correlation 0.94 |
| material | campfire_fire | game outline | green: 255 everywhere; the game's holes |
| material | campfire_log_lit | game shapes | green: 2 values, 100% by the game's colour, correlation 0.76 |
| material | cauldron_bottom | game outline | the game's holes |
| material | cauldron_inner | game shapes | red: 4 values, 100% by the game's colour, correlation 0.99 |
| material | cauldron_side | game shading | red: 8 values, 100% by the game's colour, correlation 0.55 |
| material | cauldron_top | game shading | red: 7 values, 100% by the game's colour, correlation 0.96; the game's holes |
| material | cave_vines_lit | game shapes | green: 2 values, 100% by the game's colour, correlation 0.48; the game's holes |
| material | cave_vines_plant_lit | game shapes | green: 2 values, 100% by the game's colour, correlation 0.57; the game's holes |
| material | chipped_anvil_top | game shading | red: 7 values, 100% by the game's colour, correlation 0.94; the game's holes |
| material | chiseled_copper | drawn | red: 4 values, 62% by the game's colour, correlation 0.46 |
| material | chiseled_deepslate | game shading | red: 6 values, 100% by the game's colour, correlation 0.97 |
| material | chiseled_tuff | game shading | red: 7 values, 100% by the game's colour, correlation 0.94 |
| material | chiseled_tuff_bricks | game shading | red: 8 values, 91% by the game's colour, correlation 0.98 |
| material | chiseled_tuff_bricks_top | game shading | red: 8 values, 100% by the game's colour, correlation 0.99 |
| material | chiseled_tuff_top | game shading | red: 6 values, 100% by the game's colour, correlation 0.97 |
| material | coal_block | game shading | red: 5 values, 100% by the game's colour, correlation 0.77 |
| material | coal_ore | game shading | red: 6 values, 100% by the game's colour, correlation -0.55 |
| material | cobbled_deepslate | game shading | red: 6 values, 100% by the game's colour, correlation 0.96 |
| material | copper_block | drawn | red: 2 values, 94% by the game's colour, correlation -0.09 |
| material | copper_bulb | drawn | red: 3 values, 94% by the game's colour, correlation 0.81 |
| material | copper_bulb_lit | drawn | red: 3 values, 94% by the game's colour, correlation -0.88; green: 2 values, 100% by the game's colour, correlation 0.89 |
| material | copper_bulb_lit_powered | drawn | red: 3 values, 94% by the game's colour, correlation -0.88; green: 2 values, 100% by the game's colour, correlation 0.89 |
| material | copper_bulb_powered | drawn | red: 3 values, 94% by the game's colour, correlation 0.79 |
| material | copper_door_bottom | drawn | red: 3 values, 60% by the game's colour, correlation -0.39 |
| material | copper_door_top | drawn | red: 2 values, 75% by the game's colour, correlation -0.02; the game's holes |
| material | copper_grate | game outline | red: 180 everywhere; the game's holes |
| material | copper_ore | game shading | red: 7 values, 100% by the game's colour, correlation 0.24 |
| material | copper_trapdoor | drawn | red: 3 values, 59% by the game's colour, correlation -0.03; the game's holes |
| material | cracked_deepslate_bricks | game shading | red: 6 values, 100% by the game's colour, correlation 0.94 |
| material | cracked_deepslate_tiles | game shading | red: 6 values, 100% by the game's colour, correlation 0.96 |
| material | crying_obsidian | game shapes | red: 4 values, 100% by the game's colour, correlation 0.35 |
| material | cut_copper | drawn | red: 2 values, 90% by the game's colour, correlation 0.66 |
| material | cyan_glazed_terracotta | game shapes | red: 3 values, 100% by the game's colour, correlation 0.65 |
| material | cyan_stained_glass | game shapes | red: 2 values, 100% by the game's colour, correlation 0.00 |
| material | damaged_anvil_top | game shading | red: 7 values, 100% by the game's colour, correlation 0.94; the game's holes |
| material | dark_prismarine | game shading | red: 5 values, 100% by the game's colour, correlation 0.96 |
| material | deepslate | game shading | red: 5 values, 100% by the game's colour, correlation 0.99 |
| material | deepslate_bricks | game shading | red: 6 values, 100% by the game's colour, correlation 0.96 |
| material | deepslate_coal_ore | game shading | red: 5 values, 96% by the game's colour, correlation -0.28 |
| material | deepslate_copper_ore | game shading | red: 6 values, 100% by the game's colour, correlation 0.57 |
| material | deepslate_diamond_ore | game shading | red: 5 values, 100% by the game's colour, correlation 0.77 |
| material | deepslate_emerald_ore | game shading | red: 7 values, 100% by the game's colour, correlation 0.64 |
| material | deepslate_gold_ore | game shading | red: 5 values, 100% by the game's colour, correlation 0.80 |
| material | deepslate_iron_ore | game shading | red: 6 values, 100% by the game's colour, correlation 0.77 |
| material | deepslate_lapis_ore | game shading | red: 5 values, 100% by the game's colour, correlation 0.26 |
| material | deepslate_redstone_ore | game shapes | green: 2 values, 100% by the game's colour, correlation 0.04 |
| material | deepslate_tiles | game shading | red: 6 values, 100% by the game's colour, correlation 0.96 |
| material | deepslate_top | game shading | red: 5 values, 100% by the game's colour, correlation 0.99 |
| material | detector_rail | game shading | red: 5 values, 90% by the game's colour, correlation 0.64; the game's holes |
| material | detector_rail_on | game shading | red: 5 values, 100% by the game's colour, correlation 0.70; the game's holes |
| material | diamond_block | game shading | red: 9 values, 100% by the game's colour, correlation 0.95 |
| material | diamond_ore | game shading | red: 5 values, 100% by the game's colour, correlation 0.60 |
| material | dragon_egg | game shapes | red: 3 values, 100% by the game's colour, correlation 0.93 |
| material | emerald_block | game shading | red: 6 values, 100% by the game's colour, correlation 0.97 |
| material | emerald_ore | game shading | red: 7 values, 100% by the game's colour, correlation 0.33 |
| material | enchanting_table_bottom | game shapes | red: 4 values, 100% by the game's colour, correlation 0.96 |
| material | enchanting_table_side | game shading | red: 10 values, 100% by the game's colour, correlation 0.82; green: 2 values, 100% by the game's colour, correlation -0.33; the game's holes |
| material | enchanting_table_top | game shading | red: 6 values, 100% by the game's colour, correlation 0.97 |
| material | end_portal_frame_side | game shading | red: 5 values, 100% by the game's colour, correlation -0.84; the game's holes |
| material | end_portal_frame_top | game shading | red: 5 values, 100% by the game's colour, correlation -0.23 |
| material | end_rod | game shapes | green: 2 values, 100% by the game's colour, correlation 0.94; the game's holes |
| material | exposed_chiseled_copper | drawn | red: 4 values, 61% by the game's colour, correlation 0.40 |
| material | exposed_copper | drawn | red: 2 values, 94% by the game's colour, correlation -0.01 |
| material | exposed_copper_bulb | drawn | red: 3 values, 89% by the game's colour, correlation 0.79 |
| material | exposed_copper_bulb_lit | drawn | red: 3 values, 94% by the game's colour, correlation -0.72; green: 2 values, 100% by the game's colour, correlation 0.73 |
| material | exposed_copper_bulb_lit_powered | drawn | red: 3 values, 94% by the game's colour, correlation -0.71; green: 2 values, 100% by the game's colour, correlation 0.72 |
| material | exposed_copper_bulb_powered | drawn | red: 3 values, 89% by the game's colour, correlation 0.77 |
| material | exposed_copper_door_bottom | drawn | red: 3 values, 60% by the game's colour, correlation -0.40 |
| material | exposed_copper_door_top | drawn | red: 2 values, 75% by the game's colour, correlation -0.02; the game's holes |
| material | exposed_copper_grate | game outline | red: 135 everywhere; the game's holes |
| material | exposed_copper_trapdoor | drawn | red: 3 values, 61% by the game's colour, correlation -0.04; the game's holes |
| material | exposed_cut_copper | drawn | red: 2 values, 93% by the game's colour, correlation 0.71 |
| material | fire_0 | game outline | green: 255 everywhere; the game's holes |
| material | fire_1 | game outline | green: 255 everywhere; the game's holes |
| material | frosted_ice_0 | game shading | red: 5 values, 100% by the game's colour, correlation 0.93 |
| material | frosted_ice_1 | game shading | red: 5 values, 100% by the game's colour, correlation 0.90 |
| material | frosted_ice_2 | game shading | red: 5 values, 100% by the game's colour, correlation 0.85 |
| material | frosted_ice_3 | game shading | red: 5 values, 100% by the game's colour, correlation 0.82 |
| material | furnace_front_on | game shapes | green: 2 values, 100% by the game's colour, correlation 0.54 |
| material | glass | game shapes | red: 2 values, 100% by the game's colour, correlation 0.94 |
| material | glowstone | game shapes | green: 2 values, 100% by the game's colour, correlation 0.89 |
| material | gold_block | game shading | red: 9 values, 100% by the game's colour, correlation 0.93 |
| material | gold_ore | game shading | red: 5 values, 100% by the game's colour, correlation 0.63 |
| material | gray_glazed_terracotta | game shapes | red: 3 values, 100% by the game's colour, correlation 0.81 |
| material | gray_stained_glass | game shapes | red: 2 values, 100% by the game's colour, correlation 0.00 |
| material | green_glazed_terracotta | game shapes | red: 3 values, 100% by the game's colour, correlation 0.63 |
| material | green_stained_glass | game shapes | red: 2 values, 100% by the game's colour, correlation 0.00 |
| material | heavy_core | game shading | red: 8 values, 100% by the game's colour, correlation 0.98; the game's holes |
| material | ice | game shading | red: 5 values, 100% by the game's colour, correlation 0.95 |
| material | iron_bars | game shading | red: 5 values, 100% by the game's colour, correlation 0.99; the game's holes |
| material | iron_block | game shading | red: 11 values, 100% by the game's colour, correlation 0.99 |
| material | iron_chain | game shapes | red: 3 values, 100% by the game's colour, correlation 0.97; the game's holes |
| material | iron_door_bottom | game shading | red: 8 values, 100% by the game's colour, correlation 0.80 |
| material | iron_door_top | game shading | red: 7 values, 100% by the game's colour, correlation 0.64; the game's holes |
| material | iron_ore | game shading | red: 6 values, 100% by the game's colour, correlation 0.57 |
| material | iron_trapdoor | game shading | red: 6 values, 100% by the game's colour, correlation 0.98; the game's holes |
| material | jack_o_lantern | game shapes | green: 2 values, 100% by the game's colour, correlation 0.84 |
| material | lantern | game shapes | green: 2 values, 100% by the game's colour, correlation 0.92; the game's holes |
| material | lapis_block | game shading | red: 9 values, 100% by the game's colour, correlation 0.90 |
| material | lapis_ore | game shading | red: 5 values, 100% by the game's colour, correlation -0.18 |
| material | large_amethyst_bud | game shading | red: 7 values, 100% by the game's colour, correlation 0.98; the game's holes |
| material | lava_flow | original | green: 255 everywhere |
| material | lava_still | original | green: 255 everywhere |
| material | light_blue_glazed_terracotta | drawn | red: 3 values, 89% by the game's colour, correlation 0.21 |
| material | light_blue_stained_glass | game shapes | red: 2 values, 100% by the game's colour, correlation 0.00 |
| material | light_gray_glazed_terracotta | game shapes | red: 3 values, 100% by the game's colour, correlation 0.73 |
| material | light_gray_stained_glass | game shapes | red: 2 values, 100% by the game's colour, correlation 0.00 |
| material | lime_glazed_terracotta | drawn | red: 3 values, 94% by the game's colour, correlation 0.86 |
| material | lime_stained_glass | game shapes | red: 2 values, 100% by the game's colour, correlation 0.00 |
| material | magenta_glazed_terracotta | game shapes | red: 3 values, 100% by the game's colour, correlation 0.42 |
| material | magenta_stained_glass | game shapes | red: 2 values, 100% by the game's colour, correlation 0.00 |
| material | magma | game shapes | green: 2 values, 100% by the game's colour, correlation 0.92 |
| material | medium_amethyst_bud | game shading | red: 5 values, 100% by the game's colour, correlation 0.99; the game's holes |
| material | nether_portal | original | green: 255 everywhere |
| material | netherite_block | game shading | red: 8 values, 100% by the game's colour, correlation 0.98 |
| material | obsidian | game shapes | red: 4 values, 100% by the game's colour, correlation 0.96 |
| material | ochre_froglight_side | original | green: 255 everywhere |
| material | ochre_froglight_top | original | green: 255 everywhere |
| material | orange_glazed_terracotta | game shapes | red: 3 values, 100% by the game's colour, correlation 0.58 |
| material | orange_stained_glass | game shapes | red: 2 values, 100% by the game's colour, correlation 0.00 |
| material | oxidized_chiseled_copper | drawn | red: 4 values, 62% by the game's colour, correlation 0.46 |
| material | oxidized_copper | drawn | red: 2 values, 95% by the game's colour, correlation -0.06 |
| material | oxidized_copper_bulb | drawn | red: 3 values, 84% by the game's colour, correlation 0.75 |
| material | oxidized_copper_bulb_lit | drawn | red: 3 values, 95% by the game's colour, correlation -0.45; green: 2 values, 100% by the game's colour, correlation 0.46 |
| material | oxidized_copper_bulb_lit_powered | drawn | red: 3 values, 95% by the game's colour, correlation -0.45; green: 2 values, 100% by the game's colour, correlation 0.45 |
| material | oxidized_copper_bulb_powered | drawn | red: 3 values, 84% by the game's colour, correlation 0.73 |
| material | oxidized_copper_door_bottom | drawn | red: 3 values, 65% by the game's colour, correlation -0.43 |
| material | oxidized_copper_door_top | drawn | red: 2 values, 75% by the game's colour, correlation -0.01; the game's holes |
| material | oxidized_copper_grate | game outline | red: 50 everywhere; the game's holes |
| material | oxidized_copper_trapdoor | drawn | red: 3 values, 62% by the game's colour, correlation -0.17; the game's holes |
| material | oxidized_cut_copper | game shapes | red: 2 values, 100% by the game's colour, correlation 0.85 |
| material | packed_ice | game shading | red: 6 values, 100% by the game's colour, correlation 0.98 |
| material | pearlescent_froglight_side | original | green: 255 everywhere |
| material | pearlescent_froglight_top | original | green: 255 everywhere |
| material | pink_glazed_terracotta | game shapes | red: 3 values, 100% by the game's colour, correlation 0.91 |
| material | pink_stained_glass | game shapes | red: 2 values, 100% by the game's colour, correlation 0.00 |
| material | polished_basalt_side | game shading | red: 6 values, 100% by the game's colour, correlation 0.99 |
| material | polished_basalt_top | game shading | red: 6 values, 100% by the game's colour, correlation 1.00 |
| material | polished_deepslate | game shading | red: 7 values, 100% by the game's colour, correlation 0.96 |
| material | polished_tuff | game shading | red: 8 values, 100% by the game's colour, correlation 0.98 |
| material | powered_rail | game shading | red: 6 values, 100% by the game's colour, correlation 0.81; the game's holes |
| material | powered_rail_on | game shading | red: 6 values, 100% by the game's colour, correlation 0.84; the game's holes |
| material | prismarine | game shading | red: 5 values, 100% by the game's colour, correlation 1.00 |
| material | prismarine_bricks | game shading | red: 8 values, 100% by the game's colour, correlation 0.99 |
| material | purple_glazed_terracotta | drawn | red: 3 values, 91% by the game's colour, correlation 0.89 |
| material | purple_stained_glass | game shapes | red: 2 values, 100% by the game's colour, correlation 0.00 |
| material | rail | game shading | red: 5 values, 100% by the game's colour, correlation 0.81; the game's holes |
| material | rail_corner | game shading | red: 5 values, 100% by the game's colour, correlation 0.79; the game's holes |
| material | raw_copper_block | game shading | red: 6 values, 100% by the game's colour, correlation 0.86 |
| material | raw_gold_block | game shading | red: 6 values, 100% by the game's colour, correlation 0.99 |
| material | raw_iron_block | game shading | red: 7 values, 100% by the game's colour, correlation 0.98 |
| material | red_glazed_terracotta | game shapes | red: 3 values, 100% by the game's colour, correlation 0.81 |
| material | red_stained_glass | game shapes | red: 2 values, 100% by the game's colour, correlation 0.00 |
| material | redstone_block | game pixels | 100% of the texels are the game's |
| material | redstone_lamp_on | game shapes | green: 2 values, 100% by the game's colour, correlation 0.91 |
| material | redstone_ore | game shapes | green: 2 values, 100% by the game's colour, correlation -0.58 |
| material | redstone_torch | game shapes | green: 2 values, 100% by the game's colour, correlation 0.23; holes of its own |
| material | reinforced_deepslate_bottom | game shading | red: 9 values, 100% by the game's colour, correlation 0.93 |
| material | reinforced_deepslate_side | game shading | red: 12 values, 100% by the game's colour, correlation 0.93 |
| material | reinforced_deepslate_top | game shading | red: 10 values, 100% by the game's colour, correlation 0.93 |
| material | respawn_anchor_bottom | game shapes | red: 4 values, 100% by the game's colour, correlation 0.35 |
| material | respawn_anchor_side0 | game shapes | red: 4 values, 100% by the game's colour, correlation 0.71 |
| material | respawn_anchor_side1 | game shapes | red: 4 values, 100% by the game's colour, correlation 0.46 |
| material | respawn_anchor_side2 | game shapes | red: 4 values, 100% by the game's colour, correlation 0.36 |
| material | respawn_anchor_side3 | game shapes | red: 4 values, 100% by the game's colour, correlation 0.29 |
| material | respawn_anchor_side4 | game shapes | red: 4 values, 100% by the game's colour, correlation 0.23 |
| material | respawn_anchor_top | game shapes | red: 3 values, 100% by the game's colour, correlation 0.32; green: 2 values, 100% by the game's colour, correlation 0.09 |
| material | respawn_anchor_top_off | game shapes | red: 3 values, 100% by the game's colour, correlation 0.86 |
| material | sea_lantern | game shapes | green: 2 values, 100% by the game's colour, correlation 0.91 |
| material | sea_pickle | game shapes | green: 2 values, 100% by the game's colour, correlation 0.87; the game's holes |
| material | shroomlight | game shapes | green: 2 values, 100% by the game's colour, correlation 0.87 |
| material | small_amethyst_bud | game shapes | red: 4 values, 100% by the game's colour, correlation 0.99; the game's holes |
| material | smoker_front_on | game shapes | green: 2 values, 100% by the game's colour, correlation 0.42 |
| material | smooth_basalt | game shading | red: 6 values, 100% by the game's colour, correlation 1.00 |
| material | soul_campfire_fire | game outline | green: 255 everywhere; the game's holes |
| material | soul_campfire_log_lit | game shapes | green: 2 values, 100% by the game's colour, correlation 0.75 |
| material | soul_fire_0 | game outline | green: 255 everywhere; the game's holes |
| material | soul_fire_1 | game outline | green: 255 everywhere; the game's holes |
| material | soul_lantern | game shapes | green: 2 values, 100% by the game's colour, correlation 0.91; the game's holes |
| material | soul_torch | game shapes | green: 2 values, 100% by the game's colour, correlation 0.74; the game's holes |
| material | spawner | game shapes | red: 2 values, 100% by the game's colour, correlation 0.00; the game's holes |
| material | tinted_glass | game shapes | red: 2 values, 100% by the game's colour, correlation -0.06 |
| material | torch | game shapes | green: 2 values, 100% by the game's colour, correlation 0.83; the game's holes |
| material | trial_spawner_bottom | game outline | red: 200 everywhere; the game's holes |
| material | trial_spawner_side_active | game shapes | red: 2 values, 100% by the game's colour, correlation 0.78; the game's holes |
| material | trial_spawner_side_active_ominous | game shapes | red: 2 values, 100% by the game's colour, correlation 0.56; the game's holes |
| material | trial_spawner_side_inactive | game shapes | red: 2 values, 100% by the game's colour, correlation -0.79; the game's holes |
| material | trial_spawner_side_inactive_ominous | game shapes | red: 2 values, 100% by the game's colour, correlation 0.39; the game's holes |
| material | trial_spawner_top_active | game shapes | red: 3 values, 100% by the game's colour, correlation 0.47 |
| material | trial_spawner_top_active_ominous | game shapes | red: 3 values, 100% by the game's colour, correlation 0.43 |
| material | trial_spawner_top_ejecting_reward | game shapes | red: 3 values, 100% by the game's colour, correlation 0.78 |
| material | trial_spawner_top_ejecting_reward_ominous | game shapes | red: 3 values, 100% by the game's colour, correlation 0.80 |
| material | trial_spawner_top_inactive | game shapes | red: 2 values, 100% by the game's colour, correlation -0.49 |
| material | trial_spawner_top_inactive_ominous | game shapes | red: 2 values, 100% by the game's colour, correlation 0.45 |
| material | tuff | game shading | red: 5 values, 100% by the game's colour, correlation 0.97 |
| material | tuff_bricks | game shading | red: 7 values, 100% by the game's colour, correlation 0.97 |
| material | vault_bottom | original | red: 200 everywhere |
| material | vault_bottom_ominous | original | red: 200 everywhere |
| material | vault_front_ejecting | game shapes | red: 3 values, 100% by the game's colour, correlation 0.14; the game's holes |
| material | vault_front_ejecting_ominous | game shapes | red: 3 values, 100% by the game's colour, correlation 0.04; the game's holes |
| material | vault_front_off | game shapes | red: 4 values, 100% by the game's colour, correlation -0.80; the game's holes |
| material | vault_front_off_ominous | game shapes | red: 4 values, 100% by the game's colour, correlation -0.74; the game's holes |
| material | vault_front_on | game shapes | red: 4 values, 100% by the game's colour, correlation 0.32; the game's holes |
| material | vault_front_on_ominous | game shapes | red: 4 values, 100% by the game's colour, correlation 0.24; the game's holes |
| material | vault_side_off | game shapes | red: 3 values, 100% by the game's colour, correlation -0.87; the game's holes |
| material | vault_side_off_ominous | game shapes | red: 3 values, 100% by the game's colour, correlation -0.87; the game's holes |
| material | vault_side_on | game shapes | red: 3 values, 100% by the game's colour, correlation -0.07; the game's holes |
| material | vault_side_on_ominous | game shapes | red: 3 values, 100% by the game's colour, correlation -0.16; the game's holes |
| material | vault_top | game shapes | red: 3 values, 100% by the game's colour, correlation -0.37 |
| material | vault_top_ejecting | game shapes | red: 3 values, 100% by the game's colour, correlation 0.65 |
| material | vault_top_ejecting_ominous | game shapes | red: 3 values, 100% by the game's colour, correlation 0.71 |
| material | vault_top_ominous | game shapes | red: 3 values, 100% by the game's colour, correlation -0.10 |
| material | verdant_froglight_side | original | green: 255 everywhere |
| material | verdant_froglight_top | original | green: 255 everywhere |
| material | water_flow | game shading | red: 5 values, 100% by the game's colour, correlation 0.72 |
| material | water_still | game shading | red: 5 values, 100% by the game's colour, correlation 0.94 |
| material | weathered_chiseled_copper | drawn | red: 4 values, 63% by the game's colour, correlation 0.48 |
| material | weathered_copper | drawn | red: 2 values, 94% by the game's colour, correlation -0.07 |
| material | weathered_copper_bulb | drawn | red: 3 values, 87% by the game's colour, correlation 0.79 |
| material | weathered_copper_bulb_lit | drawn | red: 3 values, 94% by the game's colour, correlation -0.68; green: 2 values, 100% by the game's colour, correlation 0.69 |
| material | weathered_copper_bulb_lit_powered | drawn | red: 3 values, 94% by the game's colour, correlation -0.67; green: 2 values, 100% by the game's colour, correlation 0.68 |
| material | weathered_copper_bulb_powered | drawn | red: 3 values, 88% by the game's colour, correlation 0.76 |
| material | weathered_copper_door_bottom | drawn | red: 3 values, 62% by the game's colour, correlation -0.44 |
| material | weathered_copper_door_top | drawn | red: 2 values, 75% by the game's colour, correlation -0.00; the game's holes |
| material | weathered_copper_grate | game outline | red: 90 everywhere; the game's holes |
| material | weathered_copper_trapdoor | drawn | red: 3 values, 60% by the game's colour, correlation -0.15; the game's holes |
| material | weathered_cut_copper | game shapes | red: 2 values, 100% by the game's colour, correlation 0.85 |
| material | white_glazed_terracotta | game shapes | red: 3 values, 100% by the game's colour, correlation 0.84 |
| material | white_stained_glass | game shapes | red: 2 values, 100% by the game's colour, correlation 0.00 |
| material | yellow_glazed_terracotta | game shapes | red: 3 values, 100% by the game's colour, correlation 0.93 |
| material | yellow_stained_glass | game shapes | red: 2 values, 100% by the game's colour, correlation 0.00 |
| transmission | campfire_fire | original | blank |
| transmission | fire_0 | original | blank |
| transmission | fire_1 | original | blank |
| transmission | lantern | game pixels | 100% of the texels are the game's, holes of its own |
| transmission | redstone_torch | game pixels | 80% of the texels are the game's, holes of its own |
| transmission | soul_campfire_fire | original | blank |
| transmission | soul_fire_0 | original | blank |
| transmission | soul_fire_1 | original | blank |
| transmission | soul_lantern | game pixels | 100% of the texels are the game's, holes of its own |
| transmission | water_flow | original | white with a pattern in alpha, drawn by caustics.kts |
| transmission | water_still | original | white with a pattern in alpha, drawn by caustics.kts |
