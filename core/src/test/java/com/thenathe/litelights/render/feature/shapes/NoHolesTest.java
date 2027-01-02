package com.thenathe.litelights.render.feature.shapes;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;

import com.mojang.blaze3d.platform.NativeImage;
import java.io.IOException;
import java.io.InputStream;
import java.io.UncheckedIOException;
import java.util.ArrayList;
import java.util.EnumMap;
import java.util.EnumSet;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Random;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.model.geom.builders.UVPair;
import net.minecraft.client.renderer.block.dispatch.BlockStateModelPart;
import net.minecraft.client.renderer.chunk.ChunkSectionLayer;
import net.minecraft.client.renderer.texture.SpriteContents;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import net.minecraft.client.resources.metadata.animation.FrameSize;
import net.minecraft.client.resources.model.geometry.BakedQuad;
import net.minecraft.client.resources.model.sprite.Material;
import net.minecraft.core.Direction;
import net.minecraft.resources.Identifier;
import org.joml.Vector3f;
import org.joml.Vector3fc;
import org.jspecify.annotations.Nullable;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.EnumSource;
import org.junit.jupiter.params.provider.ValueSource;
import org.junit.jupiter.api.Test;

/**
 * Nobody can look into any of the shapes, wherever they stand: each with the game's own pictures, alone and beside blocks of the
 * same kind.
 */
class NoHolesTest {
    private static final int LOOKS = 8_000;
    private static final float PIXEL = 1.0F / 16.0F;
    /** Texture coordinates are taken to be off by this, in texels, drawn in towards the middle of the picture. */
    private static final float DRAWN_IN = 1.0F / 64.0F;
    /** Walls stand under what is drawn by less than this, in texels, and cross each other by not much more where texels touch with a corner. */
    private static final float LIP = 0.04F;

    private static final Map<String, TextureAtlasSprite> SPRITES = new HashMap<>();
    private static final Map<TextureAtlasSprite, TexelMask> MASKS = new HashMap<>();

    // --- Flat blocks --------------------------------------------------------------------------------

    @ParameterizedTest
    @ValueSource(strings = {"ladder", "vine", "glow_lichen", "sculk_vein", "resin_clump", "lily_pad", "rail", "rail_corner", "powered_rail", "powered_rail_on",
        "detector_rail", "detector_rail_on", "activator_rail", "activator_rail_on"})
    void sheetsAgainstABlock(String picture) {
        float thickness = picture.contains("rail") || picture.equals("vine") || picture.equals("lily_pad") ? PIXEL : picture.equals("ladder") ? 2 * PIXEL : 0.75F * PIXEL;
        float away = picture.contains("rail") ? PIXEL : 0.8F * PIXEL;
        for (Direction side : Direction.values()) {
            checkAloneAndTogether(picture + " on the " + side + " side", thickness, sheet(sprite(picture), side, away), side);
        }
    }

    @ParameterizedTest
    @ValueSource(strings = {"rail", "powered_rail", "powered_rail_on", "detector_rail", "detector_rail_on", "activator_rail", "activator_rail_on"})
    void railsUphill(String picture) {
        for (boolean isUpToTheNorth : new boolean[] {false, true}) {
            float north = isUpToTheNorth ? 17 * PIXEL : PIXEL;
            float south = isUpToTheNorth ? PIXEL : 17 * PIXEL;
            List<BakedQuad> quads = bothSides(sprite(picture), new Vector3f(0, north, 0), new Vector3f(1, 0, 0), new Vector3f(0, south - north, 1), 0, 16);
            checkAloneAndTogether(picture + " uphill", PIXEL, quads, null);
        }
    }

    @ParameterizedTest
    @ValueSource(strings = {"sugar_cane", "amethyst_cluster", "large_amethyst_bud", "medium_amethyst_bud", "small_amethyst_bud",
        "pointed_dripstone_down_base", "pointed_dripstone_down_frustum", "pointed_dripstone_down_middle", "pointed_dripstone_down_tip", "pointed_dripstone_down_tip_merge",
        "pointed_dripstone_up_base", "pointed_dripstone_up_frustum", "pointed_dripstone_up_middle", "pointed_dripstone_up_tip", "pointed_dripstone_up_tip_merge",
        "sulfur_spike_down_base", "sulfur_spike_down_frustum", "sulfur_spike_down_middle", "sulfur_spike_down_tip", "sulfur_spike_down_tip_merge",
        "sulfur_spike_up_base", "sulfur_spike_up_frustum", "sulfur_spike_up_middle", "sulfur_spike_up_tip", "sulfur_spike_up_tip_merge",
        "icicle_base", "icicle_frustum", "icicle_middle", "icicle_tip", "icicle_tip_merge"})
    void crosses(String picture) {
        float from = 0.8F * PIXEL;
        float size = 14.4F * PIXEL;
        List<BakedQuad> quads = new ArrayList<>(sameFromBothSides(bothSides(sprite(picture), new Vector3f(from, 1, from), new Vector3f(size, 0, size), new Vector3f(0, -1, 0), 0, 16)));
        quads.addAll(sameFromBothSides(bothSides(sprite(picture), new Vector3f(from, 1, from + size), new Vector3f(size, 0, -size), new Vector3f(0, -1, 0), 0, 16)));
        checkAloneAndTogether(picture, 2 * PIXEL, quads, null);
    }

    @ParameterizedTest
    @ValueSource(strings = {"iron_chain", "copper_chain", "exposed_copper_chain", "weathered_copper_chain", "oxidized_copper_chain"})
    void chains(String picture) {
        float half = 1.5F * PIXEL * (float) Math.sqrt(0.5);
        List<BakedQuad> quads = new ArrayList<>(bothSides(sprite(picture), new Vector3f(0.5F - half, 1, 0.5F - half), new Vector3f(2 * half, 0, 2 * half), new Vector3f(0, -1, 0), 0, 3));
        quads.addAll(bothSides(sprite(picture), new Vector3f(0.5F - half, 1, 0.5F + half), new Vector3f(2 * half, 0, -2 * half), new Vector3f(0, -1, 0), 3, 6));
        checkAloneAndTogether(picture, PIXEL, quads, null);
    }

    /**
     * Of the same kind on each side, one after the other. The back of what lies on a block, on the side {@code lyingOn}, is taken to
     * be drawn exactly: only through glass is it seen.
     */
    private static void checkAloneAndTogether(String name, float fullThickness, List<BakedQuad> flat, @Nullable Direction lyingOn) {
        for (float share : new float[] {0.5F, 1.0F, 2.0F}) {
            ThickPart part = ThickPart.of(new FlatPart(flat), fullThickness * share, quad -> MASKS.get(quad.materialInfo().sprite()));
            assertNotNull(part, name + " stays flat");
            SightLines alone = new SightLines();
            add(alone, part, new Vector3f(), lyingOn);
            check(name + " alone at " + share, alone);
            for (Direction side : new Direction[] {Direction.UP, Direction.EAST, Direction.SOUTH}) {
                SightLines two = new SightLines();
                add(two, part.joinedTo(direction -> direction == side), new Vector3f(), lyingOn);
                add(two, part.joinedTo(direction -> direction == side.getOpposite()), side.getUnitVec3f(), lyingOn);
                check(name + " and another to the " + side + " at " + share, two);
            }
        }
    }

    private static List<BakedQuad> sheet(TextureAtlasSprite sprite, Direction side, float away) {
        Vector3f out = new Vector3f(side.getUnitVec3f());
        Vector3f across = new Vector3f(side.getAxis() == Direction.Axis.X ? new Vector3f(0, 0, 1) : new Vector3f(1, 0, 0));
        Vector3f down = side.getAxis() == Direction.Axis.Y ? new Vector3f(0, 0, 1) : new Vector3f(0, -1, 0);
        Vector3f start = new Vector3f(0.5F).fma(0.5F - away, out).fma(-0.5F, across).fma(-0.5F, down);
        return bothSides(sprite, start, across, down, 0, 16);
    }

    private static List<BakedQuad> bothSides(TextureAtlasSprite sprite, Vector3f start, Vector3f across, Vector3f down, int fromU, int toU) {
        Vector3f[] places = {start, new Vector3f(start).add(down), new Vector3f(start).add(down).add(across), new Vector3f(start).add(across)};
        float u0 = sprite.getU(fromU / 16.0F);
        float u1 = sprite.getU(toU / 16.0F);
        long[] uvs = {UVPair.pack(u0, sprite.getV0()), UVPair.pack(u0, sprite.getV1()), UVPair.pack(u1, sprite.getV1()), UVPair.pack(u1, sprite.getV0())};
        Vector3f normal = new Vector3f(down).cross(across).normalize();
        Direction facing = Direction.getApproximateNearest(normal.x, normal.y, normal.z);
        BakedQuad.MaterialInfo material = material(sprite);
        return List.of(new BakedQuad(places[0], places[1], places[2], places[3], uvs[0], uvs[1], uvs[2], uvs[3], facing, material),
            new BakedQuad(places[3], places[2], places[1], places[0], uvs[3], uvs[2], uvs[1], uvs[0], facing.getOpposite(), material));
    }

    /** The game's crosses have the picture the same way round on their back, so that what is on the left in front is on the right behind. */
    private static List<BakedQuad> sameFromBothSides(List<BakedQuad> sheet) {
        BakedQuad back = sheet.get(1);
        return List.of(sheet.get(0), new BakedQuad(back.position0(), back.position1(), back.position2(), back.position3(),
            back.packedUV3(), back.packedUV2(), back.packedUV1(), back.packedUV0(), back.direction(), back.materialInfo()));
    }

    // --- What grows out of blocks -------------------------------------------------------------------

    @ParameterizedTest
    @EnumSource(value = Growth.class, mode = EnumSource.Mode.EXCLUDE, names = "COBWEB")
    void growths(Growth growth) {
        String[] pictures = switch (growth) {
            case CACTUS_ARM -> new String[] {"cactus_side", "cactus_top", "cactus_bottom"};
            case FUNGUS -> new String[] {"brown_mushroom_block", "brown_mushroom_block", "mushroom_block_inside"};
            case PEBBLES -> new String[] {"cobblestone", "cobblestone", "cobblestone"};
            case ICICLES -> new String[] {"packed_ice", "packed_ice", "packed_ice"};
            case BARNACLES -> new String[] {"dead_tube_coral_block", "dead_tube_coral_block", "dead_tube_coral_block"};
            case SEA_STAR -> new String[] {"fire_coral_block", "fire_coral_block", "fire_coral_block"};
            default -> new String[] {"oak_log", "oak_log_top", "oak_log_top"};
        };
        Map<Direction, BakedQuad.MaterialInfo> materials = new EnumMap<>(Direction.class);
        for (Direction face : Direction.values()) {
            materials.put(face, material(sprite(pictures[face == Direction.UP ? 1 : face == Direction.DOWN ? 2 : 0])));
        }
        List<Direction> sides = switch (growth.place()) {
            case BESIDE -> growth == Growth.SEA_STAR ? List.of(Direction.UP, Direction.NORTH, Direction.EAST, Direction.SOUTH, Direction.WEST) : Growth.sides();
            case ON_TOP -> List.of(Direction.UP);
            case BELOW -> List.of(Direction.DOWN);
        };
        for (Direction side : sides) {
            for (Direction turn : side.getAxis() == Direction.Axis.Y ? Growth.sides() : List.of(side)) {
                for (int variant = 0; variant < Growth.VARIANTS; variant++) {
                    GrowthRules.Placed placed = new GrowthRules.Placed(growth, side, turn, variant, null);
                    String name = growth + " " + variant + " to the " + side + " turned " + turn;
                    SightLines onBlock = new SightLines();
                    GrowthQuads.boxes(placed, materials, false).forEach(quad -> add(onBlock, quad, new Vector3f()));
                    // the thorns of a cactus stand out from it by a pixel
                    float inset = growth == Growth.CACTUS_ARM ? PIXEL : 0.0F;
                    onBlock.addBox(new Vector3f(inset, 0, inset), new Vector3f(1 - inset, 1, 1 - inset));
                    if (growth == Growth.ROOT) {
                        onBlock.addBox(new Vector3f(-1, -1, -1), new Vector3f(2, 0, 2));
                    }
                    check(name, onBlock);
                    if (growth == Growth.ICICLES) {
                        SightLines underLeaves = new SightLines();
                        GrowthQuads.boxes(placed, materials, true).forEach(quad -> add(underLeaves, quad, new Vector3f()));
                        check(name + " under leaves", underLeaves);
                    }
                }
            }
        }
    }

    // --- The mace's handle --------------------------------------------------------------------------

    @Test
    void theHandleOfTheMace() {
        TextureAtlasSprite sprite = sprite("item", "mace");
        MaceParts parts = MaceParts.of(MASKS.get(sprite));
        assertNotNull(parts);
        List<BakedQuad> picture = bothSides(sprite, new Vector3f(0, 1, 8.5F * PIXEL), new Vector3f(1, 0, 0), new Vector3f(0, -1, 0), 0, 16);
        List<BakedQuad> handle = MaceModel.handle(picture.get(0), new BakedQuadMoved(picture.get(1), -PIXEL).quad(), parts);
        assertNotNull(handle);
        SightLines lines = new SightLines();
        handle.forEach(quad -> add(lines, quad, parts.handle(), new Vector3f(), DRAWN_IN));
        check("mace", lines);
    }

    private record BakedQuadMoved(BakedQuad from, float south) {
        BakedQuad quad() {
            return SheetQuads.moved(from, new Vector3f(0, 0, south));
        }
    }

    // --- Worn layers --------------------------------------------------------------------------------

    @ParameterizedTest
    @CsvSource({
        "equipment/humanoid/chainmail, 32, 1", "equipment/humanoid/iron, 32, 1", "equipment/humanoid/gold, 32, 1", "equipment/humanoid/diamond, 32, 1",
        "equipment/humanoid/netherite, 32, 1", "equipment/humanoid/copper, 32, 1", "equipment/humanoid/leather, 32, 1", "equipment/humanoid/turtle_scute, 32, 1",
        "equipment/humanoid_leggings/chainmail, 32, 0.5", "equipment/humanoid_leggings/iron, 32, 0.5", "equipment/humanoid_leggings/leather, 32, 0.5",
        "equipment/humanoid_leggings/diamond, 32, 0.5", "equipment/humanoid_leggings/netherite, 32, 0.5", "equipment/humanoid_leggings/gold, 32, 0.5",
    })
    void armour(String texture, int height, float grow) {
        TexelMask mask = mask("entity/" + texture);
        layer(texture + " head", mask, height, grow, 0, 0, 8, 8, 8);
        layer(texture + " body", mask, height, grow, 16, 16, 8, 12, 4);
        layer(texture + " arm", mask, height, grow, 40, 16, 4, 12, 4);
        layer(texture + " leg", mask, height, grow, 0, 16, 4, 12, 4);
    }

    @ParameterizedTest
    @ValueSource(strings = {"wide/steve", "wide/alex", "wide/ari", "wide/efe", "wide/kai", "wide/makena", "wide/noor", "wide/sunny", "wide/zuri"})
    void skins(String texture) {
        TexelMask mask = mask("entity/player/" + texture);
        layer(texture + " hat", mask, 64, 0.5F, 32, 0, 8, 8, 8);
        layer(texture + " jacket", mask, 64, 0.25F, 16, 32, 8, 12, 4);
        layer(texture + " right sleeve", mask, 64, 0.25F, 40, 32, 4, 12, 4);
        layer(texture + " left sleeve", mask, 64, 0.25F, 48, 48, 4, 12, 4);
        layer(texture + " right leg", mask, 64, 0.25F, 0, 32, 4, 12, 4);
        layer(texture + " left leg", mask, 64, 0.25F, 0, 48, 4, 12, 4);
    }

    @Test
    void anyLayer() {
        Random random = new Random(4);
        for (int number = 0; number < 40; number++) {
            String[] rows = new String[32];
            int share = 1 + random.nextInt(9);
            for (int row = 0; row < rows.length; row++) {
                StringBuilder texels = new StringBuilder();
                for (int column = 0; column < 64; column++) {
                    texels.append(random.nextInt(10) < share ? '#' : '.');
                }
                rows[row] = texels.toString();
            }
            layer("random layer " + number, TexelMaskTest.of(rows), 32, 0.25F + random.nextInt(4) * 0.25F, 0, 0, 1 + random.nextInt(8), 1 + random.nextInt(8), 1 + random.nextInt(8));
        }
    }

    private static void layer(String name, TexelMask mask, int height, float grow, int u, int v, int width, int tall, int deep) {
        for (boolean isMirrored : new boolean[] {false, true}) {
            ModelPart.Cube cube = new ModelPart.Cube(u, v, 0, 0, 0, width, tall, deep, grow, grow, grow, isMirrored, 64, height, EnumSet.allOf(Direction.class));
            LayerMesh mesh = LayerMesh.of(cube, mask, 0.5F);
            if (mesh == null) {
                continue;
            }
            SightLines lines = new SightLines();
            float[] corners = mesh.corners();
            for (int quad = 0; quad < mesh.quads(); quad++) {
                Vector3f[] places = new Vector3f[4];
                float[] us = new float[4];
                float[] vs = new float[4];
                for (int corner = 0; corner < 4; corner++) {
                    int at = (quad * 4 + corner) * 8;
                    places[corner] = new Vector3f(corners[at], corners[at + 1], corners[at + 2]);
                    us[corner] = corners[at + 3];
                    vs[corner] = corners[at + 4];
                }
                lines.add(places, us, vs, (across, down) -> isDrawn(mask, across, down));
            }
            lines.addBox(new Vector3f(), new Vector3f(width, tall, deep).mul(PIXEL));
            check(name + (isMirrored ? " mirrored" : ""), lines);
        }
    }

    // --- Looking ------------------------------------------------------------------------------------

    private static void check(String name, SightLines lines) {
        StringBuilder example = new StringBuilder();
        int holes = lines.holes(LOOKS, example);
        assertEquals(0, holes, () -> name + ": " + holes + " of " + LOOKS + " looks go in, the first " + example);
    }

    private static void add(SightLines lines, BlockStateModelPart part, Vector3fc offset, @Nullable Direction lyingOn) {
        List<BakedQuad> quads = new ArrayList<>(part.getQuads(null));
        for (Direction side : Direction.values()) {
            quads.addAll(part.getQuads(side));
        }
        for (BakedQuad quad : quads) {
            boolean isAgainstBlock = lyingOn != null && SheetQuads.normalOf(quad).dot(new Vector3f(lyingOn.getUnitVec3f())) > 0.99F;
            add(lines, quad, MASKS.get(quad.materialInfo().sprite()), offset, isAgainstBlock ? 0.0F : DRAWN_IN);
        }
    }

    private static void add(SightLines lines, BakedQuad quad, Vector3fc offset) {
        add(lines, quad, MASKS.get(quad.materialInfo().sprite()), offset, DRAWN_IN);
    }

    private static void add(SightLines lines, BakedQuad quad, TexelMask mask, Vector3fc offset, float drawnIn) {
        TextureAtlasSprite sprite = quad.materialInfo().sprite();
        Vector3f[] places = new Vector3f[4];
        float[] us = new float[4];
        float[] vs = new float[4];
        for (int corner = 0; corner < 4; corner++) {
            places[corner] = new Vector3f(quad.position(corner)).add(offset);
            us[corner] = (UVPair.unpackU(quad.packedUV(corner)) - sprite.getU0()) / (sprite.getU1() - sprite.getU0());
            vs[corner] = (UVPair.unpackV(quad.packedUV(corner)) - sprite.getV0()) / (sprite.getV1() - sprite.getV0());
        }
        drawIn(us, drawnIn / mask.width());
        drawIn(vs, drawnIn / mask.height());
        lines.add(places, us, vs, (across, down) -> isDrawn(mask, across, down), LIP / Math.max(mask.width(), mask.height()), LIP * 1.5F * PIXEL);
    }

    private static void drawIn(float[] coordinates, float distance) {
        float middle = (coordinates[0] + coordinates[1] + coordinates[2] + coordinates[3]) / 4.0F;
        for (int corner = 0; corner < coordinates.length; corner++) {
            coordinates[corner] += Math.signum(middle - coordinates[corner]) * distance;
        }
    }

    private static boolean isDrawn(TexelMask mask, float u, float v) {
        return mask.isDrawn(Math.clamp((int) (u * mask.width()), 0, mask.width() - 1), Math.clamp((int) (v * mask.height()), 0, mask.height() - 1));
    }

    // --- The game's pictures ------------------------------------------------------------------------

    private static BakedQuad.MaterialInfo material(TextureAtlasSprite sprite) {
        return new BakedQuad.MaterialInfo(sprite, ChunkSectionLayer.CUTOUT, null, null, null, -1, null, 0);
    }

    private static TextureAtlasSprite sprite(String name) {
        return sprite("block", name);
    }

    private static TextureAtlasSprite sprite(String folder, String name) {
        return SPRITES.computeIfAbsent(folder + "/" + name, path -> {
            NativeImage image = read(path);
            SpriteContents contents = new SpriteContents(Identifier.withDefaultNamespace(path), new FrameSize(16, 16), image);
            TextureAtlasSprite sprite = new TextureAtlasSprite(Identifier.withDefaultNamespace("test"), contents, 1024, 1024, 64, 128, 0) {
            };
            MASKS.put(sprite, TexelMask.of(image.getPixels(), image.getWidth(), 16, 16));
            return sprite;
        });
    }

    private static TexelMask mask(String texture) {
        try (NativeImage image = read(texture)) {
            return TexelMask.of(image.getPixels(), image.getWidth(), image.getWidth(), image.getHeight());
        }
    }

    private static NativeImage read(String texture) {
        try (InputStream stream = NoHolesTest.class.getResourceAsStream("/assets/minecraft/textures/" + texture + ".png")) {
            if (stream == null) {
                throw new IllegalArgumentException("the game has no texture " + texture);
            }
            return NativeImage.read(stream);
        } catch (IOException unreadable) {
            throw new UncheckedIOException(unreadable);
        }
    }

    private record FlatPart(List<BakedQuad> flat) implements BlockStateModelPart {
        @Override
        public List<BakedQuad> getQuads(@Nullable Direction direction) {
            return direction == null ? flat : List.of();
        }

        @Override
        public boolean useAmbientOcclusion() {
            return false;
        }

        @Override
        public Material.Baked particleMaterial() {
            return null;
        }

        @Override
        public int materialFlags() {
            return 0;
        }
    }
}
