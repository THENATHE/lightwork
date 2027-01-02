package com.thenathe.lightwork.engine.network;

import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.MoveSimulationType;

/** Which news about a mob a player can do without. */
public final class EntityNews {
    private EntityNews() {
    }

    /** The player's game only moves these when it is told to. Items, boats and what flies are moved by both sides. */
    public static boolean staysWhereItWasSent(Entity entity) {
        return entity instanceof LivingEntity && entity.getMoveSimulationType() == MoveSimulationType.AUTHORITATIVE_SIDE;
    }

    /** The speed of a mob that walks shows nowhere. That of one in water, in the air or falling can. */
    public static boolean showsNoSpeed(Entity entity) {
        return entity instanceof Mob && entity.onGround() && !entity.isInWater() && !entity.needsSync;
    }
}
