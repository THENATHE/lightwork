package com.thenathe.litelights.render.feature.particles;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.mojang.blaze3d.vertex.VertexConsumer;
import com.thenathe.litelights.render.RenderSettings;
import com.thenathe.litelights.render.RenderSettings.WeatherDensity;
import com.thenathe.litelights.render.feature.skyfog.StormAtmosphere;
import com.thenathe.litelights.render.feature.weather.WeatherParticles;
import com.thenathe.litelights.render.feature.weather.Wind;
import java.io.IOException;
import java.lang.reflect.Field;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.client.particle.SingleQuadParticle;
import org.joml.Matrix4f;
import org.joml.Quaternionf;
import org.joml.Vector4f;
import org.junit.jupiter.api.Assumptions;
import org.junit.jupiter.api.Test;

/**
 * What Group distant drops and flakes saves, without a game: rain, a thunderstorm, snow and a blizzard
 * over flat land at every density, singly and in groups, standing and walking. Counts what is alive
 * and drawn, the drops and flakes those stand for, and the pixels their quads cover at 1920 by 1080.
 * "Shaded" adds what a card works out beside a quad's edge, as it shades in blocks of two by two pixels.
 * The table is made only with -Plitelights.particles.probe=true and goes to build/drop-groups-probe.txt.
 */
class DropGroupsProbe {
    private static final int SETTLE = 300;
    private static final int SAMPLES = 20;
    private static final int TICKS_APART = 10;

    private record Weather(String name, byte fall, float thunder, float blizzard) {
    }

    @Test
    void probe() throws IOException, ReflectiveOperationException {
        Assumptions.assumeTrue(Boolean.getBoolean("litelights.particles.probe"));
        List<String> lines = new ArrayList<>();
        lines.add(String.format("%-12s %-7s %-8s %-7s %9s %9s %9s %9s %11s %11s", "weather", "density", "moving", "groups",
            "alive", "in all", "drawn", "in all", "pixels", "shaded"));
        for (Weather weather : List.of(new Weather("rain", ColumnGrid.PRECIPITATION_RAIN, 0.0f, 0.0f),
                new Weather("thunderstorm", ColumnGrid.PRECIPITATION_RAIN, 1.0f, 0.0f),
                new Weather("snow", ColumnGrid.PRECIPITATION_SNOW, 0.0f, 0.0f),
                new Weather("blizzard", ColumnGrid.PRECIPITATION_SNOW, 1.0f, 1.0f))) {
            for (float speed : new float[] {0.0f, 0.216f}) {
                for (WeatherDensity density : WeatherDensity.values()) {
                    lines.add(measure(weather, density, false, speed));
                    if (density.dropsPerQuad > 1) {
                        lines.add(measure(weather, density, true, speed));
                    }
                }
            }
        }
        Files.write(Path.of("build/drop-groups-probe.txt"), lines);
    }

    /** Always run: grouping changes how many particles there are, not how much falls. */
    @Test
    void asMuchFallsInGroupsAsSingly() throws ReflectiveOperationException {
        for (Weather weather : List.of(new Weather("rain", ColumnGrid.PRECIPITATION_RAIN, 0.0f, 0.0f),
                new Weather("snow", ColumnGrid.PRECIPITATION_SNOW, 0.0f, 0.0f))) {
            double[] singly = sums(weather, WeatherDensity.DENSE, false, 0.0f);
            double[] grouped = sums(weather, WeatherDensity.DENSE, true, 0.0f);
            assertEquals(singly[0], singly[1], "nothing in groups with them off");
            assertEquals(1.0, grouped[1] / singly[1], 0.04, weather.name + ": drops in all");
            assertTrue(grouped[0] < 0.55 * singly[0], weather.name + ": " + grouped[0] + " particles against " + singly[0]);
        }
    }

    private static String measure(Weather weather, WeatherDensity density, boolean grouped, float speed) throws ReflectiveOperationException {
        double[] sums = sums(weather, density, grouped, speed);
        return String.format("%-12s %-7s %-8s %-7s %9.0f %9.0f %9.0f %9.0f %11.0f %11.0f", weather.name, density.name().toLowerCase(),
            speed > 0.0f ? "walking" : "standing", grouped ? "on" : "off", sums[0] / SAMPLES, sums[1] / SAMPLES, sums[2] / SAMPLES,
            sums[3] / SAMPLES, sums[4] / SAMPLES, sums[5] / SAMPLES);
    }

    /** Alive, the drops those are, drawn, the drops those are, pixels and shaded pixels, added up over the samples. */
    private static double[] sums(Weather weather, WeatherDensity density, boolean grouped, float speed) throws ReflectiveOperationException {
        RenderSettings.Weather d = RenderSettings.Weather.DEFAULTS;
        RenderSettings.Weather settings = new RenderSettings.Weather(d.precipitation(), density, d.rainMist(), d.driftingSand(),
            d.sandDrifts(), d.sandstorms(), d.stormAtmosphere(), d.polarLights(), d.meteorNights(), d.farFireworks(), d.distance(),
            d.distanceFill(), d.rainDrips(), d.wallStreaks(), d.glass(), d.storms(), d.puddles(), d.rainbows(), d.snowyLeaves(),
            d.visualSnow(), grouped);
        ParticleSprites sprites = new ParticleSprites();
        sprites.useStandInsForTests(new DropGroupSprites.Pictures(ParticleSpriteFiles::read));
        ParticleRenderer renderer = new ParticleRenderer(sprites);
        Surroundings s = new Surroundings();
        RenderSettings all = RenderSettings.DEFAULTS;
        s.settings = withWeather(all, settings);
        s.cameraY = 65.62;
        s.rain = 1.0f;
        s.thunder = weather.thunder;
        s.overworldSky = true;
        s.weatherAllowed = true;
        s.random.setSeed(5L);
        Field blizzard = StormAtmosphere.class.getDeclaredField("blizzard");
        blizzard.setAccessible(true);
        blizzard.setFloat(s.storm, weather.blizzard);
        ColumnGrid grid = new ColumnGrid();
        SpawnQueue queue = new SpawnQueue();
        float[] caps = ParticleBudget.unscaled();
        ParticleReach.capScales(settings, all.particles(), caps);
        int cap = ParticleBudget.totalCap(RenderSettings.ParticleDensity.FULL, caps);
        ParticleState now = new ParticleState(cap);
        ParticleState next = new ParticleState(cap);
        Simulation.Inputs inputs = new Simulation.Inputs();
        inputs.cap = cap;
        inputs.keepGroups = grouped;
        double[] sums = new double[6];
        for (int tick = 0; tick < SETTLE + SAMPLES * TICKS_APART; tick++) {
            s.cameraZ += speed;
            grid.fillFlatForTests(s.cameraX, s.cameraZ, 64, (x, z) -> weather.fall);
            Wind.sample(9L, 6000L + tick, 6000L + tick, Wind.stormStrength(s.rain, s.thunder, 0.0f, weather.blizzard), s.wind);
            queue.begin(RenderSettings.ParticleDensity.FULL, caps, now.categoryCounts, now.count);
            queue.camera(s.cameraX, s.cameraZ, true);
            WeatherParticles.spawn(s, queue, grid);
            inputs.cameraX = s.cameraX;
            inputs.cameraY = s.cameraY;
            inputs.cameraZ = s.cameraZ;
            inputs.windX = s.wind[0];
            inputs.windZ = s.wind[1];
            Simulation.step(now, next, queue, grid, inputs);
            ParticleState stepped = next;
            next = now;
            now = stepped;
            if (tick >= SETTLE && tick % TICKS_APART == 0) {
                sample(now, renderer, s, sums);
            }
        }
        blizzard.setFloat(s.storm, 0.0f);
        return sums;
    }

    private static RenderSettings withWeather(RenderSettings settings, RenderSettings.Weather weather) throws ReflectiveOperationException {
        var parts = RenderSettings.class.getRecordComponents();
        Class<?>[] types = new Class<?>[parts.length];
        Object[] values = new Object[parts.length];
        for (int i = 0; i < parts.length; i++) {
            types[i] = parts[i].getType();
            values[i] = types[i] == RenderSettings.Weather.class ? weather : parts[i].getAccessor().invoke(settings);
        }
        return RenderSettings.class.getDeclaredConstructor(types).newInstance(values);
    }

    private static boolean falling(ParticleKind kind) {
        return kind == ParticleKind.RAIN || kind == ParticleKind.SNOW || kind.groupSize > 1;
    }

    private static void sample(ParticleState state, ParticleRenderer renderer, Surroundings s, double[] sums) {
        for (int i = 0; i < state.count; i++) {
            ParticleKind kind = ParticleKind.byId(state.kind[i]);
            sums[0]++;
            sums[1] += kind.groupSize;
        }
        Quaternionf ahead = new Quaternionf().rotationYXZ((float) Math.PI, 0.0f, 0.0f);
        Matrix4f viewProjection = new Matrix4f().perspective((float) Math.toRadians(70.0f), 16.0f / 9.0f, 0.05f, 1024.0f)
            .mul(new Matrix4f().rotation(new Quaternionf(ahead).conjugate()));
        renderer.prepare(state, s.cameraX, s.cameraY, s.cameraZ, ahead, viewProjection, 0.5f, false, ParticleBudget.unscaled(), 0.0f);
        ParticleBatch batch = new ParticleBatch();
        int[] drawn = new int[state.count];
        int count = renderer.walkEveryParticle(batch, drawn);
        for (int i = 0; i < count; i++) {
            sums[2]++;
            sums[3] += ParticleKind.byId(state.kind[drawn[i]]).groupSize;
        }
        Pixels pixels = new Pixels(viewProjection);
        for (SingleQuadParticle.Layer layer : batch.layers()) {
            batch.buildLayer(layer, pixels);
        }
        sums[4] += pixels.covered;
        sums[5] += pixels.shaded;
    }

    /** Adds up the size on screen of every quad it is given. */
    private static final class Pixels implements VertexConsumer {
        private final Matrix4f viewProjection;
        private final float[] cornerX = new float[4];
        private final float[] cornerY = new float[4];
        private int corner;
        private boolean behind;
        double covered;
        double shaded;

        Pixels(Matrix4f viewProjection) {
            this.viewProjection = viewProjection;
        }

        @Override
        public VertexConsumer addVertex(float x, float y, float z) {
            Vector4f clip = viewProjection.transform(new Vector4f(x, y, z, 1.0f));
            behind |= clip.w < 0.05f;
            cornerX[corner] = (clip.x / clip.w * 0.5f + 0.5f) * 1920.0f;
            cornerY[corner] = (clip.y / clip.w * 0.5f + 0.5f) * 1080.0f;
            if (++corner == 4) {
                corner = 0;
                add();
                behind = false;
            }
            return this;
        }

        private void add() {
            float middleX = (cornerX[0] + cornerX[2]) * 0.5f;
            float middleY = (cornerY[0] + cornerY[2]) * 0.5f;
            if (behind || middleX < 0.0f || middleX > 1920.0f || middleY < 0.0f || middleY > 1080.0f) {
                return;
            }
            double width = Math.hypot(cornerX[1] - cornerX[2], cornerY[1] - cornerY[2]);
            double height = Math.hypot(cornerX[0] - cornerX[1], cornerY[0] - cornerY[1]);
            covered += width * height;
            shaded += (width + 2.0) * (height + 2.0);
        }

        @Override
        public VertexConsumer setColor(int red, int green, int blue, int alpha) {
            return this;
        }

        @Override
        public VertexConsumer setColor(int color) {
            return this;
        }

        @Override
        public VertexConsumer setUv(float u, float v) {
            return this;
        }

        @Override
        public VertexConsumer setUv1(int u, int v) {
            return this;
        }

        @Override
        public VertexConsumer setUv2(int u, int v) {
            return this;
        }

        @Override
        public VertexConsumer setUv3(float u, float v) {
            return this;
        }

        @Override
        public VertexConsumer setNormal(float x, float y, float z) {
            return this;
        }

        @Override
        public VertexConsumer setLineWidth(float width) {
            return this;
        }
    }
}
