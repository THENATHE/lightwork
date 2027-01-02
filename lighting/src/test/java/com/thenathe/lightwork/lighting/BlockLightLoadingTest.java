package com.thenathe.lightwork.lighting;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.thenathe.lightwork.lighting.resources.BlockLightFiles;
import com.thenathe.lightwork.lighting.resources.LegacyBlockLight;
import com.thenathe.lightwork.lighting.render.SubtleLightFalloff;
import com.thenathe.lightwork.lighting.storage.RaytracedLight;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.TreeSet;
import java.util.stream.Collectors;
import java.util.stream.Stream;
import net.minecraft.SharedConstants;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.server.Bootstrap;
import net.minecraft.server.packs.PackLocationInfo;
import net.minecraft.server.packs.PackResources;
import net.minecraft.server.packs.PackType;
import net.minecraft.server.packs.PathPackResources;
import net.minecraft.server.packs.repository.PackSource;
import net.minecraft.server.packs.resources.MultiPackResourceManager;
import net.minecraft.server.packs.resources.ResourceManager;
import net.minecraft.util.ARGB;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import org.joml.Vector3f;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class BlockLightLoadingTest {
    private static final Path RESOURCES = Path.of("src/main/resources");
    private static final Path GLOWING_ORES = Path.of("resource_packs/glowing_ores");

    @TempDir
    Path folder;

    @BeforeAll
    static void loadRegistries() {
        SharedConstants.tryDetectVersion();
        Bootstrap.bootStrap();
    }

    private static Identifier id(String name) {
        return Identifier.withDefaultNamespace(name);
    }

    private static JsonObject json(String text) {
        return JsonParser.parseString(text).getAsJsonObject();
    }

    private Path pack(String name, Map<String, String> files) throws IOException {
        Path root = folder.resolve(name);

        for (var entry : files.entrySet()) {
            Path file = root.resolve("assets/minecraft/rtx/" + entry.getKey() + ".json");
            Files.createDirectories(file.getParent());
            Files.writeString(file, entry.getValue());
        }

        return root;
    }

    /** The topmost pack is the last. */
    private static ResourceManager manager(Path... packs) {
        List<PackResources> resources = Stream.of(packs)
                .<PackResources>map(path -> new PathPackResources(new PackLocationInfo(path.toString(), Component.empty(), PackSource.DEFAULT, Optional.empty()), path))
                .toList();
        return new MultiPackResourceManager(PackType.CLIENT_RESOURCES, resources);
    }

    private static void load(Path... packs) {
        BlockLightInfoLoader.INSTANCE.onResourceManagerReload(manager(packs));
    }

    private static BlockLightType.Raytraced.Info raytraced(Block block) {
        return BlockLightType.Raytraced.registry.get(block.defaultBlockState());
    }

    private static BlockLightType.Subtle.Info subtle(Block block) {
        return BlockLightType.Subtle.registry.get(block.defaultBlockState());
    }

    @Test
    @DisplayName("both formats load")
    void bothFormatsLoad() throws IOException {
        load(pack("both", Map.of(
                "block_light/stone", """
                        {"type": "lightwork:raytraced", "color": [1, 0, 0], "radius": 4}""",
                "block_lights/by_block/dirt", """
                        {"type": "lightwork:raytraced_point", "color": [0, 1, 0], "brightness": 0.5, "radius": 8, "flicker": 0.1}""",
                "block_lights/by_block/gravel", """
                        {"type": "lightwork:subtle", "shape": 1, "offset": [0.5, 0.2, 0.5], "color": [0, 0, 1], "brightness": 2, "flicker": 0.2}"""
        )));

        assertEquals(4f, raytraced(Blocks.STONE).radius());
        assertEquals(8f, raytraced(Blocks.DIRT).radius());
        assertEquals(0.5f, raytraced(Blocks.DIRT).color().y());
        assertEquals(0.1f, raytraced(Blocks.DIRT).flicker());
        assertEquals(0x0000FF, subtle(Blocks.GRAVEL).color() & 0xFFFFFF);
        assertEquals(2f, subtle(Blocks.GRAVEL).gain(), "brighter than a color can be");
        assertSame(SubtleLightFalloff.of(new Vector3f(0.5f, 0.2f, 0.5f), false), subtle(Blocks.GRAVEL).falloff());
        assertEquals(0.2f, subtle(Blocks.GRAVEL).flicker());
    }

    @Test
    @DisplayName("lights of mods and packs that name the types of Vibrancy load")
    void formerTypesLoad() throws IOException {
        load(pack("former", Map.of(
                "block_light/stone", """
                        {"type": "vibrancy:raytraced", "color": [1, 0, 0], "radius": 4}""",
                "block_lights/by_block/dirt", """
                        {"type": "vibrancy:raytraced_point", "color": [0, 1, 0], "brightness": 0.5, "radius": 99}""",
                "block_lights/by_block/gravel", """
                        {"type": "vibrancy:subtle", "shape": 1, "offset": [0.5, 0.2, 0.5], "color": [0, 0, 1], "brightness": 2, "flicker": 7}"""
        )));

        assertEquals(4f, raytraced(Blocks.STONE).radius());
        assertEquals(RaytracedLight.MAX_LIGHT_RADIUS, raytraced(Blocks.DIRT).radius());
        assertEquals(2f, subtle(Blocks.GRAVEL).gain());
        assertEquals(1f, subtle(Blocks.GRAVEL).flicker());
    }

    @Test
    @DisplayName("a light brighter than its color can show lights more of what is around it")
    void brightLightsReachFurther() throws IOException {
        load(pack("bright", Map.of(
                "block_light/stone", """
                        {"type": "lightwork:subtle", "color": [0.8, 0.4, 0]}""",
                "block_light/dirt", """
                        {"type": "lightwork:subtle", "color": [0.8, 0.4, 0], "brightness": 2}"""
        )));

        var plain = subtle(Blocks.STONE);
        var bright = subtle(Blocks.DIRT);
        assertEquals(1f, plain.gain());
        assertEquals(255, ARGB.red(bright.color()));
        assertEquals(255 / 2f, ARGB.green(bright.color()), 1f, "of the same hue");
        assertEquals(2 * 0.8f * plain.strengthAt(west()), bright.strengthAt(west()), 0.01f);
        assertEquals(1f, bright.strengthAt(SubtleLightFalloff.BLOCKS / 2));
    }

    @Test
    @DisplayName("bad files are left out without affecting others")
    void badFilesAreLeftOut() throws IOException {
        load(pack("bad", Map.of(
                "block_light/stone", """
                        {"color": [1, 0, 0]}""",
                "block_light/dirt", "{\"color\": ",
                "block_light/sand", "[]",
                "block_light/clay", """
                        {"type": "lightwork:unknown", "color": [1, 1, 1]}""",
                "block_light/no_such_block", """
                        {"color": [1, 1, 1]}""",
                "block_lights/by_block/gravel", """
                        {"type": "lightwork:raytraced_point", "brightness": 1}""",
                "block_lights/by_block/andesite", "{\"type\": 5",
                "block_lights/by_block/granite", """
                        {"type": [], "color": [1, 1, 1]}""",
                "block_lights/by_block/diorite", """
                        {"type": "lightwork:subtle", "color": [1, 1, 1], "brightness": 1}"""
        )));

        assertNotNull(raytraced(Blocks.STONE));
        assertNotNull(subtle(Blocks.DIORITE));
        assertEquals(Blocks.STONE.getStateDefinition().getPossibleStates().size(), BlockLightType.Raytraced.registry.size());
        assertEquals(Blocks.DIORITE.getStateDefinition().getPossibleStates().size(), BlockLightType.Subtle.registry.size());
    }

    @Test
    @DisplayName("higher packs win whatever their format is")
    void higherPacksWin() throws IOException {
        Path v6 = pack("v6", Map.of(
                "block_light/stone", """
                        {"color": [1, 0, 0], "radius": 4, "offset": [0, 0, 0]}""",
                "block_light/torch", """
                        {"color": [1, 0, 0]}"""
        ));
        Path legacy = pack("legacy", Map.of(
                "block_lights/by_block/stone", """
                        {"type": "lightwork:raytraced_point", "color": [0, 1, 0], "brightness": 1, "radius": 8}""",
                "block_lights/by_block/torch", """
                        {"type": "lightwork:raytraced_point", "enabled": false}"""
        ));

        load(v6, legacy);
        assertEquals(8f, raytraced(Blocks.STONE).radius());
        assertEquals(0.5f, raytraced(Blocks.STONE).offset().x(), "an old file replaces what is below it");
        assertNull(raytraced(Blocks.TORCH));

        load(legacy, v6);
        assertEquals(4f, raytraced(Blocks.STONE).radius());
        assertEquals(1f, raytraced(Blocks.STONE).color().x());
    }

    @Test
    @DisplayName("tags apply to their blocks and lose to a block in the same pack")
    void tagsLoseToBlocks() throws IOException {
        Path lower = pack("lower", Map.of("block_light/red_candle", """
                {"color": [1, 1, 1]}"""));
        Path upper = pack("upper", Map.of(
                "block_lights/by_block_tag/candles", """
                        {"type": "lightwork:subtle", "color": [1, 0, 0], "brightness": 1}""",
                "block_lights/by_block/blue_candle", """
                        {"type": "lightwork:subtle", "color": [0, 0, 1], "brightness": 1}"""
        ));
        var files = BlockLightFiles.read(manager(lower, upper));
        assertTrue(files.usesTags());

        var stacks = files.stacks(tag -> tag.equals(id("candles")) ? List.of(id("red_candle"), id("blue_candle")) : List.of());
        assertEquals(List.of(json("""
                {"type": "lightwork:subtle", "color": [1, 0, 0], "brightness": 1.0}""")), stacks.get(id("red_candle")));
        assertEquals(List.of(json("""
                {"type": "lightwork:subtle", "color": [0, 0, 1], "brightness": 1.0}""")), stacks.get(id("blue_candle")));

        assertEquals(Set.of(id("red_candle"), id("blue_candle")), files.stacks(tag -> List.of()).keySet(), "tags that aren't loaded yet do nothing");
    }

    @Test
    @DisplayName("old values are limited to what the renderer can do")
    void oldValuesAreLimited() {
        var converted = LegacyBlockLight.convert(json("""
                {
                    "type": "lightwork:raytraced_point",
                    "radius": {"default": 40, "entries": [{"matches": {"lit": "true"}, "value": 3}]},
                    "offset": [0.5, 1.5, -1],
                    "brightness": 3
                }"""));

        assertEquals(json("""
                {
                    "type": "lightwork:raytraced",
                    "radius": {"default": 16.0, "entries": [{"matches": {"lit": "true"}, "value": 3.0}]},
                    "offset": [0.5, 1.0, 0.0],
                    "brightness": 3
                }"""), converted);
    }

    @Test
    @DisplayName("everything that comes with the mod loads")
    void everythingThatComesWithTheModLoads() throws IOException {
        load(RESOURCES);
        var missing = names(RESOURCES.resolve("assets/minecraft/rtx/block_light"), "json");

        for (var registry : List.of(BlockLightType.Raytraced.registry, BlockLightType.Subtle.registry)) {
            for (BlockState state : registry.keySet()) {
                missing.remove(BuiltInRegistries.BLOCK.getKey(state.getBlock()).getPath());
            }
        }

        assertEquals(Set.of(), missing);
        assertNotNull(subtle(Blocks.CRYING_OBSIDIAN));
        assertNotNull(subtle(Blocks.AMETHYST_CLUSTER));
        assertNotNull(subtle(Blocks.ENCHANTING_TABLE));

        var candles = BuiltInRegistries.BLOCK.stream().filter(block -> BuiltInRegistries.BLOCK.getKey(block).getPath().endsWith("candle")).toList();
        assertEquals(17, candles.size());

        for (Block candle : candles) {
            var light = BlockLightType.Subtle.registry.get(candle.defaultBlockState().setValue(BlockStateProperties.LIT, true));
            assertNotNull(light, candle.toString());
            assertEquals(0.2f, light.flicker(), candle.toString());
        }
    }

    @Test
    @DisplayName("blocks that give light glow, but for the few left dark on purpose")
    void blocksThatGiveLightGlow() throws IOException {
        load(RESOURCES);
        Set<String> dark = new TreeSet<>();

        for (Block block : BuiltInRegistries.BLOCK) {
            var states = block.getStateDefinition().getPossibleStates();
            boolean givesLight = states.stream().anyMatch(state -> state.getLightEmission() > 0);

            if (givesLight && states.stream().noneMatch(state -> BlockLightType.Raytraced.registry.containsKey(state) || BlockLightType.Subtle.registry.containsKey(state))) {
                dark.add(BuiltInRegistries.BLOCK.getKey(block).getPath());
            }
        }

        // a light block can't be seen, and ice crystals have never had a file
        assertEquals(Set.of("light", "ice_crystal"), dark);
    }

    @Test
    @DisplayName("faint blocks glow by the light they give in the game")
    void faintBlocksGlowByTheirLevel() throws IOException {
        load(RESOURCES);
        // how bright the files are, by light level
        Map<Integer, Float> brightness = Map.of(1, 0.1f, 2, 0.2f, 3, 0.3f, 4, 0.3f);
        Map<String, Integer> levels = Map.of("brown_mushroom", 1, "dragon_egg", 1, "end_portal_frame", 1, "small_amethyst_bud", 1,
                "medium_amethyst_bud", 2, "large_amethyst_bud", 4, "candle_cake", 3, "black_candle_cake", 3);

        levels.forEach((name, level) -> {
            Block block = BuiltInRegistries.BLOCK.getValue(Identifier.withDefaultNamespace(name));
            BlockState state = block.defaultBlockState();
            state = state.hasProperty(BlockStateProperties.LIT) ? state.setValue(BlockStateProperties.LIT, true) : state;
            assertEquals(level, state.getLightEmission(), name);

            int color = BlockLightType.Subtle.registry.get(state).color();
            int strongest = Math.max(ARGB.red(color), Math.max(ARGB.green(color), ARGB.blue(color)));
            assertTrue(strongest <= 255 * brightness.get(level) + 1 && strongest >= 255 * brightness.get(level) * 0.7f, name + " " + strongest);
        });
    }

    @Test
    @DisplayName("nothing glows in a state in which it gives no light")
    void blocksGlowOnlyWhileTheyGiveLight() throws IOException {
        load(RESOURCES);

        for (Block block : List.of(Blocks.TRIAL_SPAWNER, Blocks.VAULT, Blocks.CANDLE_CAKE)) {
            for (BlockState state : block.getStateDefinition().getPossibleStates()) {
                assertEquals(state.getLightEmission() > 0, BlockLightType.Subtle.registry.containsKey(state), state.toString());
            }
        }
    }

    @Test
    @DisplayName("a redstone torch is as bright on a wall as on the floor, and leans to it")
    void redstoneTorchesAreEquallyBright() throws IOException {
        load(RESOURCES);
        var onFloor = subtle(Blocks.REDSTONE_TORCH);
        var onWall = BlockLightType.Subtle.registry.get(Blocks.REDSTONE_WALL_TORCH.defaultBlockState().setValue(BlockStateProperties.HORIZONTAL_FACING, Direction.EAST));
        assertEquals(onFloor.color(), onWall.color());

        // facing east, so the wall is in the west
        assertTrue(onWall.strengthAt(west()) > onWall.strengthAt(east()));
        assertEquals(onFloor.strengthAt(west()), onFloor.strengthAt(east()));
    }

    private static int west() {
        return SubtleLightFalloff.BLOCKS / 2 - 1;
    }

    private static int east() {
        return SubtleLightFalloff.BLOCKS / 2 + 1;
    }

    @Test
    @DisplayName("the glowing ores pack loads on top")
    void theGlowingOresPackLoadsOnTop() throws IOException {
        load(RESOURCES, GLOWING_ORES);

        for (String name : names(GLOWING_ORES.resolve("assets/minecraft/rtx/block_lights/by_block"), "json")) {
            assertNotNull(subtle(BuiltInRegistries.BLOCK.getValue(id(name))), name);
        }
    }

    @Test
    @DisplayName("overlay textures belong to textures of the game")
    void overlayTexturesBelongToTexturesOfTheGame() throws IOException {
        var overlays = Map.of("rtx/material/block", "json", "rtx/transmission/block", "json", "textures/rtx/transmission/block", "png");

        for (var entry : overlays.entrySet()) {
            var unknown = names(RESOURCES.resolve("assets/minecraft/" + entry.getKey()), entry.getValue());
            unknown.removeIf(name -> Blocks.class.getResource("/assets/minecraft/textures/block/" + name + ".png") != null);
            assertEquals(Set.of(), unknown, entry.getKey());
        }
    }

    /** What the files with an extension are called without it. */
    private static Set<String> names(Path directory, String extension) throws IOException {
        String suffix = "." + extension;

        try (var files = Files.list(directory)) {
            return files.map(file -> file.getFileName().toString())
                    .filter(name -> name.endsWith(suffix))
                    .map(name -> name.substring(0, name.length() - suffix.length()))
                    .collect(Collectors.toSet());
        }
    }
}
