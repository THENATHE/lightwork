package com.thenathe.vibrancyvulkanized.overlay;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.HashMap;
import java.util.Map;
import java.util.stream.IntStream;
import javax.imageio.ImageIO;
import net.minecraft.resources.Identifier;
import net.minecraft.world.level.block.Blocks;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

class GeneratedOverlaysTest {
    private static final Path RESOURCES = Path.of("src/main/resources/assets/minecraft");
    private static final int BLACK = 0xFF000000;

    private static JsonObject json(String text) {
        return JsonParser.parseString(text).getAsJsonObject();
    }

    private static OverlayRule rule(String text) {
        return OverlayRule.parse(json(text));
    }

    /** A row of texels as a texture of its own. */
    private static int[] material(String rule, int... texture) {
        return OverlayPainter.paint(texture, texture.length, texture.length, 1, rule(rule), false);
    }

    private static int[] transmission(String rule, int... texture) {
        return OverlayPainter.paint(texture, texture.length, texture.length, 1, rule(rule), true);
    }

    private static int shine(int value) {
        return BLACK | value << 16;
    }

    private static int glow(int value) {
        return BLACK | value << 8;
    }

    @Test
    @DisplayName("a curve goes from the darkest to the brightest texel")
    void aCurveGoesFromTheDarkestToTheBrightestTexel() {
        assertArrayEquals(
                new int[] {shine(10), shine(60), shine(110), shine(155), shine(200)},
                material("{'layers': [{'shine': [10, 110, 200]}]}", 0xFF202020, 0xFF303030, 0xFF404040, 0xFF505050, 0xFF606060)
        );
    }

    @Test
    @DisplayName("a pack's shine replaces the rule's in every frame, but not its glow or its holes")
    void aPacksShineReplacesTheRules() {
        int[] image = {shine(10) | 40 << 8, 0, shine(20), shine(30)};
        OverlayPainter.shine(image, new int[] {200, 90});
        assertArrayEquals(new int[] {shine(200) | 40 << 8, 0, shine(200), shine(90)}, image);
    }

    @Test
    @DisplayName("a texture that is only brighter or darker gets the same material")
    void aTextureThatIsOnlyBrighterOrDarkerGetsTheSameMaterial() {
        String rule = "{'layers': [{'shine': [10, 110, 200]}]}";
        assertArrayEquals(material(rule, 0xFF101010, 0xFF202020, 0xFF303030), material(rule, 0xFF808080, 0xFFA0A0A0, 0xFFC0C0C0));
    }

    @Test
    @DisplayName("colours are told apart by hue and saturation")
    void coloursAreToldApart() {
        String rule = """
                {"layers": [
                    {"where": {"saturation": [0.5, 1]}, "shine": 90},
                    {"where": {"saturation": [0.5, 1], "hue": [200, 280]}, "shine": 200, "glow": 40}
                ]}
                """;
        assertArrayEquals(new int[] {BLACK, shine(90), BLACK | 200 << 16 | 40 << 8, shine(90)},
                material(rule, 0xFF808080, 0xFFFF0000, 0xFF0000FF, 0xFFFFFF00));
    }

    @Test
    @DisplayName("ranges don't include their end, except for the largest value there is")
    void rangesDoNotIncludeTheirEnd() {
        String rule = "{'layers': [{'where': {'brightness': [0, 0.5]}, 'glow': 1}, {'where': {'brightness': [0.5, 1]}, 'glow': 2}]}";
        assertArrayEquals(new int[] {glow(1), glow(2), glow(2)}, material(rule, 0xFF000000, 0xFF646464, 0xFFC8C8C8));
    }

    @Test
    @DisplayName("holes stay holes unless the rule covers them, whatever colour is under them")
    void holesStayHoles() {
        assertArrayEquals(new int[] {0, shine(50), shine(80)}, material("{'layers': [{'shine': [50, 80]}]}", 0x00FFFFFF, 0xFF101010, 0xFF404040));
        assertArrayEquals(new int[] {shine(50), shine(50), shine(80)}, material("{'holes': true, 'layers': [{'shine': [50, 80]}]}", 0x00FFFFFF, 0xFF101010, 0xFF404040));
    }

    @Test
    @DisplayName("a mask fits every resolution and is repeated for every frame")
    void aMaskFitsEveryResolution() {
        OverlayRule rule = rule("{'layers': [{'shine': 1}, {'where': {'mask': ['#.', '..']}, 'shine': 9}]}");
        int[] texture = IntStream.generate(() -> 0xFF808080).limit(4 * 8).toArray();
        int[] painted = OverlayPainter.paint(texture, 4, 4, 4, rule, false);

        for (int index = 0; index < painted.length; index++) {
            boolean isCovered = index % 4 < 2 && index / 4 % 4 < 2;
            assertEquals(shine(isCovered ? 9 : 1), painted[index], "texel " + index);
        }
    }

    @Test
    @DisplayName("transmission starts from the texture and can replace its colours")
    void transmissionStartsFromTheTexture() {
        assertArrayEquals(new int[] {0xFF102030, 0x00000000}, transmission("{'layers': [{'where': {'brightness': [0.5, 1]}, 'color': '#00000000'}]}", 0xFF102030, 0xFFF0E0D0));
        assertArrayEquals(new int[] {0xFFFF0000, 0x80FF8040}, transmission("{'layers': [{'color': ['#ff0000', '#ff8040']}]}", 0xFF000000, 0x80FFFFFF));
    }

    @Test
    @DisplayName("a rule can be the same as another, and a broken one leaves the rest alone")
    void aRuleCanBeTheSameAsAnother() {
        var files = new HashMap<Identifier, JsonObject>();
        files.put(id("a"), json("{'layers': [{'shine': 5}]}"));
        files.put(id("b"), json("{'same_as': 'minecraft:a'}"));
        files.put(id("circle"), json("{'same_as': 'minecraft:circle'}"));
        files.put(id("nowhere"), json("{'same_as': 'minecraft:missing'}"));
        files.put(id("broken"), json("{'layers': [{'shine': []}]}"));
        Map<Identifier, OverlayRule> rules = GeneratedOverlays.parse(files);

        assertEquals(2, rules.size());
        assertEquals(5, rules.get(id("b")).layers().getFirst().channels()[0].at(0.3));
    }

    @Test
    @DisplayName("mistakes in a rule are reported")
    void mistakesAreReported() {
        assertThrows(RuntimeException.class, () -> rule("{}"));
        assertThrows(RuntimeException.class, () -> rule("{'layers': [{'color': 'red'}]}"));
        assertThrows(RuntimeException.class, () -> rule("{'layers': [{'where': {'mask': ['##', '#']}, 'shine': 1}]}"));
        assertThrows(RuntimeException.class, () -> rule("{'layers': [{'where': {'hue': [1]}, 'shine': 1}]}"));
    }

    @Test
    @DisplayName("every rule that comes with the mod works on the game's texture")
    void everyRuleWorks() throws IOException {
        for (String type : new String[] {"material", "transmission"}) {
            var files = new HashMap<Identifier, JsonObject>();

            try (var paths = Files.list(RESOURCES.resolve("rtx/" + type + "/block"))) {
                for (Path path : paths.toList()) {
                    files.put(id(path.getFileName().toString().replace(".json", "")), json(Files.readString(path).replace("minecraft:block/", "minecraft:")));
                }
            }

            Map<Identifier, OverlayRule> rules = GeneratedOverlays.parse(files);
            assertEquals(files.keySet(), rules.keySet());

            for (var entry : rules.entrySet()) {
                String name = entry.getKey().getPath();
                var texture = Blocks.class.getResource("/assets/minecraft/textures/block/" + name + ".png");
                assertNotNull(texture, name);
                var image = ImageIO.read(texture);
                int[] texels = image.getRGB(0, 0, image.getWidth(), image.getHeight(), null, 0, image.getWidth());
                int[] painted = OverlayPainter.paint(texels, image.getWidth(), image.getWidth(), image.getWidth(), entry.getValue(), type.equals("transmission"));
                assertArrayEquals(painted, OverlayPainter.paint(texels, image.getWidth(), image.getWidth(), image.getWidth(), entry.getValue(), type.equals("transmission")), name);
                assertFalse(IntStream.of(painted).allMatch(color -> (color & 0xFFFFFF) == 0), name + " came out black");
            }
        }
    }

    @Test
    @DisplayName("no texture made from the game's is shipped")
    void noTextureMadeFromTheGamesIsShipped() throws IOException {
        try (var paths = Files.walk(RESOURCES.resolve("textures"))) {
            for (Path path : paths.filter(file -> file.toString().endsWith(".png")).toList()) {
                var image = ImageIO.read(path.toFile());
                int[] texels = image.getRGB(0, 0, image.getWidth(), image.getHeight(), null, 0, image.getWidth());
                boolean isBlank = IntStream.of(texels).allMatch(color -> color == 0);
                // the light patterns of water, drawn by caustics.kts
                boolean isWhite = IntStream.of(texels).allMatch(color -> (color & 0xFFFFFF) == 0xFFFFFF);
                assertTrue(isBlank || isWhite, path.toString());
            }
        }
    }

    private static Identifier id(String path) {
        return Identifier.withDefaultNamespace(path);
    }
}
