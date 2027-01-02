package com.thenathe.lightwork.engine.client;

import com.mojang.blaze3d.pipeline.GlslCompiler;
import java.io.IOException;
import java.io.InputStream;
import java.util.Arrays;
import java.util.HexFormat;
import java.util.Objects;
import java.util.Set;
import java.util.TreeSet;
import java.util.function.Predicate;
import java.util.stream.Collectors;
import java.util.zip.CRC32C;
import net.fabricmc.loader.api.FabricLoader;
import net.fabricmc.loader.api.ModContainer;
import org.lwjgl.Version;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.spongepowered.asm.mixin.transformer.meta.MixinMerged;

/**
 * Everything that can have a say in how the game's compiler translates the same text: the game with the compiler it brings
 * along, and the mods whose mixins are in {@link GlslCompiler}.
 */
final class CompilerMods {
    private static final Logger LOGGER = LoggerFactory.getLogger("Lightwork engine");

    private CompilerMods() {
    }

    /** A text that is the same as long as all of them are. Only to be asked once the compiler's class is there. */
    static String describe() {
        try {
            Set<String> mixins = mixinsIn(GlslCompiler.class);
            // the mixin that leads here is among them, or else this doesn't work any more
            if (!mixins.isEmpty()) {
                return versions(mod -> mod.getMetadata().getId().equals("minecraft")) + "\nlwjgl " + Version.getVersion() + "\n"
                        + mixins.stream().map(CompilerMods::describe).collect(Collectors.joining("\n"));
            }
        } catch (RuntimeException | LinkageError problem) {
            LOGGER.debug("Couldn't tell which mods change the shader compiler", problem);
        }
        return versions(mod -> true);
    }

    /**
     * The mixins that put a method into a class, as every one does that changes what it does. The set of applied mixins that Mixin's own
     * {@code ClassInfo} has for a class is always empty: each one is noted with itself and not with what it went into.
     */
    static Set<String> mixinsIn(Class<?> type) {
        return Arrays.stream(type.getDeclaredMethods()).map(method -> method.getAnnotation(MixinMerged.class)).filter(Objects::nonNull)
                .map(MixinMerged::mixin).collect(Collectors.toCollection(TreeSet::new));
    }

    /** A mod's version says nothing about code that somebody is working on, and changes without it as well, so that is told by its code. */
    private static String describe(String mixin) {
        String file = mixin.replace('.', '/') + ".class";
        try (InputStream code = CompilerMods.class.getResourceAsStream("/" + file)) {
            if (code != null) {
                CRC32C checksum = new CRC32C();
                checksum.update(code.readAllBytes());
                return mixin + " " + HexFormat.of().toHexDigits((int) checksum.getValue())
                        // what else of a mod its mixin calls is anyone's guess, but not of this one
                        + (mixin.startsWith("com.thenathe.") ? "" : " " + versions(mod -> mod.findPath(file).isPresent()));
            }
        } catch (IOException problem) {
            LOGGER.debug("Couldn't read {}", mixin, problem);
        }
        return mixin + " " + versions(mod -> true);
    }

    private static String versions(Predicate<ModContainer> which) {
        return FabricLoader.getInstance().getAllMods().stream().filter(which)
                .map(mod -> mod.getMetadata().getId() + " " + mod.getMetadata().getVersion().getFriendlyString())
                .sorted().collect(Collectors.joining("\n"));
    }
}
