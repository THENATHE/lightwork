package com.thenathe.litelights.render.feature.shapes;

import com.mojang.blaze3d.platform.NativeImage;
import com.thenathe.litelights.LiteLightsClient;
import java.io.IOException;
import java.io.InputStream;
import java.util.Map;
import java.util.Optional;
import java.util.concurrent.ConcurrentHashMap;
import net.minecraft.client.Minecraft;
import net.minecraft.resources.Identifier;
import net.minecraft.server.packs.resources.Resource;
import org.jspecify.annotations.Nullable;

/**
 * The {@link TexelMask} of every texture that a shape was made from, read from the resource packs in use when it is first
 * needed and forgotten when they are loaded again. Any thread.
 */
public final class TexelMasks {
    private static final Map<Identifier, Optional<TexelMask>> fromPacks = new ConcurrentHashMap<>();
    /** Skins, which are no files of a resource pack and stay when those are loaded again. */
    private static final Map<Identifier, TexelMask> fromElsewhere = new ConcurrentHashMap<>();

    private TexelMasks() {
    }

    /** Of a whole texture file, such as {@code textures/entity/sheep/sheep_wool.png}. Null if there is none that can be read. */
    public static @Nullable TexelMask of(Identifier texture) {
        TexelMask handedOver = fromElsewhere.get(texture);
        return handedOver != null ? handedOver : fromPacks.computeIfAbsent(texture, name -> Optional.ofNullable(read(name, 0, 0))).orElse(null);
    }

    /** Of a sprite, by its name without folder and ending. {@code width} and {@code height} are of one frame. */
    public static @Nullable TexelMask ofSprite(Identifier sprite, int width, int height) {
        Identifier texture = sprite.withPath(path -> "textures/" + path + ".png");
        return fromPacks.computeIfAbsent(texture, name -> Optional.ofNullable(read(name, width, height))).orElse(null);
    }

    /** A picture that didn't come from a resource pack, while it is still in main memory. */
    public static void put(Identifier texture, NativeImage image) {
        fromElsewhere.put(texture, TexelMask.of(image.getPixels(), image.getWidth(), image.getWidth(), image.getHeight()));
    }

    /** Whether everything there is to know about the texture is known, also that it has no file. */
    static boolean isFromPacks(Identifier texture) {
        return fromPacks.getOrDefault(texture, Optional.empty()).isPresent() || Minecraft.getInstance().getResourceManager().getResource(texture).isPresent();
    }

    static void forgetPacks() {
        fromPacks.clear();
    }

    private static @Nullable TexelMask read(Identifier texture, int width, int height) {
        Optional<Resource> resource = Minecraft.getInstance().getResourceManager().getResource(texture);
        if (resource.isEmpty()) {
            return null;
        }
        try (InputStream stream = resource.get().open(); NativeImage image = NativeImage.read(stream)) {
            int frameWidth = width > 0 ? width : image.getWidth();
            int frameHeight = height > 0 ? height : image.getHeight();
            if (image.getWidth() < frameWidth || image.getHeight() < frameHeight) {
                return null;
            }
            return TexelMask.of(image.getPixels(), image.getWidth(), frameWidth, frameHeight);
        } catch (IOException | RuntimeException unreadable) {
            LiteLightsClient.LOG.warn("3D details: couldn't read {}, so what it is on stays flat", texture, unreadable);
            return null;
        }
    }
}
