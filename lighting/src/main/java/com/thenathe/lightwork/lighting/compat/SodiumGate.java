package com.thenathe.lightwork.lighting.compat;

import java.util.List;
import java.util.Map;
import net.fabricmc.loader.api.FabricLoader;
import net.fabricmc.loader.api.Version;
import net.fabricmc.loader.api.VersionParsingException;
import net.fabricmc.loader.api.metadata.version.VersionPredicate;
import org.jspecify.annotations.Nullable;
import org.objectweb.asm.tree.ClassNode;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.spongepowered.asm.service.MixinService;

/**
 * Whether the lighting module can run in this game. All of its lights are drawn from Sodium's chunk meshes, and the mod it is a part of
 * also runs without Sodium. While the gate is closed none of the lighting module's mixins are applied and only its settings are loaded,
 * so no class that names one of Sodium's may be used from there.
 *
 * <p>This is asked before the game's classes are loaded, so nothing here may name one of them.
 */
public final class SodiumGate {
    public enum State {
        OPEN,
        NO_SODIUM,
        /** Older than what the lighting module was written for, or changed where its mixins go. */
        OTHER_SODIUM
    }

    /** Reads a class without loading it, by its name with dots. */
    @FunctionalInterface
    interface ClassReader {
        ClassNode read(String name) throws Exception;
    }

    private static final Logger LOGGER = LoggerFactory.getLogger(SodiumGate.class);

    private static final String OLDEST = ">=0.9.4";
    private static final String RENDER = "net.caffeinemc.mods.sodium.client.render.";

    /** The methods and fields that the lighting module's mixins need. A mixin that doesn't find its place would stop the game. */
    static final Map<String, List<String>> MEMBERS = Map.of(
            RENDER + "SodiumWorldRenderer", List.of("renderSectionManager", "uniformBufferManager", "useTranslucencySorting"),
            RENDER + "chunk.DefaultChunkRenderer", List.of("render", "addSharedIndexedDrawCommands", "drawContext", "sharedIndexBuffer"),
            RENDER + "chunk.RenderSectionManager", List.of("renderTree", "chunkRenderer", "processChunkBuildResults", "updateWithResult", "scheduleRebuild"),
            RENDER + "chunk.compile.ChunkBuildOutput", List.of("info", "meshes"),
            RENDER + "chunk.compile.tasks.ChunkBuilderMeshingTask", List.of("execute"),
            RENDER + "chunk.region.RenderRegion", List.of("sections", "addSection", "removeSection", "delete", "onGeometryBufferChange", "onGeometrySegmentChange"),
            RENDER + "model.AbstractBlockRenderContext", List.of("shouldDrawSide")
    );

    private static @Nullable State state;

    private SodiumGate() {
    }

    public static boolean isOpen() {
        return getState() == State.OPEN;
    }

    public static synchronized State getState() {
        if (state == null) {
            Version sodium = FabricLoader.getInstance().getModContainer("sodium")
                    .map(mod -> mod.getMetadata().getVersion())
                    .orElse(null);
            state = check(sodium, name -> MixinService.getService().getBytecodeProvider().getClassNode(name, false));

            switch (state) {
                case OPEN -> {
                }
                case NO_SODIUM -> LOGGER.info("(Lightwork lighting) Its lights need Sodium, which isn't installed, so they are not available");
                case OTHER_SODIUM -> LOGGER.warn("(Lightwork lighting) Its lights are not available with Sodium {}", sodium);
            }
        }

        return state;
    }

    static State check(@Nullable Version sodium, ClassReader classes) {
        if (sodium == null) {
            return State.NO_SODIUM;
        }

        try {
            if (!VersionPredicate.parse(OLDEST).test(sodium)) {
                return State.OTHER_SODIUM;
            }

            for (var entry : MEMBERS.entrySet()) {
                ClassNode node = classes.read(entry.getKey());

                for (String member : entry.getValue()) {
                    if (!hasMember(node, member)) {
                        LOGGER.warn("(Lightwork lighting) This version of Sodium has no {} in {}", member, entry.getKey());
                        return State.OTHER_SODIUM;
                    }
                }
            }
        } catch (VersionParsingException problem) {
            throw new IllegalStateException(problem);
        } catch (Exception | LinkageError problem) {
            LOGGER.warn("(Lightwork lighting) Sodium's classes couldn't be read", problem);
            return State.OTHER_SODIUM;
        }

        return State.OPEN;
    }

    private static boolean hasMember(ClassNode node, String name) {
        return node.methods.stream().anyMatch(method -> method.name.equals(name)) || node.fields.stream().anyMatch(field -> field.name.equals(name));
    }
}
