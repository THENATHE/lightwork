package com.thenathe.lightwork.config;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.thenathe.lightwork.render.modules.ModuleRows;
import java.io.IOException;
import java.io.InputStream;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;

/** A folder with the settings files of a player, started from as the game does, over the options every test shares. */
final class UnifiedConfig {
    final Path folder;
    ConfigFile file;

    UnifiedConfig(Path folder) {
        this.folder = folder;
    }

    /** Has every option registered, with all mods there that any of them needs. */
    static void loadOptions(Path folder) {
        TestConfigFile.useFolder(folder);
        LightworkConfig.init();
        ModuleRows.declareFarTerrain();
        RequiredMod.pretend(id -> true);
    }

    static void putBack() {
        RequiredMod.pretend(null);
        LightworkConfig.registry().acceptStored(null, null, null);
        LightworkConfig.registry().followDevice(false);
        LightworkConfig.registry().resetAll();
    }

    UnifiedConfig lightwork(String content) {
        return write(OldSettings.FORMER_LIGHTWORK_FILE, content);
    }

    /** A file at LiteLights' last schema with these options. */
    UnifiedConfig lightworkOptions(String options) {
        return lightwork("{\"schema\": 7, \"options\": {" + options + "}}");
    }

    UnifiedConfig lighting(String content) {
        return write(OldSettings.FORMER_LIGHTING_FILE, content);
    }

    UnifiedConfig write(String name, String content) {
        try {
            Files.writeString(folder.resolve(name), content);
            return this;
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }

    /** One start of the game on a card like this. The options have their defaults before it, as in a new process. */
    UnifiedConfig start(boolean slowDevice) {
        OptionRegistry registry = LightworkConfig.registry();
        registry.followDevice(false);
        registry.resetAll();
        ConfigMigrations migrations = ConfigMigrations.standard();
        file = new ConfigFile(folder.resolve(LightworkConfig.FILE_NAME), registry, migrations, new OldSettings(folder, migrations));
        file.load();
        file.deviceKnown(slowDevice);
        return this;
    }

    UnifiedConfig start() {
        return start(false);
    }

    boolean saved() {
        return Files.exists(folder.resolve(LightworkConfig.FILE_NAME));
    }

    JsonObject root() {
        return json(read(LightworkConfig.FILE_NAME));
    }

    JsonObject options() {
        return root().getAsJsonObject("options");
    }

    String read(String name) {
        try {
            return Files.readString(folder.resolve(name));
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }

    static JsonObject json(String text) {
        return JsonParser.parseString(text).getAsJsonObject();
    }

    static String resource(String name) {
        try (InputStream stream = UnifiedConfig.class.getResourceAsStream("/config/" + name)) {
            return new String(stream.readAllBytes(), StandardCharsets.UTF_8);
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }

    /** The English text of the settings, of every module that has rows in the unit tests. */
    static JsonObject english() {
        try (InputStream stream = UnifiedConfig.class.getResourceAsStream("/assets/lightwork/lang/en_us.json")) {
            return json(new String(stream.readAllBytes(), StandardCharsets.UTF_8));
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }
}
