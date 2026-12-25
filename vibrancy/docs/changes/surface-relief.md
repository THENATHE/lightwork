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

## Heights

`SurfaceHeights` works out how high each texel stands when resources load, from the block textures in use, so it follows resource packs and nothing made from Minecraft's textures is in the jar. A dark texel isn't taken for a hole just because it is dark. It looks for what the texture is a picture of:

1. **Holes** (transparent texels): plants, grates and windows are flat.
2. **Joints.** A second clearly different colour that makes narrow lines all the way across is mortar. That is what finds the joints of bricks, which are brighter than the shaded sides of the bricks. Otherwise it looks for rows that are darker than what is around them nearly all along, then for columns between two rows. A joint is always whole and straight, whatever single texels in it look like, and of two dark lines side by side only the darker is one. The less a line stands out, the shallower it is.
3. **Shapes.** If neighbouring texels are alike, as in cobblestone or bark, the blurred brightness is the height, in few steps. Single texels that stand alone are removed.
4. **Grain.** If they are not, as in dirt and sand, the texture is flat.

Ores are read differently, their gems stick out. Wool, grass, leaves, paths, glazed terracotta and a few others are flat by name, see `SurfaceMaterial`. In packs with a higher resolution, sixteen by sixteen texels are looked at, so the shapes are the same.

## Depth

`relief.glsl` treats a face as columns with flat tops, one per texel. A line of sight goes from column to column, so none is skipped and only those on the way are read: at most ten of a texture with 16 texels, 40 in any. A second line goes from there to each light. What it shows is always a texel's own colour, never a mix of two, and the texture repeats at the edge of its sprite, so nothing is read from its neighbours in the atlas.

It becomes shallower with distance, at a shallow angle, and where a texel is smaller than a pixel, so it is gone before it could shimmer. Small steps get no hard sides: round shapes are made of them, and would be covered in thin dark lines.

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

Not included: entities, items, far terrain, translucent blocks, and the outline of a block, which stays straight.

### Samplers

The heights are a texture with the layout of the block atlas and four channels of 16 bits. The lower bytes are the height, the column, the row and the size of the sprite, the upper ones the light and the slopes of the form. That is eight bytes for each texel of the atlas, four more than before there was a form. Only with Deep on, terrain reads one more texture and one more uniform block: 15 textures instead of 14 in the fullest variant (smooth light, ray traced bounced light and depth in LiteLights' shader). The light passes read one more as well.

### When a shader doesn't compile

`AmbientTerrain` tries the variant without depth first, then none. The log says which effect is missing.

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
- Where two blocks meet, depth ends at the edge. The joint along the edge of a brick block meets the next block's face without a corner.
- In packs with a higher resolution a texel is smaller than a pixel sooner, so depth ends closer to the camera.
- Ray traced shadows and shadow maps see blocks as flat, as before.

## Tested

`relief`, `relief-angles`, `relief-walk`, `relief-weather` and `relief-pack` of `ReliefQa`, and `DEEP` and `ALL_DEEP` in `hook`. `qa/relief_sheet.py` puts the pictures of a run side by side. No timings yet.
