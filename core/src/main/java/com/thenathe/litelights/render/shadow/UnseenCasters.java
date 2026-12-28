package com.thenathe.litelights.render.shadow;

import com.thenathe.litelights.api.EntityVisibility;
import com.thenathe.litelights.api.ShadowsInView;
import it.unimi.dsi.fastutil.ints.IntOpenHashSet;
import it.unimi.dsi.fastutil.ints.IntSet;
import net.minecraft.client.Camera;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.culling.Frustum;
import net.minecraft.core.BlockPos;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.LightLayer;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import org.joml.Matrix4f;
import org.joml.Vector3f;
import org.joml.Vector3fc;
import org.jspecify.annotations.Nullable;

/**
 * The entities next to the picture whose shadow in the sun or moon falls into it. Hardware rays meet a mob as the game drew
 * it, so the game has to draw these as well, which outside of the picture costs little more than building their models.
 * Grid rays need none of this: the boxes of mobs are in the grid whether the game draws them or not.
 *
 * <p>Asked while the game picks the entities of a frame, before that frame's light is worked out, so this goes by where the
 * shadows were in the last frame.
 */
public final class UnseenCasters {
    /** How far casters may sit in front of or behind the camera along the light, in blocks. */
    private static final float DEPTH_RADIUS = 192.0f;

    private final ShadowsInView view = new ShadowsInView();
    private final Matrix4f viewProjection = new Matrix4f();
    private final Vector3f toLight = new Vector3f();
    private final IntSet found = new IntOpenHashSet();
    private Vec3 camera = Vec3.ZERO;
    private double mapReach;
    private boolean active;

    public UnseenCasters() {
        EntityVisibility.drawnForShadowsBy(found::contains);
    }

    /** {@code light} is where the shadows of mobs come from, null while there are none, and {@code reach} how far away there are any. */
    public void begin(Camera camera, @Nullable Vector3fc light, double reach) {
        found.clear();
        active = light != null;
        if (active) {
            this.camera = camera.position();
            toLight.set(light);
            mapReach = reach;
            view.look(camera.getViewRotationProjectionMatrix(viewProjection), this.camera);
        }
    }

    /** Whether the game should draw an entity that it left out. Not if that is for the section it is in, which may not be there yet. */
    public boolean wants(Entity entity, Frustum frustum, float partialTick) {
        if (!active || !EntityVisibility.castsShadowUnseen(entity, camera)) {
            return false;
        }
        AABB box = entity.getInterpolatedBoundingBox(partialTick).inflate(0.5);
        if (frustum.isVisible(box) || !isInMap(box, camera, toLight, mapReach) || !view.seesSunShadow(box, toLight, DEPTH_RADIUS)
            || !isUnderSky(entity)) {
            return false;
        }
        found.add(entity.getId());
        return true;
    }

    /** Whether any of its shadow comes as close to the camera as mobs cast shadows. */
    static boolean isInMap(AABB box, Vec3 camera, Vector3fc toLight, double mapReach) {
        Vec3 way = box.getCenter().subtract(camera);
        double alongLight = way.x * toLight.x() + way.y * toLight.y() + way.z * toLight.z();
        double reach = mapReach + Math.sqrt(box.getXsize() * box.getXsize() + box.getYsize() * box.getYsize() + box.getZsize() * box.getZsize()) / 2.0;
        return way.lengthSqr() - alongLight * alongLight <= reach * reach && Math.abs(alongLight) <= DEPTH_RADIUS + reach;
    }

    /** In a cave there may be a hundred of them that no sun ever gets to. */
    private static boolean isUnderSky(Entity entity) {
        return Minecraft.getInstance().level.getBrightness(LightLayer.SKY, BlockPos.containing(entity.getEyePosition())) > 0;
    }
}
