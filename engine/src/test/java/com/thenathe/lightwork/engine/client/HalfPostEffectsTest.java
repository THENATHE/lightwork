package com.thenathe.lightwork.engine.client;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;

import com.google.gson.JsonParser;
import com.mojang.serialization.JsonOps;
import java.io.IOException;
import java.io.InputStreamReader;
import java.io.Reader;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import net.minecraft.client.renderer.PostChainConfig;
import net.minecraft.client.renderer.UniformValue;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

class HalfPostEffectsTest {
    private static PostChainConfig vanilla(String name) throws IOException {
        try (Reader reader = new InputStreamReader(PostChainConfig.class.getResourceAsStream("/assets/minecraft/post_effect/" + name + ".json"))) {
            return PostChainConfig.CODEC.parse(JsonOps.INSTANCE, JsonParser.parseReader(reader)).getOrThrow();
        }
    }

    private static List<String> route(PostChainConfig config) {
        List<String> route = new ArrayList<>();
        for (PostChainConfig.Pass pass : config.passes()) {
            var input = (PostChainConfig.TargetInput) pass.inputs().getFirst();
            route.add(input.targetId().getPath() + " > " + pass.outputTarget().getPath());
        }
        return route;
    }

    private static float reach(PostChainConfig.Pass pass) {
        return pass.uniforms().values().stream().flatMap(List::stream)
                .filter(UniformValue.Vec2Uniform.class::isInstance)
                .map(value -> ((UniformValue.Vec2Uniform) value).value())
                .map(direction -> Math.max(direction.x(), direction.y()))
                .findFirst().orElseThrow();
    }

    @Test
    @DisplayName("the game's menu blur runs on the small pictures and is stretched at the end")
    void blur() throws IOException {
        PostChainConfig vanilla = vanilla("blur");
        PostChainConfig half = HalfPostEffects.halfBlur(vanilla);
        assertNotNull(half);
        assertEquals(List.of("main > half_first", "half_first > half_second", "half_second > half_first", "half_first > half_second",
                "half_second > half_first", "half_first > half_second", "half_second > main"), route(half));
        assertEquals(reach(vanilla.passes().get(0)), reach(half.passes().get(0)));
        assertEquals(reach(vanilla.passes().get(1)) / 2, reach(half.passes().get(1)));
    }

    @Test
    @DisplayName("the game's outline of glowing entities ends on its own picture")
    void outline() throws IOException {
        PostChainConfig half = HalfPostEffects.halfOutline(vanilla("entity_outline"));
        assertNotNull(half);
        assertEquals(List.of("entity_outline > half_first", "half_first > half_second", "half_second > half_first", "half_first > entity_outline"),
                route(half));
    }

    @Test
    @DisplayName("an effect that a resource pack changed is left as it is")
    void changed() throws IOException {
        PostChainConfig blur = vanilla("blur");
        PostChainConfig shorter = new PostChainConfig(blur.internalTargets(), blur.passes().subList(0, 4));
        assertNull(HalfPostEffects.halfBlur(shorter));
        assertNull(HalfPostEffects.halfBlur(new PostChainConfig(Map.of(), blur.passes())));
        assertNull(HalfPostEffects.halfBlur(null));
        assertNull(HalfPostEffects.halfOutline(blur));
    }
}
