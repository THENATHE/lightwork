package com.thenathe.litelights.render.feature.particles;

import com.mojang.blaze3d.vertex.VertexConsumer;
import com.thenathe.litelights.render.feature.particles.SizedSprites.Picture;
import com.thenathe.litelights.render.feature.water.splash.WaterParticleSprites;
import java.lang.reflect.Proxy;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Set;
import java.util.stream.Collectors;
import org.joml.Matrix4f;
import org.joml.Quaternionf;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** Particles are drawn in whole pixels of the packs' size, from a picture with exactly that many. */
class ParticleGridTest {
    private static final double CAMERA_X = 1203.37;
    private static final double CAMERA_Y = 70.61;
    private static final double CAMERA_Z = -845.18;
    private static final SizedSprites.Pictures FILES = new SizedSprites.Pictures(ParticleSpriteFiles::read);

    @AfterEach
    void vanillaAgain() {
        ParticleGrid.use(new ParticleGrid(16, 16));
    }

    @ParameterizedTest
    @ValueSource(ints = {8, 16, 24, 32, 48, 64, 100, 128, 256, 512})
    void everyKindsPixelsAreWholeTexelsAndItsSizesWholePixels(int texels) {
        ParticleGrid grid = new ParticleGrid(texels, 16);
        for (ParticleKind kind : ParticleKind.all()) {
            int own = grid.texels(kind);
            assertEquals(kind.onWater ? 16 : texels, own);
            float wide = grid.pixel(kind) * own;
            assertEquals(Math.round(wide), wide, 1.0e-3f, kind.name);
            assertTrue(Math.round(wide) >= 1, kind.name);
            for (int picture = 0; picture < grid.pictures(kind); picture++) {
                assertTrue(grid.pictureWidth(kind, picture) <= ParticleGrid.MOST_ACROSS, kind.name);
                assertEquals(grid.pictureWidth(kind, picture) * grid.pixel(kind), 2.0f * grid.halfWidth(kind, picture), 1.0e-5f);
                assertEquals(picture, grid.picture(kind, grid.halfHeight(kind, picture)), kind.name);
            }
            float largest = (kind.member == null ? kind : kind.member).largest;
            assertTrue(largest > 0.0f, kind.name + " has no largest size");
            if (kind.shape != ParticleKind.Shape.STREAK) {
                for (float size = largest; size > grid.pixel(kind); size *= 0.8f) {
                    assertEquals(size, grid.halfWidth(kind, grid.picture(kind, size)), 0.26f * grid.pixel(kind), kind.name);
                }
            }
        }
    }

    @Test
    void aFinerPackShowsFinerParticles() {
        float vanilla = new ParticleGrid(16, 16).pixel(ParticleKind.SNOW);
        assertEquals(1.0f / 16.0f, vanilla);
        assertEquals(1.0f / 32.0f, new ParticleGrid(32, 16).pixel(ParticleKind.SNOW));
        assertEquals(1.0f / 64.0f, new ParticleGrid(64, 16).pixel(ParticleKind.SNOW));
        assertEquals(1.0f / 64.0f, new ParticleGrid(256, 16).pixel(ParticleKind.SNOW), "past 64 they stay as fine as at 64");
        assertEquals(1.0f / 32.0f, new ParticleGrid(16, 32).pixel(ParticleKind.RAIN_RIPPLE), "on the water by the water");
        assertEquals(1.0f / 16.0f, new ParticleGrid(16, 32).pixel(ParticleKind.SNOW));
    }

    @ParameterizedTest
    @ValueSource(ints = {8, 16, 24, 32, 64, 256})
    void everyPictureHasAPixelForEachOfItsParticlesAndShowsSomething(int texels) {
        ParticleGrid grid = new ParticleGrid(texels, texels);
        for (ParticleKind kind : ParticleKind.all()) {
            for (int size = 0; size < grid.pictures(kind); size++) {
                for (int frame = 0; frame < kind.sprites.size(); frame++) {
                    String name = kind.name + " frame " + frame + " size " + size + " at " + texels;
                    Picture picture = SizedSprites.picture(grid, kind, size, frame, FILES);
                    assertNotNull(picture, name);
                    if (kind.groupSize == 1) {
                        assertEquals(grid.pictureWidth(kind, size), picture.width(), name);
                        assertEquals(grid.pictureHeight(kind, size), picture.height(), name);
                    } else {
                        DropGroupLayout layout = grid.layout(kind, frame, size);
                        assertEquals(layout.columns, picture.width(), name);
                        assertEquals(layout.rows, picture.height(), name);
                        for (int member = 0; member < layout.size(); member++) {
                            assertTrue(layout.column[member] >= 0 && layout.column[member] + layout.spriteColumns <= layout.columns, name);
                            assertTrue(layout.row[member] >= 0 && layout.row[member] + layout.spriteRows <= layout.rows, name);
                        }
                    }
                    assertTrue(Arrays.stream(picture.argb()).anyMatch(color -> color >>> 24 > 0), name + " is empty");
                }
            }
        }
    }

    @Test
    void aPictureOfFewerPixelsIsAsSolidAndAHardOneStaysHard() {
        // A disc eight pixels across without soft edges.
        int[] disc = new int[64];
        for (int i = 0; i < 64; i++) {
            disc[i] = Math.hypot(i % 8 - 3.5, i / 8 - 3.5) < 4.0 ? 0xC0FFFFFF : 0;
        }
        for (int across = 1; across < 8; across++) {
            Picture small = SizedSprites.resize(new Picture(disc, 8, 8), across, across);
            Set<Integer> alphas = Arrays.stream(small.argb()).map(color -> color >>> 24).boxed().collect(Collectors.toSet());
            assertTrue(alphas.contains(0xC0) && Set.of(0, 0xC0).containsAll(alphas), across + ": " + alphas);
        }
        Picture large = SizedSprites.resize(new Picture(disc, 8, 8), 24, 24);
        for (int i = 0; i < large.argb().length; i++) {
            assertEquals(disc[i / 24 / 3 * 8 + i % 24 / 3], large.argb()[i], "each pixel three wide and three high");
        }
    }

    @ParameterizedTest
    @ValueSource(ints = {16, 24, 32, 64, 256})
    void ripplesAndWallStreaksLieOnTheTexels(int texels) {
        ParticleGrid.use(new ParticleGrid(texels, texels));
        for (ParticleKind kind : new ParticleKind[] {ParticleKind.RAIN_RIPPLE, ParticleKind.WALL_STREAK}) {
            int seen = 0;
            for (int i = 0; i < 60; i++) {
                ParticleState state = new ParticleState(1);
                state.append(kind, CAMERA_X + 0.3 * Math.sin(i), CAMERA_Y - 0.7 + 0.013 * i, CAMERA_Z - 3.0 + 0.21 * Math.cos(1.7 * i),
                    0.0f, kind == ParticleKind.WALL_STREAK ? -0.05f : 0.0f, 0.0f, 0.02f + 0.004f * i, 200, -1, 0xF000F0, i);
                for (float[] vertex : drawn(state)) {
                    seen++;
                    if (kind == ParticleKind.RAIN_RIPPLE) {
                        assertOnGrid(vertex[0] + CAMERA_X, texels, "a ripple's side");
                        assertOnGrid(vertex[2] + CAMERA_Z, texels, "a ripple's side");
                    } else {
                        assertOnGrid(vertex[1] + CAMERA_Y, texels, "a wall streak's end");
                    }
                }
            }
            assertTrue(seen > 100, kind.name + " was drawn: " + seen);
        }
    }

    private static void assertOnGrid(double coordinate, int texels, String what) {
        double place = coordinate * texels;
        assertEquals(Math.rint(place), place, 0.01, what + " at " + coordinate);
    }

    private static List<float[]> drawn(ParticleState state) {
        ParticleSprites sprites = new ParticleSprites();
        sprites.useStandInsForTests();
        ParticleRenderer renderer = new ParticleRenderer(sprites);
        renderer.cullListOff = true;
        Quaternionf ahead = new Quaternionf();
        Matrix4f view = new Matrix4f().perspective((float) Math.toRadians(90.0f), 1.0f, 0.05f, 1024.0f);
        renderer.prepare(state, CAMERA_X, CAMERA_Y, CAMERA_Z, ahead, view, 1.0f, ParticleBudget.unscaled(), 0.0f);
        ParticleBatch batch = new ParticleBatch();
        renderer.walkEveryParticle(batch, new int[state.count]);
        List<float[]> vertices = new ArrayList<>();
        VertexConsumer recorder = (VertexConsumer) Proxy.newProxyInstance(ParticleGridTest.class.getClassLoader(), new Class<?>[] {VertexConsumer.class},
            (proxy, method, arguments) -> {
                if (method.getName().equals("addVertex") && arguments.length == 3) {
                    vertices.add(new float[] {(float) arguments[0], (float) arguments[1], (float) arguments[2]});
                }
                return proxy;
            });
        batch.layers().forEach(layer -> batch.buildLayer(layer, recorder));
        return vertices;
    }

    @Test
    void theAdvancedSplashKeepsItsPixelsWhereverTheyAreWholeTexels() {
        WaterParticleSprites.Set ring = WaterParticleSprites.Set.SQUARE_RING;
        assertEquals(88, ring.across(88, 16));
        assertEquals(88, ring.across(88, 32));
        assertEquals(88, ring.across(88, 256));
        assertEquals(176, ring.across(176, 32), "a pack's own finer art");
        assertEquals(88, ring.across(176, 16), "too fine for the water");
        assertEquals(132, ring.across(88, 24), "5.5 blocks of 24");
        assertEquals(44, ring.across(88, 8));
        assertEquals(138, ring.across(88, 100), "four texels to a pixel");
    }
}
