package com.thenathe.vibrancyvulkanized.dynamic;

import com.thenathe.litelights.api.MovingLights;
import com.thenathe.litelights.api.ShadowDepth;
import com.thenathe.vibrancyvulkanized.VibrancySettings;
import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.util.LightCoordsUtil;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;

/**
 * What is needed besides the light of a lamp for moving lights that are drawn here, see {@link DynamicLight#isOwn}. A lamp in
 * the world is in the game's own light as well. These aren't, so terrain gets that part from the shader, in the shadows of the
 * light, and everything else by its light coordinates.
 *
 * <p>Only so many lights can cast shadows ({@link DynamicLights#MOST}). Whatever glows past that number still shines, however
 * many there are, see {@link Shiner}.
 */
public final class OwnLights {
    private static final int LEVEL = 16;
    private static final int BRIGHTEST = 240;
    /** Around the levels that a torch gives, this power of a change in brightness is that in level. */
    private static final double LEVEL_OF_BRIGHTNESS = 0.4;
    private static List<DynamicLight> lights = List.of();
    private static List<Shiner> shiners = List.of();
    private static ShownLights shown = ShownLights.NONE;

    private OwnLights() {
    }

    /** Once their places for this frame are known, and before anything asks for its light. {@code all} has the lights that cast shadows as well. */
    static void show(List<DynamicLight> casting, List<Shiner> all) {
        lights = List.copyOf(casting);
        shiners = List.copyOf(all);
        shown = shiners.isEmpty() ? ShownLights.NONE : shown.with(shiners);
        ShownLights inThisFrame = shown;
        MovingLights.show(shiners.isEmpty() ? null : (coords, x, y, z) -> atLeast(coords, inThisFrame.levelAt(x, y, z)));
    }

    /** Everything that glows and is drawn here, the ones with shadows first. */
    public static List<Shiner> shiners() {
        return shiners;
    }

    /** Which of the {@link #shiners} reach a place, by their number in that list. */
    public static ShownLights shown() {
        return shown;
    }

    /** Once a tick, to follow what is in the way of the light on mobs and the like. */
    static void tick(Level level) {
        for (DynamicLight light : lights) {
            light.tickSight(level);
        }
    }

    /** The light coordinates of an entity. Walls keep the light away from all of it, as it is as bright all over. */
    public static int lightCoords(Entity entity, Vec3 place, int coords) {
        float level = 0.0F;

        for (DynamicLight light : lights) {
            float reached = light.shownLevelAt(place);

            // whoever carries it is always in it
            if (reached > level) {
                level = Math.max(level, light.entityId == entity.getId() ? reached : reached * withShade(light, light.sightOf(entity, place)));
            }
        }

        return atLeast(coords, Math.max(level, shown.unshadowedLevelAt(place.x, place.y, place.z)));
    }

    /** The same for a chest, a sign or the like. */
    public static int lightCoords(Level world, BlockPos pos, int coords) {
        if (shiners.isEmpty()) {
            return coords;
        }

        Vec3 place = Vec3.atCenterOf(pos);
        float level = 0.0F;

        for (DynamicLight light : lights) {
            float reached = light.shownLevelAt(place);

            if (reached > level) {
                level = Math.max(level, reached * withShade(light, light.sightOf(world, pos, place)));
            }
        }

        return atLeast(coords, Math.max(level, shown.unshadowedLevelAt(place.x, place.y, place.z)));
    }

    /** What is left of the level in the shadow of the light, as on the ground around it. */
    private static float withShade(DynamicLight light, float sight) {
        float kept = 1.0F - ShadowDepth.forExtraDarkness(VibrancySettings.extraShadowDarkness) * VibrancySettings.shadowDarkness;
        float inShade = (float) Math.pow(kept, LEVEL_OF_BRIGHTNESS) * light.goingAround();
        return Math.max(sight, inShade);
    }

    static int atLeast(int coords, float level) {
        int block = Math.min(Math.round(level * LEVEL), BRIGHTEST);
        return block <= LightCoordsUtil.smoothBlock(coords) ? coords : LightCoordsUtil.smoothPack(block, LightCoordsUtil.smoothSky(coords));
    }

    static void close() {
        show(List.of(), List.of());
    }
}
