package com.thenathe.litelights.api;

import net.minecraft.resources.Identifier;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/** The mod every module ships in, Lightwork: its id, its log and its namespace. */
public final class LiteLightsMod {
    public static final String MOD_ID = "lightwork";
    /**
     * The namespace of its assets, options and pipelines. The mod was called LiteLights until 2.0.0, and
     * resource packs and saved settings know these by the old name, so it stays.
     */
    public static final String NAMESPACE = "litelights";
    public static final Logger LOG = LoggerFactory.getLogger("Lightwork");

    private LiteLightsMod() {
    }

    /** An id in the mod's namespace. */
    public static Identifier id(String path) {
        return Identifier.fromNamespaceAndPath(NAMESPACE, path);
    }
}
