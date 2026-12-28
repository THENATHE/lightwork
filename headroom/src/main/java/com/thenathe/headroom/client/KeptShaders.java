package com.thenathe.headroom.client;

import com.mojang.blaze3d.pipeline.ShaderSource;
import com.mojang.renderpearl.api.device.DeviceInfo;
import com.mojang.renderpearl.api.pipeline.ShaderType;
import com.thenathe.headroom.core.Counter;
import com.thenathe.headroom.vulkan.SafeStart;
import java.nio.ByteBuffer;
import java.nio.file.Path;
import java.util.Map;
import java.util.TreeMap;
import java.util.TreeSet;
import java.util.concurrent.ConcurrentHashMap;
import java.util.stream.Collectors;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.client.renderer.ShaderDefines;
import net.minecraft.resources.Identifier;
import org.jspecify.annotations.Nullable;
import org.lwjgl.system.MemoryUtil;

/**
 * Shaders as the game's compiler translated them for the graphics driver, kept on disk, so that it has to translate each one
 * only once. The driver's own part of the work is not touched.
 *
 * <p>A shader is found again by everything its translation is made from: its text, its defines, the files it includes, the
 * driver, and the version of the game and of every mod, as any of them may change the compiler. If one of them is another, it
 * is translated anew.
 */
public final class KeptShaders {
    private static final Counter READ = Counter.of("client.kept_shaders.read");
    private static final Counter TRANSLATED = Counter.of("client.kept_shaders.translated");
    private static final Path FOLDER = FabricLoader.getInstance().getGameDir().resolve("headroom").resolve("shaders");
    private static volatile @Nullable ShaderFiles files;

    private KeptShaders() {
    }

    /** The game's own way to translate a shader, which may ask {@code sources} for the files it includes. */
    @FunctionalInterface
    public interface Translator {
        ByteBuffer translate(ShaderSource sources);
    }

    /** The translation in memory of its own, as the game's compiler returns it. */
    public static ByteBuffer translate(String name, String source, ShaderType type, ShaderDefines defines, ShaderSource sources, DeviceInfo device,
                                       Translator translator) {
        if (!StartupRows.KEPT_SHADERS.isActive() || SafeStart.isOn()) {
            return translator.translate(sources);
        }
        ShaderFiles kept = files(device);
        String key = ShaderFiles.key(name, type.name(), source, String.valueOf(new TreeMap<>(defines.values())), String.valueOf(new TreeSet<>(defines.flags())));
        byte[] earlier = kept.read(key, include -> hash(sources.getInclude(Identifier.parse(include))));
        if (earlier != null) {
            READ.add();
            return MemoryUtil.memAlloc(earlier.length).put(earlier).flip();
        }
        Noted noted = new Noted(sources);
        ByteBuffer translated = translator.translate(noted);
        byte[] copy = new byte[translated.remaining()];
        translated.get(translated.position(), copy);
        kept.write(key, noted.includes, copy);
        TRANSLATED.add();
        return translated;
    }

    private static ShaderFiles files(DeviceInfo device) {
        ShaderFiles known = files;
        if (known == null) {
            synchronized (KeptShaders.class) {
                known = files;
                if (known == null) {
                    known = ShaderFiles.open(FOLDER, ShaderFiles.key(mods(), device.backendName(), device.name(), device.vendorName(), device.driverInfo(),
                            // what the game's compiler looks at
                            String.valueOf(device.isZZeroToOne()), device.hintsAndWorkarounds().toString(), device.features().toString()));
                    files = known;
                }
            }
        }
        return known;
    }

    /** With the game, the loader and Java among them. */
    private static String mods() {
        return FabricLoader.getInstance().getAllMods().stream()
                .map(mod -> mod.getMetadata().getId() + " " + mod.getMetadata().getVersion().getFriendlyString())
                .sorted().collect(Collectors.joining("\n"));
    }

    /** Null for a file that isn't there. */
    private static @Nullable String hash(ShaderSource.@Nullable CachedIncludeSource include) {
        return include == null ? null : ShaderFiles.keyOfInclude(include.includeResultPtr());
    }

    /** Notes which files a shader includes. */
    private static final class Noted implements ShaderSource {
        private final ShaderSource sources;
        private final Map<String, String> includes = new ConcurrentHashMap<>();

        private Noted(ShaderSource sources) {
            this.sources = sources;
        }

        @Override
        public @Nullable String getShader(Identifier id, ShaderType type) {
            return sources.getShader(id, type);
        }

        @Override
        public ShaderSource.@Nullable CachedIncludeSource getInclude(Identifier id) {
            CachedIncludeSource include = sources.getInclude(id);
            String hash = hash(include);
            if (hash != null) {
                includes.put(id.toString(), hash);
            }
            return include;
        }

        @Override
        public void close() {
            // the sources are closed by whoever opened them
        }
    }
}
