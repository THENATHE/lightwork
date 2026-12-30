package com.thenathe.litelights.render.pipeline;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotEquals;

import com.mojang.blaze3d.pipeline.RenderPipeline;
import com.mojang.blaze3d.pipeline.ShaderSource;
import com.mojang.renderpearl.api.pipeline.ShaderType;
import java.util.HashMap;
import java.util.Map;
import net.minecraft.client.renderer.pipeline.RenderPipelines;
import net.minecraft.resources.Identifier;
import org.jspecify.annotations.Nullable;
import org.junit.jupiter.api.Test;

class ShaderTextsTest {
    private static final RenderPipeline PIPELINE = RenderPipelines.LEASH;

    /** The same text for every shader, and the files it includes. */
    private record Source(String shader, Map<Identifier, CachedIncludeSource> includes) implements ShaderSource {
        static Source of(String shader, Map<String, String> includes) {
            Map<Identifier, CachedIncludeSource> files = new HashMap<>();
            includes.forEach((name, text) -> files.put(Identifier.parse(name), CachedIncludeSource.create(Identifier.parse(name), text)));
            return new Source(shader, files);
        }

        @Override
        public String getShader(Identifier id, ShaderType type) {
            return shader;
        }

        @Override
        public @Nullable CachedIncludeSource getInclude(Identifier id) {
            return includes.get(id);
        }

        @Override
        public void close() {
            includes.values().forEach(CachedIncludeSource::close);
        }
    }

    private static String hash(String shader, Map<String, String> includes) {
        try (Source source = Source.of(shader, includes)) {
            return new ShaderTexts(source).hash(PIPELINE);
        }
    }

    @Test
    void theSameTextIsTheSame() {
        assertEquals(hash("void main() {}", Map.of()), hash("void main() {}", Map.of("a:unused.glsl", "x")));
        assertNotEquals(hash("void main() {}", Map.of()), hash("void main() { }", Map.of()));
    }

    @Test
    void aFileThatAnIncludedFileIncludesCounts() {
        String shader = "#version 460\n#include <a:first.glsl>\nvoid main() {}";
        Map<String, String> files = Map.of("a:first.glsl", "#include \"a:second.glsl\"\n", "a:second.glsl", "float fog;");
        String before = hash(shader, files);
        assertEquals(before, hash(shader, files));
        assertNotEquals(before, hash(shader, Map.of("a:first.glsl", "#include \"a:second.glsl\"\n", "a:second.glsl", "float mist;")));
        assertNotEquals(before, hash(shader, Map.of("a:first.glsl", "#include \"a:second.glsl\"\n")));
    }

    @Test
    void filesThatIncludeEachOtherEnd() {
        Map<String, String> files = Map.of("a:first.glsl", "#include <a:second.glsl>", "a:second.glsl", "#include <a:first.glsl>");
        assertEquals(hash("#include <a:first.glsl>", files), hash("#include <a:first.glsl>", files));
    }
}
