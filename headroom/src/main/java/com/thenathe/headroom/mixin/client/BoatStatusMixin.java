package com.thenathe.headroom.mixin.client;

import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.thenathe.headroom.client.BoatMemory;
import com.thenathe.headroom.client.ClientRows;
import com.thenathe.headroom.core.CheckMode;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.vehicle.boat.AbstractBoat;
import net.minecraft.world.level.Level;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;

@Mixin(AbstractBoat.class)
abstract class BoatStatusMixin extends Entity {
    @Shadow
    private double waterLevel;
    @Shadow
    private float landFriction;

    @Unique
    private final BoatMemory headroom$surroundings = new BoatMemory();

    private BoatStatusMixin(EntityType<?> type, Level level) {
        super(type, level);
    }

    @WrapMethod(method = "getStatus")
    private AbstractBoat.Status headroom$rememberStatus(Operation<AbstractBoat.Status> original) {
        if (!ClientRows.BOAT_CACHE.isActive() || !level().isClientSide()) {
            return original.call();
        }
        BoatMemory.Reading remembered = headroom$surroundings.recall(getBoundingBox());
        if (remembered == null) {
            BoatMemory.Reading found = headroom$look(original);
            headroom$surroundings.remember(level(), getBoundingBox(), found);
            return found.status();
        }
        if (CheckMode.isOn()) {
            remembered = CheckMode.compare(ClientRows.BOAT_CACHE, "what a boat lies on", remembered, () -> headroom$look(original));
        }
        waterLevel = remembered.waterLevel();
        if (remembered.status() == AbstractBoat.Status.ON_LAND) {
            landFriction = remembered.landFriction();
        }
        return remembered.status();
    }

    /** Off land the game leaves the friction as it was, so it is no part of the answer there. */
    @Unique
    private BoatMemory.Reading headroom$look(Operation<AbstractBoat.Status> original) {
        AbstractBoat.Status status = original.call();
        return new BoatMemory.Reading(status, waterLevel, status == AbstractBoat.Status.ON_LAND ? landFriction : 0);
    }
}
