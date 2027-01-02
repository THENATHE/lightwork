package com.thenathe.lightwork.engine.client;

import com.google.gson.JsonParseException;
import com.google.gson.JsonParser;
import com.mojang.blaze3d.pipeline.RenderTarget;
import com.mojang.serialization.JsonOps;
import com.thenathe.lightwork.engine.core.Counter;
import com.thenathe.lightwork.engine.core.Optimization;
import java.io.IOException;
import java.io.Reader;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.function.UnaryOperator;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.PostChain;
import net.minecraft.client.renderer.PostChainConfig;
import net.minecraft.client.renderer.Projection;
import net.minecraft.client.renderer.ProjectionMatrixBuffer;
import net.minecraft.client.renderer.ShaderManager;
import net.minecraft.client.renderer.UniformValue;
import net.minecraft.resources.Identifier;
import net.minecraft.server.packs.resources.Resource;
import org.joml.Vector2f;
import org.joml.Vector4f;
import org.jspecify.annotations.Nullable;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * The menu blur and the outline of glowing entities, worked out on a picture of half the width and height and then stretched.
 * Made from the game's own shaders, and only if a resource pack hasn't changed the order of their steps.
 */
public final class HalfPostEffects {
    private static final Logger LOGGER = LoggerFactory.getLogger("Lightwork engine");
    private static final Identifier OUTLINE = Identifier.withDefaultNamespace("entity_outline");
    private static final Identifier SWAP = Identifier.withDefaultNamespace("swap");
    private static final Identifier FIRST = Identifier.fromNamespaceAndPath("lightwork", "half_first");
    private static final Identifier SECOND = Identifier.fromNamespaceAndPath("lightwork", "half_second");

    private static final Identifier BOX_BLUR = Identifier.withDefaultNamespace("post/box_blur");
    private static final Identifier SOBEL = Identifier.withDefaultNamespace("post/entity_sobel");
    private static final Identifier OUTLINE_BLUR = Identifier.withDefaultNamespace("post/entity_outline_box_blur");
    private static final Identifier BLIT = Identifier.withDefaultNamespace("post/blit");

    public static final HalfPostEffects MENU_BLUR = new HalfPostEffects(ClientRows.LOWRES_BLUR, HalfPostEffects::halfBlur);
    public static final HalfPostEffects GLOW_OUTLINE = new HalfPostEffects(ClientRows.HALF_OUTLINE, HalfPostEffects::halfOutline);

    private final Optimization row;
    private final UnaryOperator<@Nullable PostChainConfig> halve;
    private final Counter uses;
    private final Projection projection = new Projection();
    private @Nullable ProjectionMatrixBuffer projectionBuffer;

    /** The game's own effect that {@link #half} was made from. The game makes a new one when resources are loaded again. */
    private @Nullable PostChain source;
    private @Nullable PostChainConfig config;
    private @Nullable PostChain half;
    private int width;
    private int height;

    private HalfPostEffects(Optimization row, UnaryOperator<@Nullable PostChainConfig> halve) {
        this.row = row;
        this.halve = halve;
        this.uses = Counter.of(row.id() + ".uses");
    }

    /** The effect to use for a picture of this size. {@code vanilla} if it has to stay as it is. */
    public @Nullable PostChain standIn(@Nullable PostChain vanilla, Set<Identifier> targets, RenderTarget picture) {
        if (vanilla == null || !row.isActive()) {
            close();
            return vanilla;
        }
        if (vanilla != source) {
            close();
            source = vanilla;
            config = halve.apply(read(vanilla.id()));
        }
        if (config == null) {
            return vanilla;
        }
        if (half == null || picture.width != width || picture.height != height) {
            load(vanilla.id(), targets, picture.width, picture.height);
        }
        uses.add();
        return half == null ? vanilla : half;
    }

    private void load(Identifier id, Set<Identifier> targets, int newWidth, int newHeight) {
        if (half != null) {
            half.close();
            half = null;
        }
        width = newWidth;
        height = newHeight;
        var target = new PostChainConfig.InternalTarget(Optional.of((width + 1) / 2), Optional.of((height + 1) / 2), false, 0);
        if (projectionBuffer == null) {
            projectionBuffer = new ProjectionMatrixBuffer("Half size effect");
            projection.setupOrtho(0.1f, 1000.0f, width, height, false);
        }
        try {
            half = PostChain.load(new PostChainConfig(Map.of(FIRST, target, SECOND, target), config.passes()), Minecraft.getInstance().getTextureManager(),
                    targets, Identifier.fromNamespaceAndPath("lightwork", "half_" + id.getPath()), projection, projectionBuffer);
        } catch (ShaderManager.CompilationException problem) {
            row.fail(problem.getMessage());
        }
    }

    private static @Nullable PostChainConfig read(Identifier id) {
        Optional<Resource> file = Minecraft.getInstance().getResourceManager().getResource(id.withPath(path -> "post_effect/" + path + ".json"));
        if (file.isEmpty()) {
            return null;
        }
        try (Reader reader = file.get().openAsReader()) {
            return PostChainConfig.CODEC.parse(JsonOps.INSTANCE, JsonParser.parseReader(reader)).result().orElse(null);
        } catch (IOException | JsonParseException problem) {
            LOGGER.warn("Couldn't read the effect {}", id, problem);
            return null;
        }
    }

    /** Before the graphics device goes away. */
    public static void closeAll() {
        for (HalfPostEffects effect : List.of(MENU_BLUR, GLOW_OUTLINE)) {
            effect.close();
            if (effect.projectionBuffer != null) {
                effect.projectionBuffer.close();
                effect.projectionBuffer = null;
            }
        }
    }

    private void close() {
        if (half != null) {
            half.close();
        }
        half = null;
        source = null;
        config = null;
    }

    /** The targets are left open, as they depend on the size of the picture. */
    static @Nullable PostChainConfig halfBlur(@Nullable PostChainConfig vanilla) {
        Identifier main = PostChain.MAIN_TARGET_ID;
        if (!hasSteps(vanilla, List.of(BOX_BLUR, BOX_BLUR, BOX_BLUR, BOX_BLUR, BOX_BLUR, BOX_BLUR), main, SWAP, main, SWAP, main, SWAP, main)) {
            return null;
        }
        List<PostChainConfig.Pass> passes = new ArrayList<>();
        for (int i = 0; i < vanilla.passes().size(); i++) {
            PostChainConfig.Pass pass = vanilla.passes().get(i);
            // the first reads the full picture, so its steps stay as long as they are
            passes.add(change(pass, i == 0 ? main : i % 2 == 0 ? SECOND : FIRST, i % 2 == 0 ? FIRST : SECOND, i > 0));
        }
        passes.add(stretch(passes.getFirst(), SECOND, main));
        return new PostChainConfig(Map.of(), passes);
    }

    static @Nullable PostChainConfig halfOutline(@Nullable PostChainConfig vanilla) {
        if (!hasSteps(vanilla, List.of(SOBEL, OUTLINE_BLUR, OUTLINE_BLUR, BLIT), OUTLINE, SWAP, OUTLINE, SWAP, OUTLINE)) {
            return null;
        }
        List<PostChainConfig.Pass> steps = vanilla.passes();
        return new PostChainConfig(Map.of(), List.of(change(steps.get(0), OUTLINE, FIRST, false), change(steps.get(1), FIRST, SECOND, true),
                change(steps.get(2), SECOND, FIRST, true), change(steps.get(3), FIRST, OUTLINE, false)));
    }

    /** {@code targets} starts with what the first step reads, and then has what each one writes, which the next one reads. */
    private static boolean hasSteps(@Nullable PostChainConfig config, List<Identifier> shaders, Identifier... targets) {
        if (config == null || !config.internalTargets().keySet().equals(Set.of(SWAP)) || config.passes().size() != shaders.size()) {
            return false;
        }
        for (int i = 0; i < shaders.size(); i++) {
            PostChainConfig.Pass pass = config.passes().get(i);
            if (!pass.fragmentShaderId().equals(shaders.get(i)) || !pass.outputTarget().equals(targets[i + 1]) || pass.inputs().size() != 1
                    || !(pass.inputs().getFirst() instanceof PostChainConfig.TargetInput input) || !input.targetId().equals(targets[i])) {
                return false;
            }
        }
        return true;
    }

    private static PostChainConfig.Pass change(PostChainConfig.Pass pass, Identifier from, Identifier to, boolean isShorter) {
        List<PostChainConfig.Input> inputs = List.of(new PostChainConfig.TargetInput(pass.inputs().getFirst().samplerName(), from, false, true));
        Map<String, List<UniformValue>> uniforms = isShorter ? shorten(pass.uniforms()) : pass.uniforms();
        return new PostChainConfig.Pass(pass.vertexShaderId(), pass.fragmentShaderId(), inputs, to, uniforms);
    }

    /** A step on the small picture is as wide as two on the large one. The only pair of numbers is the direction. */
    private static Map<String, List<UniformValue>> shorten(Map<String, List<UniformValue>> uniforms) {
        Map<String, List<UniformValue>> shorter = new HashMap<>();
        uniforms.forEach((block, values) -> shorter.put(block, values.stream()
                .map(value -> value instanceof UniformValue.Vec2Uniform(var direction)
                        ? new UniformValue.Vec2Uniform(new Vector2f(direction).mul(0.5f)) : value)
                .toList()));
        return shorter;
    }

    private static PostChainConfig.Pass stretch(PostChainConfig.Pass like, Identifier from, Identifier to) {
        return new PostChainConfig.Pass(like.vertexShaderId(), BLIT, List.of(new PostChainConfig.TargetInput("In", from, false, true)), to,
                Map.of("BlitConfig", List.of(new UniformValue.Vec4Uniform(new Vector4f(1)))));
    }
}
