package com.thenathe.litelights.render.gridrays;

import com.thenathe.litelights.api.GridRays;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import net.minecraft.client.Minecraft;
import net.minecraft.client.model.HumanoidModel;
import net.minecraft.client.model.EntityModel;
import net.minecraft.client.model.QuadrupedModel;
import net.minecraft.client.model.VillagerLikeModel;
import net.minecraft.client.model.animal.equine.AbstractEquineModel;
import net.minecraft.client.model.animal.feline.AbstractFelineModel;
import net.minecraft.client.model.animal.fox.FoxModel;
import net.minecraft.client.model.animal.golem.IronGolemModel;
import net.minecraft.client.model.animal.llama.LlamaModel;
import net.minecraft.client.model.animal.wolf.WolfModel;
import net.minecraft.client.model.monster.illager.IllagerModel;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.entity.LivingEntityRenderer;
import net.minecraft.core.BlockPos;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Pose;
import net.minecraft.world.entity.item.FallingBlockEntity;
import net.minecraft.world.entity.item.PrimedTnt;
import net.minecraft.world.entity.vehicle.VehicleEntity;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

/**
 * Picks what casts a shadow as a box: mobs, players, armour stands, falling blocks, boats and carts. Items on the
 * ground, arrows and the like keep whatever round shadow the game gives them.
 *
 * <p>The mobs near the camera whose model walks upright or on four legs get a few boxes in the shape of one
 * ({@link MoverShapes}); everything else and everything further away is the one box the game gives it.
 */
public final class Movers {
    /** Further away than this a mob's shadow is too small on screen to tell its shape. */
    private static final double SHAPES_WITHIN = 40.0;
    /** {@code -Dlitelights.gridrays.mobShapes=false} leaves every mob one box, for comparing. */
    private static final boolean SHAPES = !"false".equals(System.getProperty("litelights.gridrays.mobShapes"));

    private record Found(MoverBoxes.Body body, double distanceSquared) {
    }

    private Movers() {
    }

    public static boolean casts(Entity entity) {
        boolean hasBox = entity instanceof LivingEntity || entity instanceof FallingBlockEntity
            || entity instanceof VehicleEntity || entity instanceof PrimedTnt;
        return hasBox && !entity.isInvisible() && !entity.isSpectator();
    }

    /** The boxes within {@code reach} blocks of the camera where they are drawn in this frame, nearest first. */
    public static List<MoverBoxes.Body> collect(ClientLevel level, Vec3 camera, float partialTicks, double reach) {
        BlockPos corner = BlockPos.containing(camera);
        List<Found> found = new ArrayList<>();
        for (Entity entity : level.entitiesForRendering()) {
            if (!casts(entity)) {
                continue;
            }
            Vec3 drawnAt = entity.getPosition(partialTicks);
            double distanceSquared = drawnAt.distanceToSqr(camera);
            if (distanceSquared > reach * reach) {
                continue;
            }
            GridRays.addBoxed(entity.getType());
            AABB box = entity.getBoundingBox().move(drawnAt.subtract(entity.position())).move(-corner.getX(), -corner.getY(), -corner.getZ());
            MoverBoxes.Box whole = new MoverBoxes.Box((float) box.minX, (float) box.minY, (float) box.minZ,
                (float) box.maxX, (float) box.maxY, (float) box.maxZ);
            boolean isNear = SHAPES && distanceSquared < SHAPES_WITHIN * SHAPES_WITHIN;
            found.add(new Found(new MoverBoxes.Body(whole, isNear ? partsOf(entity, whole, partialTicks) : List.of()), distanceSquared));
        }
        found.sort(Comparator.comparingDouble(Found::distanceSquared));
        return found.stream().map(Found::body).toList();
    }

    /** The boxes that follow a mob's shape, or none for one that stays the box the game gives it. */
    private static List<MoverBoxes.Box> partsOf(Entity entity, MoverBoxes.Box whole, float partialTicks) {
        if (!(entity instanceof LivingEntity living) || living.isSleeping() || living.isFallFlying() || living.isVisuallySwimming()
                || living.getPose() != Pose.STANDING && living.getPose() != Pose.CROUCHING) {
            return List.of();
        }
        if (!(Minecraft.getInstance().getEntityRenderDispatcher().getRenderer(living) instanceof LivingEntityRenderer<?, ?, ?> renderer)) {
            return List.of();
        }
        float bodyYaw = Mth.rotLerp(partialTicks, living.yBodyRotO, living.yBodyRot);
        EntityModel<?> model = renderer.getModel();
        if (model instanceof HumanoidModel<?> || model instanceof VillagerLikeModel<?> || model instanceof IllagerModel<?>
                || model instanceof IronGolemModel) {
            return MoverShapes.upright(whole, bodyYaw);
        }
        boolean walksOnFour = model instanceof QuadrupedModel<?> || model instanceof AbstractEquineModel<?> || model instanceof WolfModel
            || model instanceof AbstractFelineModel<?> || model instanceof FoxModel || model instanceof LlamaModel;
        return walksOnFour ? MoverShapes.fourLegged(whole, bodyYaw) : List.of();
    }
}
