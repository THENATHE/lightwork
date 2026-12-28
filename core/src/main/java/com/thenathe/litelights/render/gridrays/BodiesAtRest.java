package com.thenathe.litelights.render.gridrays;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Map;

/**
 * Which mobs have not moved for as long as a kept answer of a lamp's ray can be old ({@link MoversLately#FRAMES}).
 *
 * <p>With Shadow refresh an answer is kept for a round of it, but not where the ray passes a mob, as the mob may have
 * walked on. One that has stood still for all of that time is no reason to ask again: what was found then is what would
 * be found now. In a pen full of animals that is most of them at any moment.
 */
final class BodiesAtRest {
    /** For each body seen in the frame before, by where all of its boxes were, in how many frames in a row it was there. */
    private Map<List<MoversLately.Place>, Integer> framesInPlace = new HashMap<>();
    private final Map<MoverBoxes.Body, Integer> latest = new IdentityHashMap<>();

    /** Once a frame: the bodies relative to a corner, which is a block of the world. */
    void add(List<MoverBoxes.Body> bodies, int cornerX, int cornerY, int cornerZ) {
        Map<List<MoversLately.Place>, Integer> now = new HashMap<>();
        latest.clear();
        for (MoverBoxes.Body body : bodies) {
            List<MoversLately.Place> places = new ArrayList<>(body.parts().size() + 1);
            places.add(MoversLately.Place.of(body.whole(), cornerX, cornerY, cornerZ));
            for (MoverBoxes.Box part : body.parts()) {
                places.add(MoversLately.Place.of(part, cornerX, cornerY, cornerZ));
            }
            int frames = Math.min(framesInPlace.getOrDefault(places, 0) + 1, MoversLately.FRAMES);
            now.put(places, frames);
            latest.put(body, frames);
        }
        framesInPlace = now;
    }

    /** Of a body that the latest frame was given. */
    boolean hasMoved(MoverBoxes.Body body) {
        return latest.getOrDefault(body, 0) < MoversLately.FRAMES;
    }

    void clear() {
        framesInPlace.clear();
        latest.clear();
    }
}
