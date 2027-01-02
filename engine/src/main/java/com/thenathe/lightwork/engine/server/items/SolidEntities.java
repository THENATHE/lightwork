package com.thenathe.lightwork.engine.server.items;

import it.unimi.dsi.fastutil.longs.LongOpenHashSet;
import it.unimi.dsi.fastutil.longs.LongSet;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;
import java.util.WeakHashMap;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerEntityEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.minecraft.core.BlockPos;
import net.minecraft.core.SectionPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.phys.AABB;

/** Where boats, shulkers and everything else are that others can't pass through. They push items away. */
final class SolidEntities {
    /** How far such an entity can get in a tick. A faster one finds the items a tick later. */
    private static final double REACH = 4;

    private static final ClassValue<Boolean> IS_SOLID = new ClassValue<>() {
        @Override
        protected Boolean computeValue(Class<?> type) {
            return TouchyBlocks.overrides(type, "canBeCollidedWith", Entity.class);
        }
    };

    private static final Map<ServerLevel, SolidEntities> LEVELS = new WeakHashMap<>();

    private final Set<Entity> entities = new HashSet<>();
    private final LongSet sections = new LongOpenHashSet();

    private SolidEntities() {
    }

    static void register() {
        ServerEntityEvents.ENTITY_LOAD.register((entity, level) -> {
            if (IS_SOLID.get(entity.getClass())) {
                in(level).add(entity);
            }
        });
        ServerEntityEvents.ENTITY_UNLOAD.register((entity, level) -> {
            if (IS_SOLID.get(entity.getClass())) {
                in(level).entities.remove(entity);
            }
        });
        ServerTickEvents.START_LEVEL_TICK.register(level -> in(level).update());
    }

    boolean mayBeNear(BlockPos pos) {
        return !sections.isEmpty() && sections.contains(SectionPos.asLong(pos));
    }

    /** One for each level and always the same, so whoever asks in every tick can keep it. */
    static SolidEntities in(ServerLevel level) {
        return LEVELS.computeIfAbsent(level, added -> new SolidEntities());
    }

    private void add(Entity entity) {
        entities.add(entity);
        mark(entity);
    }

    private void update() {
        sections.clear();
        entities.forEach(this::mark);
    }

    private void mark(Entity entity) {
        AABB box = entity.getBoundingBox().inflate(REACH);
        for (int x = SectionPos.posToSectionCoord(box.minX); x <= SectionPos.posToSectionCoord(box.maxX); x++) {
            for (int y = SectionPos.posToSectionCoord(box.minY); y <= SectionPos.posToSectionCoord(box.maxY); y++) {
                for (int z = SectionPos.posToSectionCoord(box.minZ); z <= SectionPos.posToSectionCoord(box.maxZ); z++) {
                    sections.add(SectionPos.asLong(x, y, z));
                }
            }
        }
    }
}
