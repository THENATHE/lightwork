package com.thenathe.lightwork.engine.culling;

import com.thenathe.lightwork.api.EntityVisibility;
import com.thenathe.lightwork.api.WorkNames;
import com.thenathe.lightwork.engine.core.Counter;
import it.unimi.dsi.fastutil.ints.IntSet;
import it.unimi.dsi.fastutil.ints.IntSets;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.tag.convention.v2.ConventionalEntityTypeTags;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.gizmos.GizmoStyle;
import net.minecraft.gizmos.Gizmos;
import net.minecraft.resources.Identifier;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.Leashable;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.boss.enderdragon.EnderDragon;
import net.minecraft.world.entity.boss.wither.WitherBoss;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.Vec3;
import org.jspecify.annotations.Nullable;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * Leaves out some of the mobs in a crowd that is far away. They live on as before and can still be hit. Everything that
 * draws mobs or their shadows hears of it through {@link EntityVisibility}. All of this runs on the render thread, and
 * who is left out only changes in a tick, never within a frame.
 */
final class DensityCulling {
    private static final Logger LOGGER = LoggerFactory.getLogger("Lightwork engine");
    private static final Counter HIDDEN = Counter.of("culling.density.hidden");
    private static final Counter CONSIDERED = Counter.of("culling.density.considered");
    private static final GizmoStyle OUTLINE = GizmoStyle.stroke(0xFFFF5555);

    private static DensityPlan plan = new DensityPlan();
    private static DensityTiers tiers = DensityTiers.parse("");
    private static Set<EntityType<?>> excluded = Set.of();
    private static IntSet hidden = IntSets.EMPTY_SET;
    private static @Nullable ClientLevel level;
    private static int ticksLeft;

    private DensityCulling() {
    }

    static void start() {
        EntityVisibility.hideBy(entityId -> hidden.contains(entityId));
        CullingRows.DENSITY.onActiveChange(DensityCulling::readSettings);
        CullingRows.DENSITY.setting().onChange(DensityCulling::readSettings);
        CullingRows.DENSITY.details().forEach(setting -> setting.onChange(DensityCulling::readSettings));
        readSettings();
        ClientTickEvents.END_CLIENT_TICK.register(client -> WorkNames.run("Lightwork density culling", () -> tick(client)));
    }

    /** How many are left out now. */
    static int hiddenNow() {
        return hidden.size();
    }

    private static void readSettings() {
        tiers = CullingRows.densityMode().tiers(CullingRows.TIERS.get());
        if (!tiers.unreadable().isEmpty()) {
            LOGGER.warn("Density culling: {} is not a distance and a count, such as 16:8", tiers.unreadable());
        }
        excluded = readKinds(CullingRows.EXCLUDED.get());
        ticksLeft = 0;
    }

    private static Set<EntityType<?>> readKinds(String text) {
        Set<EntityType<?>> kinds = new HashSet<>();
        for (String entry : text.split(",")) {
            if (entry.isBlank()) {
                continue;
            }
            Identifier id = Identifier.tryParse(entry.trim());
            if (id != null && BuiltInRegistries.ENTITY_TYPE.containsKey(id)) {
                kinds.add(BuiltInRegistries.ENTITY_TYPE.getValue(id));
            } else {
                LOGGER.warn("Density culling: there is no {} to keep", entry.trim());
            }
        }
        return kinds;
    }

    private static void tick(Minecraft client) {
        if (level != client.level) {
            level = client.level;
            plan = new DensityPlan();
            hidden = IntSets.EMPTY_SET;
            ticksLeft = 0;
        }
        if (level == null || !CullingRows.DENSITY.isActive() || tiers.tiers().isEmpty()) {
            hidden = IntSets.EMPTY_SET;
            return;
        }
        if (--ticksLeft <= 0) {
            ticksLeft = CullingRows.UPDATE_TICKS.get();
            update(client, level);
        }
        if (CullingRows.SHOW_HIDDEN.get() && !hidden.isEmpty()) {
            outlineHidden(client, level);
        }
    }

    private static void update(Minecraft client, ClientLevel level) {
        List<DensityPlan.Mob> mobs = new ArrayList<>();
        for (Entity entity : level.entitiesForRendering()) {
            if (mayBeHidden(client, entity)) {
                mobs.add(new DensityPlan.Mob(entity.getId(), entity.getUUID(), entity.getType(), entity.getX(), entity.getY(), entity.getZ()));
            }
        }
        Vec3 camera = client.gameRenderer.mainCamera().position();
        hidden = plan.findHidden(tiers, CullingRows.PER_TYPE.get(), CullingRows.MARGIN.get(), camera.x, camera.y, camera.z, mobs);
        CONSIDERED.add(mobs.size());
        HIDDEN.add(hidden.size());
    }

    private static boolean mayBeHidden(Minecraft client, Entity entity) {
        return !(entity instanceof Player)
                && entity != client.getCameraEntity()
                && (entity instanceof LivingEntity || !CullingRows.ONLY_LIVING.get())
                && !(entity.hasCustomName() && CullingRows.KEEP_NAMED.get())
                && !entity.isPassenger()
                && !entity.isVehicle()
                && !(entity instanceof Leashable leashable && leashable.isLeashed())
                && !excluded.contains(entity.getType())
                && !isBoss(entity);
    }

    private static boolean isBoss(Entity entity) {
        // a server without Fabric API has nothing in the tag
        return entity instanceof EnderDragon || entity instanceof WitherBoss || entity.typeHolder().is(ConventionalEntityTypeTags.BOSSES);
    }

    private static void outlineHidden(Minecraft client, ClientLevel level) {
        try (Gizmos.TemporaryCollection ignored = client.collectPerTickGizmos()) {
            for (int id : hidden) {
                Entity entity = level.getEntity(id);
                if (entity != null) {
                    Gizmos.cuboid(entity.getBoundingBox(), OUTLINE);
                }
            }
        }
    }
}
