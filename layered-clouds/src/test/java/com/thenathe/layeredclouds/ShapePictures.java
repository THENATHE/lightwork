package com.thenathe.layeredclouds;

import static org.junit.jupiter.api.Assumptions.assumeTrue;

import java.awt.Color;
import java.awt.Font;
import java.awt.Graphics2D;
import java.awt.image.BufferedImage;
import java.io.File;
import java.io.IOException;
import java.util.Arrays;
import java.util.List;
import java.util.Locale;
import javax.imageio.ImageIO;
import org.junit.jupiter.api.Test;

/**
 * Sheets of clouds with 1.4.0's rounded shapes beside the same draws with 1.9.0's puffed ones, only when asked for
 * ({@code -Playeredclouds.preview=<folder>}): each kind from the side and from below, as shaded boxes.
 */
class ShapePictures {
    private static final int CLOUDS = 5;
    private static final int WIDTH = 400;
    private static final int HEIGHT = 250;
    /** Where each cloud is seen from: the side, the ground and right underneath, as how far up or down the camera looks. */
    private static final double[] LOOKS = {-0.08, 0.45, 1.25};
    private static final String[] LOOK_NAMES = {"side", "ground", "underneath"};

    @Test
    void sheets() throws IOException {
        String folder = System.getProperty("layeredclouds.preview", "");
        assumeTrue(!folder.isBlank());
        draw(new File(folder), 0);
        drawForms(new File(folder));
    }

    /** Every form of the puffed fair-weather clouds, a row each. */
    static void drawForms(File folder) throws IOException {
        List<PuffForm> forms = Arrays.stream(PuffForm.values()).filter(form -> form != PuffForm.STORM).toList();
        BufferedImage sheet = new BufferedImage(WIDTH * CLOUDS, HEIGHT * forms.size(), BufferedImage.TYPE_INT_RGB);
        Graphics2D graphics = sheet.createGraphics();
        graphics.setColor(Color.WHITE);
        graphics.setFont(new Font(Font.SANS_SERIF, Font.BOLD, 15));
        for (int row = 0; row < forms.size(); row++) {
            List<LayeredBodies.Body> clouds = ShapeStatistics.ofForm(forms.get(row), CLOUDS);
            for (int cloud = 0; cloud < CLOUDS; cloud++) {
                LayeredBodies.Body body = clouds.get(cloud);
                graphics.drawImage(picture(body, 0.5 + cloud * 1.3, LOOKS[0], span(body)), cloud * WIDTH, row * HEIGHT, null);
            }
            graphics.drawString(forms.get(row).name(), 8, row * HEIGHT + 20);
        }
        graphics.dispose();
        ImageIO.write(sheet, "png", new File(folder, "forms-side.png"));
    }

    /** @param firstSeed the clouds are the first ones of each kind from this seed on */
    static void draw(File folder, int firstSeed) throws IOException {
        folder.mkdirs();
        for (ShapeStatistics.Kind kind : ShapeStatistics.Kind.values()) {
            for (int look = 0; look < LOOKS.length; look++) {
                BufferedImage sheet = new BufferedImage(WIDTH * CLOUDS, HEIGHT * 2, BufferedImage.TYPE_INT_RGB);
                Graphics2D graphics = sheet.createGraphics();
                int cloud = 0;
                for (int seed = firstSeed; cloud < CLOUDS; seed++) {
                    LayeredBodies.Body before = kind.body(FairClouds.ONE_FOUR_DEFAULTS, seed);
                    LayeredBodies.Body after = kind.body(FairClouds.ONE_NINE_DEFAULTS, seed);
                    if (before != null && after != null) {
                        double span = Math.max(span(before), span(after));
                        graphics.drawImage(picture(before, 0.5 + seed * 1.3, LOOKS[look], span), cloud * WIDTH, 0, null);
                        graphics.drawImage(picture(after, 0.5 + seed * 1.3, LOOKS[look], span), cloud * WIDTH, HEIGHT, null);
                        cloud++;
                    }
                }
                graphics.setColor(Color.WHITE);
                graphics.setFont(new Font(Font.SANS_SERIF, Font.BOLD, 15));
                graphics.drawString("Today (ONE_FOUR)", 8, 20);
                graphics.drawString("New (ONE_NINE)", 8, HEIGHT + 20);
                graphics.dispose();
                String name = kind.name().toLowerCase(Locale.ROOT).replace('_', '-') + "-" + LOOK_NAMES[look];
                ImageIO.write(sheet, "png", new File(folder, name + ".png"));
            }
        }
    }

    private static double span(LayeredBodies.Body body) {
        return Math.hypot(body.width(), body.depth()) * LayeredLevels.grid(0).cell();
    }

    /** A cloud from {@code up} radians under it, turned {@code yaw} round, both clouds of a pair from as far away. */
    private static BufferedImage picture(LayeredBodies.Body body, double yaw, double up, double span) {
        int cell = LayeredLevels.grid(0).cell();
        int[] tops = BodySurfaces.tops(body);
        int peak = 0;
        for (int top : tops) {
            peak = Math.max(peak, top);
        }
        double[] target = {body.width() * cell / 2.0, peak * LayeredLevels.STEP / 2.0, body.depth() * cell / 2.0};
        double away = span * 1.7;
        double[] eye = {target[0] + Math.cos(yaw) * Math.cos(up) * away, target[1] - Math.sin(up) * away,
            target[2] + Math.sin(yaw) * Math.cos(up) * away};
        return CloudCamera.of(body).picture(eye, target, 0.62, WIDTH, HEIGHT);
    }
}
