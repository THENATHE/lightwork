package com.thenathe.lightwork.config;

import com.google.gson.JsonObject;
import com.thenathe.lightwork.LightworkClient;

/**
 * The effects of a Vibrancy that was installed beside LiteLights but switched off. The mod looks as it
 * did there, and General offers to turn them on until the player does or doesn't want to be asked again.
 */
public final class FormerLighting {
    /** The module in the settings file with the option values the effects had. */
    static final String MODULE = "former_lighting";

    private FormerLighting() {
    }

    /** Whether there are such effects that haven't been asked for or dismissed yet. */
    public static boolean isWaiting() {
        return LightworkConfig.hasModule(MODULE);
    }

    /** Sets the options to what they were in Vibrancy, and saves. */
    public static void turnOn() {
        JsonObject values = LightworkConfig.module(MODULE).deepCopy();
        OptionRegistry registry = LightworkConfig.registry();
        values.entrySet().forEach(entry -> {
            Option<?> option = registry.get(entry.getKey());
            if (option == null) {
                return;
            }
            try {
                registry.chooseStored(option, entry.getValue());
            } catch (IllegalArgumentException unreadable) {
                LightworkClient.LOG.warn("Couldn't turn on {} as it was in Vibrancy: {}", option.id(), unreadable.getMessage());
            }
        });
        dismiss();
    }

    /** Leaves everything as it is and stops asking. */
    public static void dismiss() {
        LightworkConfig.file().removeModule(MODULE);
        LightworkConfig.save();
    }
}
