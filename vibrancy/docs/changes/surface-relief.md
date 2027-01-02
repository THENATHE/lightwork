# Surface relief

One row of the settings, Surface relief (`surfaces.relief`), decides how the textures of terrain get their relief. Everything is off by default, and then no shader, texture or picture is different from before.

| Choice | What it does |
|---|---|
| Off | |
| Side light | Raking light, see [surface-shading.md](surface-shading.md), now following the shapes a texture shows instead of every texel |
| Bumps | Shading as if the surface leaned: the usual bump mapping, one value per texel |
| Deep | Joints and hollows have real depth. They shift as the camera moves, have sides, and lie in the shadow of what is around them |
| Deep and side light | Both |

| Id in `lightwork.json` | Field in `VibrancySettings` | Default | Range |
|---|---|---|---|
| `surfaces.relief` | `rakingLightEnabled`, `surfaceDepth` | Off | |
| `surfaces.relief_strength` | `rakingLightStrength` | 100 % | 0 to 200 %. Side light intensity, for bumps as well |
| `surfaces.depth_strength` | `surfaceDepthStrength` | 100 % | 0 to 200 %. Depth intensity, Deep only. 100 % is a sixteenth of a block. Until schema 9 both had one slider |
| `surfaces.relief_softness` | `rakingLightSoftness` | 100 % | 0 to 100 %. Side light only. 0 is raking light as it was before |
| `surfaces.relief_distance` | `surfaceDepthDistance` | 22 blocks | 8 to 48. Deep only. It fades out over the last third |
| `surfaces.relief_shadows` | `surfaceDepthShadows` | On | Deep only. As dark as Shadow darkness says |
| `surfaces.relief_edges` | `surfaceDepthEdges` | Off | Deep only. Grooves go on around the edges of blocks, below |
| `surfaces.relief_of.<kind>` | `reliefOfKind` | 100 % | 0 to 200 %. How deep the relief of one kind of material is, below |
| `surfaces.roughness_of.<kind>` | `roughnessOfKind` | 100 % | 0 to 200 %. How rough it is, for Shine on Full |

## Heights

`SurfaceHeights` works out how high each texel stands when resources load, from the block textures in use, so it follows resource packs and nothing made from Minecraft's textures is in the jar. A dark texel isn't taken for a hole just because it is dark. It looks for what the texture is a picture of:

1. **Holes** (transparent texels): plants, grates and windows are flat.
2. **Joints.** A second clearly different colour that makes narrow lines all the way across is mortar. That is what finds the joints of bricks, which are brighter than the shaded sides of the bricks. Otherwise it looks for rows that are darker than what is around them nearly all along, then for columns between two rows. A joint is always whole and straight, whatever single texels in it look like, and of two dark lines side by side only the darker is one. The less a line stands out, the shallower it is.
3. **Shapes.** If neighbouring texels are alike, as in cobblestone or bark, the blurred brightness is the height, in few steps. Single texels that stand alone are removed.
4. **Grain.** If they are not, as in dirt and sand, the texture is flat.

## Materials

How dark a line is drawn says nothing about how deep it is. The gaps of oak boards are 39 % darker than the boards, more than the joints of most bricks, and until 2.0.0-alpha.4.1 that made them the deepest relief of all blocks: a sixteenth of a block, where the holes in cobblestone reached half of that. Now a texture is looked at with its material in mind (`SurfaceKind`, found by `SurfaceMaterial`):

| Kind | Deepest joint | Deepest shape | How it is found |
|---|---|---|---|
| wood | 0.3 | 0.55 | sound of wood, tags of logs and boards |
| stone | 0.8 | 0.85, at least 0.3 | sound of stone |
| ore | 0.6 | 0.85, at least 0.3 | blocks that drop experience, tags of ores |
| brick | 0.8 | 0.85 | "bricks", "tiles" and the like in the name, tag of stone bricks |
| metal | 0.5 | 0.4 | sound of metal |
| soft | 0.45 | 0.5 | wool, sand, gravel, dirt, mud, snow |
| plant | 0.4 | 0.5 | grass, moss, leaves |
| other | 0.6 | 0.55 | everything else |

As parts of the depth that Depth intensity sets. Sounds that no block of the game has are judged by instrument, map colour and the tool that breaks the block. Inside a shape no texel is more than half of the depth below the one next to it, so contrast alone never makes a cliff. Around the gems of an ore the rock has its own shape, as plain rock has. What a resource pack gives as heights, slopes, `relief` or `shape` isn't touched by any of this, nor by the sliders.

Ores are read differently, their gems stick out. Wool, grass, leaves, paths, glazed terracotta and a few others are flat by name, see `SurfaceMaterial`. In packs with a higher resolution, sixteen by sixteen texels are looked at, so the shapes are the same.

## Depth

`relief.glsl` treats a face as columns with flat tops, one per texel. A line of sight goes from column to column, so none is skipped and only those on the way are read: at most ten of a texture with 16 texels, 40 in any. A second line goes from there to each light. What it shows is always a texel's own colour, never a mix of two, and the texture repeats at the edge of its sprite, so nothing is read from its neighbours in the atlas.

It becomes shallower with distance, at a shallow angle, and where a texel is smaller than a pixel, so it is gone before it could shimmer. Small steps get no hard sides: round shapes are made of them, and would be covered in thin dark lines.

## Edges

A face by itself ends in a straight line, whatever its texture shows, and a groove that reaches it stops there: on the next face it seems to begin anew. With Relief around block edges on (`RELIEF_EDGES`), a line of sight that starts close to an edge is followed in three dimensions, through cubes as large as a texel. Solid is what lies below the relief of both faces that meet there. So:

- **A line of sight can leave the block again** through a groove. Nothing is drawn there, and what is behind shows: the outline has notches.
- **It can end on the other face's relief,** which is then drawn with that face's texel. The grooves of both sides meet.

For that the shader has to know two things:

- **What is next to a block** (`ReliefBlocks`): 32 by 32 by 32 blocks around the camera, two bits each, in the uniform block that depth already has. A groove only opens into air or plants. Where another block is, or snow, water or land that isn't loaded, the wall is closed as before. What the camera moves towards is looked up as it comes into reach, and changes of blocks are taken over at once.
  - **Where two blocks only touch at their edges** there is no outline to cut, and a groove would show what lies behind both of them: under a ceiling that starts in front of a wall, that is the room above. So the shader also looks at the block in front of the one beside the edge (`isReliefCorner`), and the edge is closed if that block lies on it. A whole block does. Of slabs, stairs and other blocks with a whole underside only that does (the fourth value of the two bits), so a slab in the upper half leaves the edge below it open. Glass and leaves leave it open too, as it is seen through them.
  - **Not known:** a slab in the upper half or upside down stairs whose top is level with the lower edge of a wall that has nothing below it. That edge stays open.
- **What the next face looks like** (`SpriteEdges`): worked out with the atlas. If all six faces have one texture as the game lays it on plain cubes, it goes on over every edge. If only the four upright sides do, as on logs and on blocks that are turned or mirrored at random, it goes on around those. Otherwise a face only opens where its own grooves reach the edge. A texture that several blocks use counts as in the one that shares most, so the board on top of a bookshelf can have notches from boards that aren't on its sides.

Only pixels close enough to an edge for its grooves to matter do any of this. The shader leaves pixels out, though, so the graphics card can't settle early what is hidden, and that is why it is a switch. In one game at 1920 by 1080 (Radeon RX 9070 XT, with other programs beside it) the main pass took 0.4 ms for a wall of boards without relief, 0.5 ms with Deep and 1.0 ms with the edges as well.

What it can't do: give Side light and Bumps an outline, since they only change the light on a flat face; let a brick stick out of the block, only cut into it; and change shadows, for which blocks stay whole cubes. Stairs, slabs, fences and all other shapes keep their straight edges.

## Form

Seen straight on, no column hides another, and a light from straight ahead casts no shadow, so all of the above is gone there. What is left is the form of the relief (`SurfaceForm`, `reliefForm`): the ground of hollows and the feet of steps are a little darker and free edges a little brighter in any light, and slopes are brighter or darker by where the light comes from. For lamps that is the way to the lamp. The light of the sky and the sun has one fixed direction for it, from above and for floors a little from the south, so that every lighting mode shows the same.

- **Worked out once,** when resources load, from the same heights. It shares the texture that has these, so no pass reads more.
- **It goes with the colour of the texture,** in the terrain's own shader and in every light that is added to it.
- **Stone and others that are drawn with little contrast** have no heights, but faint slopes from what is drawn on them. Textures of one colour, and grain such as dirt and sand, have none.
- **Up to 2.4 times as strong at a shallow angle** as from straight ahead, on top of what the depth itself shows there.
- **Depth intensity** scales it with the depth.

## Where it is drawn

Depth and form are in every pass that shades terrain:

- **LiteLights' terrain shader**, through `hooks/relief.glsl`, with the sun's and moon's shadows of its own.
- **Sodium's terrain shader**, through `SodiumShaderPatch`, where LiteLights doesn't draw terrain.
- **Block light, sky light and subtle light**, which are drawn over terrain and find the same texel by themselves.

Snow, fallen leaves, puddles, water and fog lie on the face of the block. Where snow or leaves cover a texel there is no depth.

Not included: entities, items, far terrain, translucent blocks, and the outline of a block, unless Relief around block edges is on.

### Samplers

The heights are a texture with the layout of the block atlas and four channels of 16 bits. The lower bytes are the height, the column, the row and the size of the sprite, the upper ones the light and the slopes of the form. That is eight bytes for each texel of the atlas, four more than before there was a form. Only with Deep on, terrain reads one more texture and one more uniform block: 15 textures instead of 14 in the fullest variant (smooth light, ray traced bounced light and depth in LiteLights' shader). The light passes read one more as well.

### When a shader doesn't compile

`AmbientTerrain` tries the variant without edges first, then without depth, then none. The log says which effect is missing.

## For resource packs

In `assets/<namespace>/rtx/surface/<block>.json`, besides `roughness` and `relief` (0 switches relief off for the block):

| Entry | Values |
|---|---|
| `shape` | `auto`, `dark_joints`, `light_joints`, `no_joints` (only shapes), `spots` (what has another colour sticks out), `flat` |
| `height` | The id of a texture under `textures/`, brighter being higher, of the same size as the block's |

LabPBR maps beside a block's texture are used where a pack has them:

- `<name>_n.png`: red and green for how the surface leans, alpha for its height. LabPBR's black is a quarter of a block deep and is kept as deep as it says up to a sixteenth. Deeper maps are scaled to that as a whole.
- `<name>_s.png`: red for smoothness. Faux PBR uses it too, whatever Surface relief is set to.

A map of another size than its texture is left out with a warning in the log. Depth needs sprites whose sides are powers of two, up to 256 texels; others stay flat.

## Known limits

- Side light and Bumps by themselves have no form: in Lite only lamps show them, and Side light needs light from the side.
- The model reads pictures. It can be wrong for textures of resource packs that are drawn very differently; `shape` and `height` are there for those.
- Without Relief around block edges, depth ends where two faces meet. The joint along the edge of a brick block meets the next block's face without a corner.
- In packs with a higher resolution a texel is smaller than a pixel sooner, so depth ends closer to the camera.
- Ray traced shadows and shadow maps see blocks as flat, as before.

## Tested

`relief`, `relief-angles`, `relief-walk`, `relief-weather` and `relief-pack` of `ReliefQa`, and `DEEP` and `ALL_DEEP` in `hook`. `materials` compares boards with stone and bricks, `block-edges` looks at outlines, closed walls and what edges cost, and `edge-meet` at edges where two blocks touch, all of `ReliefMaterialsQa`. `qa/relief_sheet.py` puts the pictures of a run side by side. No timings yet.
