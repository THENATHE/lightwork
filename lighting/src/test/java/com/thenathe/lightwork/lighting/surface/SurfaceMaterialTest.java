package com.thenathe.lightwork.lighting.surface;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.google.gson.JsonParser;
import com.thenathe.lightwork.lighting.SurfaceKind;
import com.thenathe.lightwork.lighting.surface.SurfaceHeights.Shape;
import java.util.List;
import java.util.Map;
import net.minecraft.SharedConstants;
import net.minecraft.server.Bootstrap;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

class SurfaceMaterialTest {
    @BeforeAll
    static void bootStrap() {
        SharedConstants.tryDetectVersion();
        Bootstrap.bootStrap();
    }

    private static float roughness(String block, String sound) {
        return SurfaceMaterial.of(block, sound).roughness();
    }

    private static SurfaceFiles.Change parse(String text) {
        return SurfaceFiles.parse(JsonParser.parseString(text).getAsJsonObject());
    }

    @Test
    @DisplayName("smooth blocks are smoother than rough ones")
    void smoothBlocksAreSmootherThanRoughOnes() {
        List<Float> fromSmoothToRough = List.of(
                roughness("glass", "glass"),
                roughness("iron_block", "iron"),
                roughness("deepslate_tiles", "deepslate_tiles"),
                roughness("stone", "stone"),
                roughness("dirt", "gravel"),
                roughness("white_wool", "wool")
        );

        assertEquals(fromSmoothToRough.stream().sorted().toList(), fromSmoothToRough);
    }

    @Test
    @DisplayName("names tell apart blocks that sound like stone")
    void namesTellApartBlocksThatSoundLikeStone() {
        assertTrue(roughness("polished_andesite", "stone") < roughness("andesite", "stone"));
        assertTrue(roughness("white_glazed_terracotta", "stone") < roughness("white_terracotta", "stone"));
        assertTrue(roughness("white_concrete", "stone") < roughness("white_concrete_powder", "sand"));
    }

    @Test
    @DisplayName("polishing never makes a block rougher")
    void polishingNeverMakesBlockRougher() {
        assertEquals(roughness("polished_deepslate", "polished_deepslate"), roughness("deepslate", "polished_deepslate"));
    }

    @Test
    @DisplayName("unknown blocks have a surface too")
    void unknownBlocksHaveSurface() {
        SurfaceMaterial material = SurfaceMaterial.of("something", "a_mods_own_sound");
        assertEquals(material, SurfaceMaterial.of("something", null));
        assertTrue(material.roughness() >= 0.5F && material.roughness() <= 1.0F);
    }

    @Test
    @DisplayName("a file changes only what it names")
    void fileChangesOnlyWhatItNames() {
        var material = new SurfaceMaterial(0.5F, 1.0F, SurfaceKind.GIVEN);
        assertEquals(new SurfaceMaterial(0.2F, 1.0F, SurfaceKind.GIVEN), parse("{\"roughness\": 0.2}").apply(material));
        assertEquals(new SurfaceMaterial(0.5F, -1.0F, SurfaceKind.GIVEN), parse("{\"relief\": -1}").apply(material));
        assertNull(parse("{}").roughness());
    }

    @Test
    @DisplayName("values out of range are limited")
    void valuesOutOfRangeAreLimited() {
        assertEquals(new SurfaceFiles.Change(1.0F, -2.0F, null, null), parse("{\"roughness\": 7, \"relief\": -9}"));
        assertThrows(Exception.class, () -> parse("{\"roughness\": \"shiny\"}"));
    }

    @Test
    @DisplayName("names say what to look for in a texture, and files can say something else")
    void shapes() {
        assertEquals(Shape.SPOTS, SurfaceMaterial.of("deepslate_diamond_ore", "deepslate").shape());
        assertEquals(Shape.FLAT, SurfaceMaterial.of("grass_block", "grass").shape());
        assertEquals(Shape.FLAT, SurfaceMaterial.of("bookshelf", "wood").shape());
        assertEquals(Shape.AUTO, SurfaceMaterial.of("bricks", "stone").shape());
        assertEquals(Shape.AUTO, SurfaceMaterial.of("bedrock", "stone").shape());

        SurfaceFiles.Change change = parse("{\"shape\": \"light_joints\", \"height\": \"some_pack:heights/bricks\"}");
        assertEquals(Shape.LIGHT_JOINTS, change.apply(SurfaceMaterial.of("bricks", "stone")).shape());
        assertEquals("some_pack:heights/bricks", change.heights().toString());
        assertThrows(IllegalArgumentException.class, () -> parse("{\"shape\": \"round\"}"));
    }

    @Test
    @DisplayName("the game's blocks are of the kinds a player would look for them in")
    void kindsOfBlocks() {
        Map<SurfaceKind, List<Block>> expected = Map.of(
                SurfaceKind.WOOD, List.of(Blocks.OAK_PLANKS, Blocks.DARK_OAK_PLANKS, Blocks.BAMBOO_PLANKS, Blocks.CRIMSON_PLANKS, Blocks.OAK_LOG, Blocks.BARREL),
                SurfaceKind.STONE, List.of(Blocks.STONE, Blocks.COBBLESTONE, Blocks.DEEPSLATE, Blocks.GRANITE, Blocks.POLISHED_ANDESITE, Blocks.NETHERRACK),
                SurfaceKind.ORE, List.of(Blocks.COAL_ORE, Blocks.DEEPSLATE_DIAMOND_ORE, Blocks.REDSTONE_ORE, Blocks.NETHER_QUARTZ_ORE),
                SurfaceKind.BRICK, List.of(Blocks.BRICKS, Blocks.STONE_BRICKS, Blocks.DEEPSLATE_TILES, Blocks.NETHER_BRICKS, Blocks.PRISMARINE_BRICKS),
                SurfaceKind.METAL, List.of(Blocks.IRON_BLOCK, Blocks.GOLD_BLOCK),
                SurfaceKind.SOFT, List.of(Blocks.SAND, Blocks.GRAVEL, Blocks.DIRT, Blocks.SNOW_BLOCK),
                SurfaceKind.PLANT, List.of(Blocks.GRASS_BLOCK, Blocks.OAK_LEAVES, Blocks.MOSS_BLOCK),
                SurfaceKind.OTHER, List.of(Blocks.GLASS, Blocks.ICE)
        );

        expected.forEach((kind, blocks) -> blocks.forEach(block -> assertEquals(kind, SurfaceMaterial.of(block).kind(), block.toString())));
    }

    @Test
    @DisplayName("a mod's block with sounds of its own goes by what else the game knows of it")
    void kindsOfUnknownBlocks() {
        assertEquals(SurfaceKind.WOOD, unknown(SurfaceKind.WOOD).kind());
        assertEquals(SurfaceMaterial.of("oak_planks", "wood"), unknown(SurfaceKind.WOOD));
        assertEquals(SurfaceKind.METAL, unknown(SurfaceKind.METAL).kind());
        assertTrue(unknown(SurfaceKind.METAL).roughness() < unknown(SurfaceKind.STONE).roughness());
        assertEquals(SurfaceKind.OTHER, SurfaceMaterial.of("something", "a_mods_own_sound").kind());
    }

    private static SurfaceMaterial unknown(SurfaceKind kind) {
        return SurfaceMaterial.of("something", "a_mods_own_sound", new SurfaceMaterial.Clues() {
            @Override
            public boolean is(net.minecraft.tags.TagKey<Block> tag) {
                return false;
            }

            @Override
            public SurfaceKind kind() {
                return kind;
            }
        });
    }

    @Test
    @DisplayName("what a pack says about the relief of a block isn't changed by its kind or a slider")
    void packsHaveTheLastWord() {
        SurfaceMaterial wood = SurfaceMaterial.of("oak_planks", "wood").adjusted(0.5F, 0.5F);
        SurfaceMaterial given = parse("{\"relief\": 0.7}").apply(wood);
        assertEquals(SurfaceKind.GIVEN, given.kind());
        assertEquals(1.0F, given.strength());
        assertEquals(0.4F, parse("{\"roughness\": 0.4}").apply(wood).roughness());
        assertEquals(SurfaceKind.WOOD, parse("{\"roughness\": 0.4}").apply(wood).kind());
    }
}
