package com.thenathe.lightwork.lighting;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.mojang.datafixers.util.Either;
import com.mojang.serialization.Codec;
import com.mojang.serialization.DataResult;
import com.mojang.serialization.JsonOps;
import com.thenathe.lightwork.lighting.render.SubtleLightFalloff;
import com.thenathe.lightwork.lighting.storage.RaytracedLight;
import com.thenathe.lightwork.lighting.util.StateFunction;
import java.util.Collections;
import java.util.IdentityHashMap;
import java.util.Map;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
import net.minecraft.util.ARGB;
import net.minecraft.util.ExtraCodecs;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import org.joml.Vector3f;
import org.joml.Vector3fc;

public interface BlockLightType {
    Codec<Integer> intColorCodec = Codec.either(ExtraCodecs.STRING_RGB_COLOR, ExtraCodecs.RGB_COLOR_CODEC).xmap(Either::unwrap, Either::left);

    Codec<Vector3f> colorCodec = intColorCodec.xmap(ARGB::vector3fFromRGB24, color -> ARGB.colorFromFloat(0f, color.x, color.y, color.z));

    /** Where in its block a light is. */
    Codec<Vector3fc> offsetCodec = ExtraCodecs.VECTOR3F.validate(offset -> {
        if (isFraction(offset.x()) && isFraction(offset.y()) && isFraction(offset.z())) {
            return DataResult.success(offset);
        }

        return DataResult.error(() -> "Offset must be in range [0, 1], got " + offset);
    });

    void beginLoading();

    /** Removes the fields it knows from {@code json}. */
    void load(Identifier id, JsonObject json);

    void finishLoading();

    private static boolean isFraction(float value) {
        return value >= 0f && value <= 1f;
    }

    private static <T> StateFunction<T> takeField(JsonObject json, String field, Codec<T> codec, StateDefinition<Block, BlockState> states, T defaultValue) {
        JsonElement value = json.remove(field);
        return value == null ? new StateFunction<>(defaultValue) : decode(value, codec, states);
    }

    private static <T> StateFunction<T> takeColor(JsonObject json, Identifier id, Codec<T> codec, StateDefinition<Block, BlockState> states) {
        JsonElement value = json.remove("color");

        if (value == null) {
            throw new NullPointerException("Block light " + id + " does not specify a color");
        }

        return decode(value, codec, states);
    }

    private static <T> StateFunction<T> decode(JsonElement value, Codec<T> codec, StateDefinition<Block, BlockState> states) {
        return StateFunction.codec(codec, states).decode(JsonOps.INSTANCE, value).getOrThrow(IllegalStateException::new).getFirst();
    }

    final class Raytraced implements BlockLightType {
        public static final Raytraced INSTANCE = new Raytraced();

        public static final Identifier id = Identifier.fromNamespaceAndPath(Lighting.MOD_ID, "raytraced");
        private static final Codec<Float> radiusCodec = Codec.floatRange(0f, RaytracedLight.MAX_LIGHT_RADIUS);

        private static Map<BlockState, Info> loading = new IdentityHashMap<>();
        // replaced as a whole, chunk builder threads read it at any time
        public static volatile Map<BlockState, Info> registry = Collections.emptyMap();

        private Raytraced() {
        }

        @Override
        public void beginLoading() {
            loading = new IdentityHashMap<>();
        }

        @Override
        public void finishLoading() {
            registry = loading;
        }

        @Override
        public void load(Identifier id, JsonObject json) {
            var key = ResourceKey.create(Registries.BLOCK, id);
            BuiltInRegistries.BLOCK.get(key).ifPresent(block -> {
                var states = block.value().getStateDefinition();
                var color = takeColor(json, id, colorCodec, states);
                var brightness = takeField(json, "brightness", Codec.FLOAT, states, 1f);
                var radius = takeField(json, "radius", radiusCodec, states, 16f);
                var enabled = takeField(json, "enabled", Codec.BOOL, states, true);
                var offset = takeField(json, "offset", offsetCodec, states, new Vector3f(0.5f));
                var flicker = takeField(json, "flicker", Codec.FLOAT, states, 0f);

                for (BlockState state : states.getPossibleStates()) {
                    if (enabled.invoke(state)) {
                        loading.put(state, new Info(
                                color.invoke(state).mul(brightness.invoke(state), new Vector3f()),
                                radius.invoke(state),
                                offset.invoke(state),
                                flicker.invoke(state)
                        ));
                    }
                }
            });
        }

        /** {@code flicker} is how much the brightness changes over time, as a fraction of it. */
        public record Info(Vector3fc color, float radius, Vector3fc offset, float flicker) {
        }
    }

    final class Subtle implements BlockLightType {
        public static final Subtle INSTANCE = new Subtle();

        public static final Identifier id = Identifier.fromNamespaceAndPath(Lighting.MOD_ID, "subtle");
        /** The most a file can ask for. */
        public static final float MAX_BRIGHTNESS = 4f;
        /** Glows from every side of its block, instead of from one point in it. */
        private static final int WHOLE_BLOCK = 0;
        private static final int ROUND = 1;

        private static final Codec<Float> fractionCodec = Codec.floatRange(0f, 1f);
        private static final Codec<Float> brightnessCodec = Codec.floatRange(0f, MAX_BRIGHTNESS);
        private static final Codec<Integer> shapeCodec = Codec.intRange(WHOLE_BLOCK, ROUND);

        private static Map<BlockState, Info> loading = new IdentityHashMap<>();
        // replaced as a whole, chunk builder threads read it at any time
        public static volatile Map<BlockState, Info> registry = Collections.emptyMap();

        private Subtle() {
        }

        @Override
        public void beginLoading() {
            loading = new IdentityHashMap<>();
        }

        @Override
        public void finishLoading() {
            registry = loading;
        }

        @Override
        public void load(Identifier id, JsonObject json) {
            var key = ResourceKey.create(Registries.BLOCK, id);
            BuiltInRegistries.BLOCK.get(key).ifPresent(block -> {
                var states = block.value().getStateDefinition();
                var color = takeColor(json, id, intColorCodec, states);
                var brightness = takeField(json, "brightness", brightnessCodec, states, 1f);
                var enabled = takeField(json, "enabled", Codec.BOOL, states, true);
                var flicker = takeField(json, "flicker", fractionCodec, states, 0f);
                var offset = takeField(json, "offset", offsetCodec, states, new Vector3f(0.5f));
                var shape = takeField(json, "shape", shapeCodec, states, ROUND);

                for (BlockState state : states.getPossibleStates()) {
                    if (enabled.invoke(state)) {
                        loading.put(state, Info.of(
                                color.invoke(state),
                                brightness.invoke(state),
                                flicker.invoke(state),
                                SubtleLightFalloff.of(offset.invoke(state), shape.invoke(state) == WHOLE_BLOCK)
                        ));
                    }
                }
            });
        }

        /**
         * {@code color} is as bright as the light, or as a color can be. {@code gain} is how many times brighter it asked to be
         * and is 1 for most, more of it is left around such a light. {@code flicker} is how much the brightness changes over
         * time, as a fraction of it.
         */
        public record Info(int color, float gain, float flicker, SubtleLightFalloff falloff) {
            static Info of(int color, float brightness, float flicker, SubtleLightFalloff falloff) {
                int strongest = Math.max(Math.max(ARGB.red(color), ARGB.green(color)), ARGB.blue(color));
                float most = strongest == 0 ? 1f : 255f / strongest;
                float shown = Math.min(brightness, most);
                int shownColor = shown <= 1f ? ARGB.multiply(color, ARGB.gray(shown)) : ARGB.scaleRGB(color, shown);
                return new Info(shownColor, Math.max(brightness / most, 1f), flicker, falloff);
            }

            /** How much of the color is left at one of the {@link SubtleLightFalloff#BLOCKS}, from 0 to 1. */
            public float strengthAt(int index) {
                return Math.min(falloff.strengthAt(index) * gain, 1f);
            }
        }
    }
}
