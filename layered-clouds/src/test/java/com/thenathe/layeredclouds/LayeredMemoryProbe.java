package com.thenathe.layeredclouds;

import static org.junit.jupiter.api.Assumptions.assumeTrue;

import com.sun.management.ThreadMXBean;
import java.lang.management.ManagementFactory;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.concurrent.ForkJoinPool;
import org.junit.jupiter.api.Test;

/**
 * How much memory the builds of a few minutes of sky ask for, printed when asked for ({@code -Playeredclouds.probe=true}):
 * the first build of a world, a still camera in fair weather, a flight, rain closing in, a passing thunderstorm and a
 * changed setting, at the default reach on three workers. Each line ends in a hash of everything the builds hold, so two
 * versions of the library can be held against each other: the same hash is the same sky, face for face.
 */
class LayeredMemoryProbe {
    private static final ThreadMXBean THREADS = (ThreadMXBean) ManagementFactory.getThreadMXBean();
    private static final int BUILDS = 20;
    private static final LayeredWeather OVERCAST = LayeredWeather.of(1.0f, 0.6f, List.of());

    @Test
    void memory() {
        assumeTrue(Boolean.getBoolean("layeredclouds.probe"));
        // Once to warm up, as code that isn't compiled yet makes objects that compiled code does without.
        new Scenes(false).run();
        new Scenes(true).run();
    }

    /** What the n-th build of a scene is asked for. */
    private interface Moments {
        LayeredBuilder.Request at(long number);
    }

    private static final class Scenes {
        private final boolean prints;
        private final ForkJoinPool pool = new ForkJoinPool(3);
        private final LayeredBuilder builder = new LayeredBuilder(pool);
        private long number;

        Scenes(boolean prints) {
            this.prints = prints;
        }

        void run() {
            FairClouds puffed = FairClouds.ONE_NINE_DEFAULTS;
            scene("first build", 1, build -> request(LayeredWeather.CLEAR, 0.0, puffed, true));
            scene("standing, fair", BUILDS, build -> request(LayeredWeather.CLEAR, build * 0.5, puffed, false));
            scene("flying, fair", BUILDS, build -> request(LayeredWeather.CLEAR, 10.0 + build * 96.0, puffed, false));
            scene("rain closing in", BUILDS, build -> request(LayeredWeather.of((build + 1.0f) / BUILDS, 0.6f, List.of()), 1_930.0, puffed, false));
            scene("standing, overcast", BUILDS, build -> request(OVERCAST, 1_930.0 + build * 0.5, puffed, false));
            scene("passing thunderstorm", BUILDS, build -> request(LayeredFieldTest.storm(build * 60.0, 400.0, 2_000.0, true), 1_930.0, puffed, false));
            scene("rounded shapes", 1, build -> request(LayeredWeather.CLEAR, 1_930.0, FairClouds.ONE_FOUR_DEFAULTS, false));
            scene("rounded, flying", BUILDS, build -> request(LayeredWeather.CLEAR, 1_930.0 + build * 96.0, FairClouds.ONE_FOUR_DEFAULTS, false));
            pool.shutdown();
        }

        private LayeredBuilder.Request request(LayeredWeather weather, double x, FairClouds fair, boolean afresh) {
            return new LayeredBuilder.Request(9L, 4, weather, x, 0.0, 8_192.0, number++, afresh, true, fair, LayeredChunks.DEFAULT_DETAIL, -90.0);
        }

        private void scene(String name, int builds, Moments moments) {
            List<Long> bytes = new ArrayList<>();
            List<Long> nanos = new ArrayList<>();
            long hash = 0L;
            for (int build = 0; build < builds; build++) {
                LayeredBuilder.Request request = moments.at(build);
                long before = allocated();
                long started = System.nanoTime();
                LayeredBuild made = builder.build(request);
                nanos.add(System.nanoTime() - started);
                bytes.add(allocated() - before);
                hash = LayeredNoise.hash(hash, hashOf(made));
                if (made.changed()) {
                    // As a renderer does once it has drawn one from its own buffer.
                    builder.takeBack(made);
                }
            }
            bytes.sort(null);
            nanos.sort(null);
            if (prints) {
                System.out.printf("%-22s %3d builds: %8.1f KB a build, %8.1f KB at most, %7.1f ms; sky %016x%n", name, builds,
                    bytes.stream().mapToLong(Long::longValue).average().orElse(0.0) / 1024.0, bytes.getLast() / 1024.0,
                    nanos.get(nanos.size() / 2) / 1.0e6, hash);
            }
        }

        /** By the calling thread and the workers, which a build shares its chunks out over. */
        private long allocated() {
            return THREADS.getTotalThreadAllocatedBytes();
        }
    }

    private static int hashOf(int[] faces, int words) {
        int hash = 1;
        for (int word = 0; word < words; word++) {
            hash = 31 * hash + faces[word];
        }
        return hash;
    }

    private static long hashOf(LayeredBuild build) {
        long hash = LayeredNoise.hash(build.originX(), build.originZ(), hashOf(build.faces(), build.faceCount() * LayeredFaces.WORDS));
        hash = LayeredNoise.hash(hash, build.faceCount(), build.chunks().hashCode());
        for (LayeredBuild.Chunk chunk : build.chunks()) {
            ChunkVoxels voxels = (chunk.key().grid() == 0 ? build.nearLow() : build.nearUpper()).get(chunk.key());
            if (voxels != null) {
                hash = LayeredNoise.hash(hash, Arrays.hashCode(voxels.low), Arrays.hashCode(voxels.high));
                hash = LayeredNoise.hash(hash, Arrays.hashCode(voxels.storm));
            }
        }
        return LayeredNoise.hash(hash, build.shadow() == null ? 0 : Arrays.hashCode(build.shadow().light()), build.changed() ? 1 : 0);
    }
}
