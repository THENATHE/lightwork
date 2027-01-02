package com.thenathe.lightwork.engine.core;

import static org.junit.jupiter.api.Assertions.assertAll;
import static org.junit.jupiter.api.Assertions.assertNull;

import com.google.gson.JsonParser;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.nio.file.Path;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/** On a server, a mixin that doesn't fit shows up as late as the first village, so all of them are looked at here. */
class ServerMixinFitTest {
    @Test
    @DisplayName("every mixin of the server fits the game it is built for")
    void fits() throws Exception {
        FakeMods classes = new FakeMods(Path.of(""));
        try (var config = new InputStreamReader(getClass().getResourceAsStream("/lightwork-engine-server.mixins.json"), StandardCharsets.UTF_8)) {
            assertAll(JsonParser.parseReader(config).getAsJsonObject().getAsJsonArray("mixins").asList().stream()
                    .map(name -> RowMixinPlugin.MIXIN_ROOT + "server." + name.getAsString())
                    .map(mixin -> () -> assertNull(MixinFit.findProblem(mixin, classes::readClass), mixin)));
        }
    }
}
