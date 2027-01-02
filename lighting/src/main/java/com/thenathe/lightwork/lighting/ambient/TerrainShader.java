package com.thenathe.lightwork.lighting.ambient;

import com.mojang.logging.LogUtils;
import java.util.Collection;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import org.slf4j.Logger;

/**
 * Whether terrain is drawn with a shader that {@link AmbientTerrain} knows: Sodium's, which it patches, or Lightwork's, which
 * has a hook for it. Drawing with one of those in place of another mod's would take that mod's look away, so its two effects
 * are off then.
 *
 * <p>The config screen reads this too, so nothing here needs a graphics device.
 */
public final class TerrainShader {
    private static final Logger LOGGER = LogUtils.getLogger();

    static final Identifier SODIUM = Identifier.fromNamespaceAndPath("sodium", "blocks/block_layer_opaque");
    static final Identifier LIGHTWORK = Identifier.fromNamespaceAndPath("lightwork", "sodium/block_layer_opaque");

    private static String owner;
    private static String reportedOwner;
    /** Whether the version of the shader with the effects didn't work. Shaders are looked up on other threads as well. */
    private static volatile boolean isBroken;

    private TerrainShader() {
    }

    /** The id of the other mod, null if there is none. Only known once terrain was drawn. */
    static String owner() {
        return owner;
    }

    static boolean isBroken() {
        return isBroken;
    }

    static void setBroken(boolean broken) {
        isBroken = broken;
    }

    private static String ownerName() {
        return FabricLoader.getInstance().getModContainer(owner).map(mod -> mod.getMetadata().getName()).orElse(owner);
    }

    /** Takes the shaders of a pipeline that Sodium is about to draw with. */
    static void follow(Collection<Identifier> shaders) {
        String found = null;

        for (Identifier shader : shaders) {
            if (!shader.equals(SODIUM) && !shader.equals(LIGHTWORK)) {
                found = shader.getNamespace();
                break;
            }
        }

        owner = found;
    }

    /** For when one of the effects is turned on. Says it once for each mod. */
    static void reportOwner() {
        if (owner != null && !owner.equals(reportedOwner)) {
            reportedOwner = owner;
            LOGGER.warn("(Lightwork lighting) Smooth vanilla light and global illumination are not available, {} draws terrain with a shader of its own", ownerName());
        }
    }

    /** For the config screen, null if both effects can be used. */
    public static Component unavailableReason() {
        if (owner != null) {
            return Component.translatable("lightwork.lighting.unavailable.terrain_shader", ownerName());
        }

        return isBroken ? Component.translatable("lightwork.lighting.unavailable.terrain_failed") : null;
    }
}
