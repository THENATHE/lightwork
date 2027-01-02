package com.thenathe.lightwork.api;

import com.google.gson.JsonElement;
import java.util.Collection;
import java.util.Map;
import java.util.function.Supplier;
import net.minecraft.client.gui.screens.Screen;
import org.jspecify.annotations.Nullable;

/**
 * The settings of light and shadows as the lighting module's renderer knows them: under the ids they had in its
 * own file, although the player now sets them in the one list in core. A value here is what that list
 * comes to, so several of these may depend on one choice there, and changing one changes that choice.
 *
 * <p>Values are what the lighting module's file had: true or false, a number, or the name of a choice.
 */
public interface LightSettings {
    /** Parts of the renderer the device may not be able to run, whose state shows on their rows. */
    enum Part { RAY_TRACING, RAY_TRACED_SUN, RAY_TRACED_MOBS, BOUNCED_LIGHT, RAY_TRACED_BOUNCED_LIGHT, SMOOTH_LIGHT, HELD_LIGHTS, SHINE, RELIEF, RELIEF_EDGES }

    /** How a part does. Texts are translation keys or plain text. */
    sealed interface PartState {
        PartState READY = new Ready();

        record Ready() implements PartState {
        }

        record Unavailable(String reason) implements PartState {
        }

        /** It is on, but does nothing until the player changes something else, which the reason names. */
        record NotWorking(String reason) implements PartState {
        }

        /** It is on, but only works once the game has been started again. */
        record RestartNeeded(String text) implements PartState {
        }

        record Failed(String reason, Runnable retry) implements PartState {
        }
    }

    /**
     * What settings that are shared by both renderers are at. The lighting module had none of its own for these.
     *
     * @param shadowDarkness how dark shadows are, 0 to 1
     * @param extraDarkness  how much darker than the game's own light shadows get
     * @param sunReach       how far from the camera, in blocks, the sun and moon cast shadows
     * @param sunlightColour how much of the sky's colours sunlight has, 1 being the usual amount
     * @param mobsInSun      whether mobs cast shadows from the sun and moon
     * @param mobsByTorches  whether they do from lamps
     */
    record SharedShadows(float shadowDarkness, float extraDarkness, int sunReach, float sunlightColour, boolean mobsInSun,
                         boolean mobsByTorches) {
    }

    /** What is in effect, or null for an id core has no setting for and that was never changed. */
    @Nullable JsonElement value(String id);

    /** What it would be with every setting at its default on this device, or null for an id core has no setting for. */
    @Nullable JsonElement defaultValue(String id);

    SharedShadows sharedShadows();

    /** Changes settings and saves them; null goes back to the default. */
    void change(Map<String, @Nullable JsonElement> changes);

    /** The settings screen of the whole mod, open on the page for light and shadows. */
    Screen screen(@Nullable Screen parent);

    /** Runs {@code listener} after any of these changed, on the thread that changed it. */
    void onChange(Runnable listener);

    /** Has the rows of a part show its state, asked for whenever they are drawn. */
    void report(Part part, Supplier<PartState> state);

    /**
     * Says that the renderer can't run in this game although Sodium is there, with the translation key or text of
     * why. Its rows say so and the settings come to what they do without it.
     */
    void cannotRun(String reason);

    /**
     * Says which ids the renderer reads. Rows that were listed ahead of it can be used once every id they
     * stand for is among them.
     */
    void reads(Collection<String> ids);

    /** Makes a row that was listed ahead of its feature one that can be used. Takes its id in core's list. */
    void built(String rowId);
}
