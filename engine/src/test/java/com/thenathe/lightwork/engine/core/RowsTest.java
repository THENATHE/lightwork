package com.thenathe.lightwork.engine.core;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import java.io.IOException;
import java.net.URISyntaxException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.TreeSet;
import java.util.stream.Stream;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.objectweb.asm.ClassReader;
import org.objectweb.asm.ClassWriter;
import org.objectweb.asm.Opcodes;
import org.objectweb.asm.commons.ClassRemapper;
import org.objectweb.asm.commons.Remapper;

/** What has to hold for every row there is. */
class RowsTest {
    /** Packages that a dedicated server has nothing of. */
    private static final List<String> CLIENT_ONLY = List.of("net/minecraft/client/", "com/mojang/blaze3d/", "com/mojang/renderpearl/", "org/lwjgl/",
            "net/fabricmc/fabric/api/client/", "com/thenathe/lightwork/engine/vulkan/",
            "com/thenathe/lightwork/engine/network/client/", "com/thenathe/lightwork/engine/mixin/client/", "com/thenathe/lightwork/engine/mixin/entity/", "com/thenathe/lightwork/engine/mixin/profiler/", "com/thenathe/lightwork/engine/mixin/vulkan/");

    @TempDir
    Path folder;

    private EngineCore startClient() {
        EngineCore core = new EngineCore(new FakeMods(folder), true, Set.of());
        Rows.registerAll(core);
        return core;
    }

    private static JsonObject readJson(String resource) throws IOException {
        try (var stream = RowsTest.class.getResourceAsStream(resource)) {
            return JsonParser.parseString(new String(stream.readAllBytes(), StandardCharsets.UTF_8)).getAsJsonObject();
        }
    }

    private static Path root(String resource) throws URISyntaxException {
        Path path = Path.of(RowsTest.class.getResource(resource).toURI());
        return resource.endsWith("/") ? path : path.getParent();
    }

    @Test
    @DisplayName("every setting and option has its texts")
    void hasTexts() throws IOException {
        JsonObject texts = readJson("/assets/lightwork/lang/en_us.json");
        List<String> missing = new ArrayList<>();
        for (Setting<?> setting : startClient().store().all()) {
            List<String> keys = new ArrayList<>(List.of(setting.labelKey(), setting.descriptionKey()));
            if (setting.type() instanceof Setting.Choice<?> choice) {
                choice.options().forEach(option -> keys.add(setting.optionKey(option)));
            }
            keys.stream().filter(key -> !texts.has(key)).forEach(missing::add);
        }
        assertEquals(List.of(), missing);
    }

    @Test
    @DisplayName("the mixin configs hold exactly the mixins of the rows, each row in one config")
    void configsMatchRows() throws Exception {
        EngineCore core = startClient();
        Set<String> inConfigs = new TreeSet<>();
        try (Stream<Path> files = Files.list(root("/lightwork-engine-client.mixins.json"))) {
            for (Path file : files.filter(path -> path.toString().endsWith(".mixins.json")).toList()) {
                JsonObject config = JsonParser.parseString(Files.readString(file)).getAsJsonObject();
                if (!config.has("plugin")) {
                    continue;
                }
                assertEquals(RowMixinPlugin.class.getName(), config.get("plugin").getAsString());
                String folder = (config.get("package").getAsString() + ".").substring(RowMixinPlugin.MIXIN_ROOT.length());
                Set<Optimization> rows = new HashSet<>();
                for (String side : List.of("mixins", "client", "server")) {
                    if (config.has(side)) {
                        config.getAsJsonArray(side).forEach(name -> {
                            inConfigs.add(folder + name.getAsString());
                            rows.add(core.rowOfMixin(folder + name.getAsString()));
                        });
                    }
                }
                rows.forEach(row -> assertTrue(row != null && row.mixins().stream().allMatch(mixin -> mixin.startsWith(folder)),
                        file + " has a mixin without a row, or a row's mixins are in two configs"));
            }
        }
        Set<String> inRows = new TreeSet<>();
        core.rows().forEach(row -> inRows.addAll(row.mixins()));
        assertEquals(inRows, inConfigs);
    }

    @Test
    @DisplayName("nothing a dedicated server loads names a class of the client")
    void isSafeOnAServer() throws Exception {
        Path root = root("/com/thenathe/lightwork/engine/Engine.class");
        List<Path> loaded = new ArrayList<>(List.of(root.resolve("Engine.class")));
        for (String part : List.of("core", "profiler", "server", "network", "world", "mixin/server")) {
            try (Stream<Path> files = Files.walk(root.resolve(part))) {
                files.filter(path -> path.toString().endsWith(".class") && !path.startsWith(root.resolve("network/client"))).forEach(loaded::add);
            }
        }
        // the classes with the rows are loaded everywhere, whatever they are rows for
        try (Stream<Path> files = Files.walk(root)) {
            files.filter(path -> path.toString().endsWith("Rows.class")).filter(path -> !loaded.contains(path)).forEach(loaded::add);
        }
        List<String> mistakes = new ArrayList<>();
        for (Path file : loaded) {
            Remapper collector = new Remapper(Opcodes.ASM9) {
                @Override
                public String map(String name) {
                    if (CLIENT_ONLY.stream().anyMatch(name::startsWith)) {
                        mistakes.add(root.relativize(file) + " names " + name);
                    }
                    return name;
                }
            };
            new ClassReader(Files.readAllBytes(file)).accept(new ClassRemapper(new ClassWriter(0), collector), 0);
        }
        assertEquals(List.of(), mistakes);
        assertTrue(loaded.size() > 20, "only " + loaded.size() + " classes were looked at");
    }
}
