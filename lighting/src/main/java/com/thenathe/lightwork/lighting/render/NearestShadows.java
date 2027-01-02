package com.thenathe.lightwork.lighting.render;

import com.thenathe.lightwork.lighting.storage.RaytracedLight;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collection;
import java.util.List;
import net.caffeinemc.mods.sodium.client.render.viewport.CameraTransform;

/**
 * The lights that only cast shadows of all there are in the world, as far as they can matter. The Nether has thousands of
 * them in view, and what is past "Most torch shadows" casts none, so there is no reason to look at all of them in every frame.
 */
final class NearestShadows {
    /** Many of the nearest can be out of sight, and those are not counted. */
    private static final int SPARE = 2;
    /** How far the camera gets in blocks before the nearest are looked for again. Lights that come and go cost more than a few too many. */
    private static final double STEP = 8.0;

    private final List<RaytracedLight> all = new ArrayList<>();
    private List<RaytracedLight> before = List.of();
    private final List<RaytracedLight> nearest = new ArrayList<>();
    private double x;
    private double y;
    private double z;
    private int limit;

    void startFrame() {
        all.clear();
    }

    void add(Collection<RaytracedLight> lights) {
        // one by one, as a list copies what a map has before it takes it
        lights.forEach(all::add);
    }

    /** The same list every time, with other contents. {@code limit} is how many lights can cast shadows. */
    List<RaytracedLight> choose(CameraTransform camera, int limit) {
        if (all.size() <= limit * SPARE) {
            before = List.of();
            return all;
        }

        double moved = Math.max(Math.abs(camera.x - x), Math.max(Math.abs(camera.y - y), Math.abs(camera.z - z)));

        if (moved < STEP && this.limit == limit && before.equals(all)) {
            return nearest;
        }

        x = camera.x;
        y = camera.y;
        z = camera.z;
        this.limit = limit;
        before = new ArrayList<>(all);
        double[] distances = new double[all.size()];

        for (int index = 0; index < distances.length; index++) {
            RaytracedLight light = all.get(index);
            light.updateDistance(camera);
            distances[index] = light.distanceSquared;
        }

        Arrays.sort(distances);
        double farthest = distances[limit * SPARE - 1];
        nearest.clear();

        for (RaytracedLight light : all) {
            if (light.distanceSquared <= farthest) {
                nearest.add(light);
            }
        }

        return nearest;
    }

    void stop() {
        all.clear();
        nearest.clear();
        before = List.of();
    }
}
