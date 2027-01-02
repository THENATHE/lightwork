package com.thenathe.lightwork.resources;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.thenathe.lightwork.api.LightworkMod;
import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.TreeMap;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.server.packs.PackLocationInfo;
import net.minecraft.server.packs.PackResources;
import net.minecraft.server.packs.PackType;
import net.minecraft.server.packs.PathPackResources;
import net.minecraft.server.packs.repository.PackSource;
import net.minecraft.server.packs.resources.IoSupplier;
import net.minecraft.server.packs.resources.MultiPackResourceManager;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class FormerNamesPackTest {
    @TempDir
    Path folder;

    private PackResources pack(String name, Map<String, String> files) throws IOException {
        Path root = folder.resolve(name);
        for (Map.Entry<String, String> file : files.entrySet()) {
            Path path = root.resolve("assets").resolve(file.getKey());
            Files.createDirectories(path.getParent());
            Files.writeString(path, file.getValue());
        }
        return new PathPackResources(new PackLocationInfo(name, Component.literal(name), PackSource.DEFAULT, Optional.empty()), root);
    }

    private static PackResources read(PackResources pack) {
        return FormerNamesPack.read(List.of(pack)).getFirst();
    }

    private static String text(IoSupplier<InputStream> file) throws IOException {
        try (InputStream stream = file.get()) {
            return new String(stream.readAllBytes(), StandardCharsets.UTF_8);
        }
    }

    private static String text(PackResources pack, String path) throws IOException {
        return text(pack.getResource(PackType.CLIENT_RESOURCES, LightworkMod.id(path)));
    }

    @Test
    void filesUnderFormerNamesAreFound() throws IOException {
        PackResources pack = read(pack("old", Map.of(
            "litelights/shaders/include/fog.glsl", "#include <litelights:frame.glsl>\n#include <minecraft:fog.glsl>\n// by someone",
            "litelights_farterrain/shaders/far.vsh", "far",
            "vibrancy/rtx/sky_lights/overworld.json", "{\"parent\": \"vibrancy:sun\"}",
            "vibrancy/textures/lamp.png", "vibrancy:lamp")));
        assertEquals("#include <lightwork:frame.glsl>\n#include <minecraft:fog.glsl>\n// by someone", text(pack, "shaders/include/fog.glsl"));
        assertEquals("far", text(pack, "shaders/far.vsh"));
        assertEquals("{\"parent\": \"lightwork:sun\"}", text(pack, "rtx/sky_lights/overworld.json"));
        assertEquals("vibrancy:lamp", text(pack, "textures/lamp.png"), "a picture is not text");
        assertNull(pack.getResource(PackType.CLIENT_RESOURCES, LightworkMod.id("shaders/none.fsh")));
    }

    /** Lightwork compiles it together with its own shaders, which have these under their present names. */
    @Test
    void aShaderOf223FindsWhatItUses() throws IOException {
        PackResources pack = read(pack("shader", Map.of("litelights/shaders/particle/soft.fsh", """
            #include <litelights:frame.glsl>
            #ifdef LITELIGHTS_OPAQUE_OUTPUT
            layout(location = 4) in vec4 liteAir;
            #elif defined(LITE_TERRAIN_LITELIGHTS)
            vec3 color = LiteSunColor.rgb * splitElites;
            if (lite_feature(LITE_FEATURE_LITE_FOG) && lite_feature(LITE_FEATURE_HAZE)) { vibrancy_light(VIBRANCY_RAYS); }
            """)));
        assertEquals("""
            #include <lightwork:frame.glsl>
            #ifdef LIGHTWORK_OPAQUE_OUTPUT
            layout(location = 4) in vec4 airInFront;
            #elif defined(LIGHTWORK_TERRAIN_SHADING)
            vec3 color = LightworkSunColor.rgb * splitElites;
            if (lightwork_feature(LIGHTWORK_FEATURE_OWN_FOG) && lightwork_feature(LIGHTWORK_FEATURE_HAZE)) { lighting_light(LIGHTING_RAYS); }
            """, text(pack, "shaders/particle/soft.fsh"));
    }

    @Test
    void thePresentNameGoesFirstWithinAPack() throws IOException {
        PackResources pack = read(pack("both", Map.of(
            "lightwork/rtx/surface/a.json", "new", "vibrancy/rtx/surface/a.json", "old", "vibrancy/rtx/surface/b.json", "old")));
        assertEquals("new", text(pack, "rtx/surface/a.json"));
        Map<String, String> listed = new TreeMap<>();
        pack.listResources(PackType.CLIENT_RESOURCES, "lightwork", "rtx/surface", (location, file) -> {
            try {
                assertNull(listed.put(location.toString(), text(file)));
            } catch (IOException failure) {
                throw new AssertionError(failure);
            }
        });
        assertEquals(Map.of("lightwork:rtx/surface/a.json", "new", "lightwork:rtx/surface/b.json", "old"), listed);
    }

    @Test
    void aPackAboveLightworkReplacesItsFiles() throws IOException {
        PackResources own = pack("own", Map.of("lightwork/rtx/sky_lights/a.json", "ours", "lightwork/rtx/sky_lights/b.json", "ours"));
        PackResources old = pack("old", Map.of("vibrancy/rtx/sky_lights/a.json", "theirs"));
        try (var resources = new MultiPackResourceManager(PackType.CLIENT_RESOURCES, FormerNamesPack.read(List.of(own, old)))) {
            Map<Identifier, String> texts = new TreeMap<>();
            for (var found : resources.listResources("rtx/sky_lights", id -> true).entrySet()) {
                try (var reader = found.getValue().openAsReader()) {
                    texts.put(found.getKey(), reader.readLine());
                }
            }
            assertEquals(Map.of(LightworkMod.id("rtx/sky_lights/a.json"), "theirs", LightworkMod.id("rtx/sky_lights/b.json"), "ours"), texts, "each once");
        }
    }

    /** A model of the same pack may have one of them as its texture. */
    @Test
    void theFormerIdsAreStillThere() throws IOException {
        PackResources pack = read(pack("models", Map.of("vibrancy/textures/block/a.png", "a", "minecraft/models/block/b.json", "vibrancy:block/a")));
        assertEquals("a", text(pack.getResource(PackType.CLIENT_RESOURCES, Identifier.fromNamespaceAndPath("vibrancy", "textures/block/a.png"))));
        List<String> listed = new ArrayList<>();
        pack.listResources(PackType.CLIENT_RESOURCES, "vibrancy", "textures/block", (location, file) -> listed.add(location.toString()));
        assertEquals(List.of("vibrancy:textures/block/a.png"), listed);
    }

    @Test
    void translationsOfAllFormerNamesAreOneFile() throws IOException {
        PackResources pack = read(pack("translation", Map.of(
            "litelights/lang/de_de.json", "{\"litelights.option.headroom.client.texture_cap\": \"Texturen\", \"key.litelights.open_settings\": \"Öffnen\"}",
            "litelights_unified/lang/de_de.json", "{\"litelights.option.lighting.mode.lite\": \"Gitter\", \"litelights.shadow_setup.quality.lite.low.description\": \"Wenig\"}",
            "vibrancy/lang/de_de.json", "{\"vibrancy.title\": \"Licht\", \"config.vibrancy.surfaces.failed.relief\": \"Relief\", \"key.category.vibrancy.keys\": \"Tasten\"}",
            "headroom/lang/de_de.json", "{\"headroom.setting.client.texture_cap.description\": \"Mehr\"}")));
        JsonObject expected = new JsonObject();
        expected.addProperty("lightwork.option.engine.client.texture_cap", "Texturen");
        expected.addProperty("key.lightwork.open_settings", "Öffnen");
        expected.addProperty("lightwork.option.lighting.mode.grid", "Gitter");
        expected.addProperty("lightwork.shadow_setup.quality.grid.low.description", "Wenig");
        expected.addProperty("lightwork.lighting.title", "Licht");
        expected.addProperty("lightwork.lighting.surfaces.failed.relief", "Relief");
        expected.addProperty("key.category.lightwork.keys", "Tasten");
        expected.addProperty("lightwork.engine.setting.client.texture_cap.description", "Mehr");
        assertEquals(expected, JsonParser.parseString(text(pack, "lang/de_de.json")));
    }

    @Test
    void otherPacksAreLeftAlone() throws IOException {
        PackResources pack = pack("plain", Map.of("minecraft/textures/a.png", "a", "lightwork/shaders/b.fsh", "b"));
        assertSame(pack, read(pack));
    }
}
