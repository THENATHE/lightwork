package com.thenathe.lightwork.api;

import net.minecraft.resources.Identifier;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/** The mod every module ships in, Lightwork: its id, its log and its namespace. */
public final class LightworkMod {
    public static final String MOD_ID = "lightwork";
    /**
     * The namespace of its assets, pipelines and packets. Up to 2.2.3 there were three, and resource packs made
     * for those are still read ({@link FormerNames}).
     */
    public static final String NAMESPACE = "lightwork";
    public static final Logger LOG = LoggerFactory.getLogger("Lightwork");

    private LightworkMod() {
    }

    /** An id in the mod's namespace. */
    public static Identifier id(String path) {
        return Identifier.fromNamespaceAndPath(NAMESPACE, path);
    }
}
