package com.thenathe.lightwork.engine.client;

import com.mojang.blaze3d.pipeline.PipelineCache;
import com.mojang.blaze3d.pipeline.RenderPipeline;
import com.thenathe.lightwork.api.DataFolder;
import com.thenathe.lightwork.engine.core.Counter;
import java.nio.file.Path;
import java.util.List;
import java.util.Set;
import java.util.TreeSet;
import java.util.concurrent.ConcurrentHashMap;
import java.util.stream.Stream;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.SharedConstants;
import net.minecraft.client.Minecraft;
import net.minecraft.resources.Identifier;
import net.minecraft.server.packs.resources.Resource;
import org.jspecify.annotations.Nullable;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * Which of the game's shaders have been drawn with, now and in earlier sessions. The others needn't be built while the game
 * loads: it builds one that is missing when something asks for it.
 */
public final class UsedShaders {
    private static final Logger LOGGER = LoggerFactory.getLogger("Lightwork engine");
    private static final Counter LEFT_OUT = Counter.of("client.lazy_shaders.left_out");
    private static final Counter FIRST_USES = Counter.of("client.lazy_shaders.first_uses");
    private static final String VANILLA = "vanilla";

    private static final Path FILE = DataFolder.in(FabricLoader.getInstance().getGameDir()).resolve("used-shaders.txt");
    /** Null until a world was played with this version of the game, as nothing is known about its shaders before. */
    private static final @Nullable Set<String> EARLIER = UsedShaderFile.read(FILE, version());
    private static final Set<String> USED = ConcurrentHashMap.newKeySet();
    private static boolean wasInWorld;

    private UsedShaders() {
    }

    /** Called the first time a pipeline is asked for. */
    public static void used(Identifier pipeline) {
        if (USED.add(pipeline.toString())) {
            FIRST_USES.add();
        }
    }

    public static Stream<PipelineCache.Key> withoutUnused(Stream<PipelineCache.Key> pipelines) {
        if (EARLIER == null || !StartupRows.LAZY_SHADERS.isActive()) {
            return pipelines;
        }
        List<PipelineCache.Key> all = pipelines.toList();
        List<PipelineCache.Key> needed = all.stream().filter(key -> isNeeded(key.pipeline())).toList();
        LEFT_OUT.add(all.size() - needed.size());
        LOGGER.info("Building {} of the game's {} shaders now, and the others once they are used", needed.size(), all.size());
        return needed.stream();
    }

    /** Those of mods are always built, and so are changed ones, as the game turns a broken resource pack off by what fails here. */
    private static boolean isNeeded(RenderPipeline pipeline) {
        String id = pipeline.getLocation().toString();
        return !pipeline.getLocation().getNamespace().equals(Identifier.DEFAULT_NAMESPACE) || EARLIER.contains(id) || USED.contains(id)
            || !pipeline.getShaders().entrySet().stream()
                    .allMatch(shader -> isVanilla(shader.getValue().withPath(path -> "shaders/" + path + shader.getKey().getExtension())));
    }

    private static boolean isVanilla(Identifier file) {
        return Minecraft.getInstance().getResourceManager().getResource(file).map(Resource::sourcePackId).filter(VANILLA::equals).isPresent();
    }

    public static void joinedWorld() {
        wasInWorld = true;
    }

    /** Adds this session's to the earlier ones. */
    public static void save() {
        if (!wasInWorld || !StartupRows.LAZY_SHADERS.isActive()) {
            return;
        }
        Set<String> all = new TreeSet<>(USED);
        if (EARLIER != null) {
            all.addAll(EARLIER);
        }
        if (!all.equals(EARLIER)) {
            UsedShaderFile.write(FILE, version(), all);
        }
    }

    private static String version() {
        return SharedConstants.getCurrentVersion().id();
    }
}
