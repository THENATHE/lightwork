package com.thenathe.litelights.render.feature.particles;

import java.awt.image.BufferedImage;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.file.Path;
import java.util.Optional;
import javax.imageio.ImageIO;

/** LiteLights' own particle sprites, read from the source folder for tests, which have no resource manager. */
final class ParticleSpriteFiles {
    private static final Path FOLDER = Path.of("src/main/resources/assets/litelights/textures/particle");

    private ParticleSpriteFiles() {
    }

    static Optional<DropGroupSprites.Picture> read(String name) {
        try {
            BufferedImage image = ImageIO.read(FOLDER.resolve(name + ".png").toFile());
            int width = image.getWidth();
            int height = image.getHeight();
            return Optional.of(new DropGroupSprites.Picture(image.getRGB(0, 0, width, height, null, 0, width), width, height));
        } catch (IOException unreadable) {
            throw new UncheckedIOException(unreadable);
        }
    }
}
