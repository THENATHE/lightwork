package com.thenathe.litelights.gui;

import com.google.gson.JsonObject;
import com.google.gson.JsonParseException;
import com.google.gson.JsonParser;
import com.thenathe.litelights.LiteLightsClient;
import java.io.IOException;
import java.io.InputStreamReader;
import java.io.Reader;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Collection;
import java.util.List;
import java.util.concurrent.CompletableFuture;
import java.util.stream.Stream;
import java.util.zip.ZipEntry;
import java.util.zip.ZipFile;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.client.Minecraft;
import net.minecraft.network.chat.Component;
import net.minecraft.util.Util;

/**
 * Says that the jar of a mod Lightwork takes the place of (LiteLights, Vibrancy: Vulkanized, Vibrancy) is
 * still in the mods folder. Fabric Loader leaves it out without a word, as Lightwork provides its mod id.
 * Said in the log as the client starts, and in the chat the first time the player is in a world this session.
 */
final class OldJarNotice {
    static final String KEY = "litelights.notice.old_jars";

    private static CompletableFuture<List<String>> oldJars = CompletableFuture.completedFuture(List.of());
    private static boolean told;

    private OldJarNotice() {
    }

    /** Looks through the mods folder on another thread, as there can be hundreds of jars. */
    static void register() {
        FabricLoader loader = FabricLoader.getInstance();
        Collection<String> replaced = loader.getModContainer(LiteLightsClient.MOD_ID).orElseThrow().getMetadata().getProvides();
        // Loader's own property for a mods folder somewhere else.
        String elsewhere = System.getProperty("fabric.modsFolder");
        Path folder = elsewhere != null ? Path.of(elsewhere) : loader.getGameDir().resolve("mods");
        oldJars = CompletableFuture.supplyAsync(() -> find(folder, replaced), Util.ioPool());
        oldJars.thenAccept(found -> {
            if (!found.isEmpty()) {
                LiteLightsClient.LOG.warn("Old jars in the mods folder: {}. Lightwork has taken their place and the game leaves "
                    + "them out, so they can be removed. Settings are kept.", String.join(", ", found));
            }
        });
        ClientTickEvents.END_CLIENT_TICK.register(OldJarNotice::onTick);
    }

    private static void onTick(Minecraft client) {
        if (told || client.level == null || !oldJars.isDone()) {
            return;
        }
        told = true;
        List<String> found = oldJars.exceptionally(failure -> List.of()).join();
        if (!found.isEmpty()) {
            client.gui.hud.getChat().addClientSystemMessage(Component.translatable(KEY, String.join(", ", found)));
        }
    }

    /** The names of the jars in the folder that hold a mod with one of the ids, as Loader would find them. */
    static List<String> find(Path folder, Collection<String> modIds) {
        try (Stream<Path> files = Files.list(folder)) {
            return files.filter(file -> {
                String name = file.getFileName().toString();
                return name.endsWith(".jar") && !name.startsWith(".") && modIds.contains(modId(file));
            }).map(file -> file.getFileName().toString()).sorted().toList();
        } catch (IOException unreadable) {
            return List.of();
        }
    }

    /** The id of the mod in a jar, or an empty text if it holds none that can be read. */
    private static String modId(Path jar) {
        try (ZipFile zip = new ZipFile(jar.toFile())) {
            ZipEntry metadata = zip.getEntry("fabric.mod.json");
            if (metadata == null) {
                return "";
            }
            try (Reader reader = new InputStreamReader(zip.getInputStream(metadata), StandardCharsets.UTF_8)) {
                return JsonParser.parseReader(reader) instanceof JsonObject mod && mod.has("id") ? mod.get("id").getAsString() : "";
            }
        } catch (IOException | JsonParseException | IllegalStateException | UnsupportedOperationException unreadable) {
            return "";
        }
    }
}
