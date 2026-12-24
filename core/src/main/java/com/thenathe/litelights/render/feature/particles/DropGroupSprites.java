package com.thenathe.litelights.render.feature.particles;

import com.mojang.blaze3d.platform.NativeImage;
import com.mojang.serialization.MapCodec;
import com.thenathe.litelights.LiteLightsClient;
import java.io.IOException;
import java.io.InputStream;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.function.Function;
import net.minecraft.client.renderer.texture.SpriteContents;
import net.minecraft.client.renderer.texture.atlas.SpriteSource;
import net.minecraft.client.resources.metadata.animation.AnimationMetadataSection;
import net.minecraft.client.resources.metadata.animation.FrameSize;
import net.minecraft.server.packs.resources.Resource;
import net.minecraft.server.packs.resources.ResourceManager;
import org.jspecify.annotations.Nullable;

/**
 * Makes the sprites of the groups ({@link DropGroups}) from the single drops' and flakes' while the
 * particle atlas is put together, so they follow a resource pack that changes those. An animated
 * sprite can't be put on a shared quad: its groups are left out, and the weather falls one by one.
 */
public final class DropGroupSprites implements SpriteSource {
    private final MapCodec<DropGroupSprites> codec = MapCodec.unit(this);

    /** A picture as colours in rows from the top, ARGB. */
    record Picture(int[] argb, int width, int height) {
    }

    @Override
    public void run(ResourceManager resources, Output output) {
        Pictures singles = new Pictures(resources);
        for (ParticleKind kind : ParticleKind.all()) {
            if (kind.groupSize == 1) {
                continue;
            }
            add(kind, kind.sprites, kind.member.sprites, singles, output);
            if (!kind.hdSprites.equals(kind.sprites)) {
                add(kind, kind.hdSprites, kind.member.hdSprites, singles, output);
            }
        }
    }

    private static void add(ParticleKind kind, List<String> names, List<String> members, Pictures singles, Output output) {
        for (int variant = 0; variant < names.size(); variant++) {
            Picture picture = compose(kind.layout(variant), members, singles);
            if (picture == null) {
                return;
            }
            var id = LiteLightsClient.id(names.get(variant));
            output.add(id, loader -> new SpriteContents(id, new FrameSize(picture.width, picture.height), image(picture)));
        }
    }

    private static NativeImage image(Picture picture) {
        NativeImage image = new NativeImage(picture.width, picture.height, false);
        for (int y = 0; y < picture.height; y++) {
            for (int x = 0; x < picture.width; x++) {
                image.setPixel(x, y, picture.argb[y * picture.width + x]);
            }
        }
        return image;
    }

    @Override
    public MapCodec<? extends SpriteSource> codec() {
        return codec;
    }

    /** One group's picture, or null if a member's sprite can't be used. */
    static @Nullable Picture compose(DropGroupLayout layout, List<String> members, Pictures singles) {
        int cellWidth = 1;
        int cellHeight = 1;
        List<Picture> pictures = new ArrayList<>();
        for (int frame : layout.frame) {
            Picture single = singles.get(members.get(frame));
            if (single == null) {
                return null;
            }
            // Fine enough for every member: a pack may mix sprites of several sizes.
            cellWidth = Math.max(cellWidth, Math.ceilDiv(single.width, layout.spriteColumns));
            cellHeight = Math.max(cellHeight, Math.ceilDiv(single.height, layout.spriteRows));
            pictures.add(single);
        }
        int width = layout.columns * cellWidth;
        int height = layout.rows * cellHeight;
        int[] argb = new int[width * height];
        for (int member = 0; member < layout.size(); member++) {
            draw(pictures.get(member), argb, width, layout.column[member] * cellWidth, layout.row[member] * cellHeight,
                layout.spriteColumns * cellWidth, layout.spriteRows * cellHeight);
        }
        return new Picture(argb, width, height);
    }

    /** Draws a sprite into part of a picture, stretched to it, leaving what is already there under its clear texels. */
    private static void draw(Picture sprite, int[] argb, int width, int left, int top, int spriteWidth, int spriteHeight) {
        for (int y = 0; y < spriteHeight; y++) {
            for (int x = 0; x < spriteWidth; x++) {
                int color = sprite.argb[y * sprite.height / spriteHeight * sprite.width + x * sprite.width / spriteWidth];
                if (color >>> 24 != 0) {
                    argb[(top + y) * width + left + x] = color;
                }
            }
        }
    }

    /** The single sprites, each read once. */
    static final class Pictures {
        private final Function<String, Optional<Picture>> reader;
        private final Map<String, Optional<Picture>> read = new HashMap<>();

        Pictures(ResourceManager resources) {
            this(name -> read(resources, name));
        }

        Pictures(Function<String, Optional<Picture>> reader) {
            this.reader = reader;
        }

        @Nullable Picture get(String name) {
            return read.computeIfAbsent(name, reader).orElse(null);
        }

        private static Optional<Picture> read(ResourceManager resources, String name) {
            Optional<Resource> resource = resources.getResource(LiteLightsClient.id("textures/particle/" + name + ".png"));
            if (resource.isEmpty()) {
                return Optional.empty();
            }
            try {
                if (resource.get().metadata().getSection(AnimationMetadataSection.TYPE).isPresent()) {
                    return Optional.empty();
                }
                try (InputStream stream = resource.get().open(); NativeImage image = NativeImage.read(stream)) {
                    return Optional.of(new Picture(image.getPixels(), image.getWidth(), image.getHeight()));
                }
            } catch (IOException | RuntimeException unreadable) {
                LiteLightsClient.LOG.warn("Couldn't read particle sprite {} to put several on one quad", name, unreadable);
                return Optional.empty();
            }
        }
    }
}
