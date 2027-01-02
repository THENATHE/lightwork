package com.thenathe.lightwork.render.pipeline;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.thenathe.lightwork.api.LightworkMod;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Collection;
import java.util.List;
import java.util.Set;
import java.util.TreeSet;
import java.util.stream.Stream;
import net.minecraft.resources.Identifier;
import org.junit.jupiter.api.Test;

/** All modules' shaders are in one namespace, so whose a shader is goes by its folder. */
class ShaderRedirectsTest {
    /** Ids of pipelines whose text is put together in code, without a file. */
    private static final String WITHOUT_FILES = "ambient";

    private static Set<String> folders(Collection<String> modules) throws IOException {
        Set<String> folders = new TreeSet<>();
        for (String module : modules) {
            Path shaders = Path.of("..", module, "src/main/resources/assets/lightwork/shaders");
            if (Files.isDirectory(shaders)) {
                try (Stream<Path> found = Files.list(shaders)) {
                    found.filter(Files::isDirectory).forEach(folder -> folders.add(folder.getFileName().toString()));
                }
            }
        }
        folders.remove("include");
        return folders;
    }

    @Test
    void theFoldersOfTheOtherModulesAreKnown() throws IOException {
        Set<String> others = folders(List.of("lighting", "engine"));
        others.add(WITHOUT_FILES);
        assertEquals(others, new TreeSet<>(ShaderRedirects.OTHER_MODULES));
        Set<String> own = folders(List.of("core", "farterrain", "clouds"));
        assertFalse(own.isEmpty());
        own.retainAll(others);
        assertEquals(Set.of(), own, "folders that two modules share");
    }

    @Test
    void aShaderIsOfTheRendererByItsFolder() {
        assertTrue(ShaderRedirects.isLightworkShader(LightworkMod.id("core/terrain")));
        assertTrue(ShaderRedirects.isLightworkShader(LightworkMod.id("farterrain/far")));
        assertFalse(ShaderRedirects.isLightworkShader(LightworkMod.id("raytraced_light/render")));
        assertFalse(ShaderRedirects.isLightworkShader(LightworkMod.id("ambient/sodium_terrain")));
        assertFalse(ShaderRedirects.isLightworkShader(Identifier.withDefaultNamespace("core/terrain")));
    }
}
