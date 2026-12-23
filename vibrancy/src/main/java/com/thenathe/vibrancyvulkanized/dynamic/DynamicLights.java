package com.thenathe.vibrancyvulkanized.dynamic;

import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.renderpearl.api.commands.RenderPass;
import com.mojang.renderpearl.api.textures.FilterMode;
import com.thenathe.vibrancyvulkanized.VanillaLightMode;
import com.thenathe.vibrancyvulkanized.VibrancySettings;
import com.thenathe.vibrancyvulkanized.dynamic.LightChoice.Candidate;
import com.thenathe.vibrancyvulkanized.render.EntityGeometry;
import com.thenathe.vibrancyvulkanized.render.LightFrame;
import com.thenathe.vibrancyvulkanized.render.ShadowMapProvider;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Predicate;
import net.caffeinemc.mods.sodium.client.render.chunk.RenderSection;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.core.BlockPos;
import net.minecraft.tags.FluidTags;
import net.minecraft.util.LightCoordsUtil;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.HumanoidArm;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.decoration.ItemFrame;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.LightLayer;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import net.typho.vibrancy.storage.RaytracedLight;
import org.jspecify.annotations.Nullable;

/**
 * Finds what carries light around, by what LambDynamicLights says about items and entities and what it does to the light of
 * the game, and has the nearest and brightest of it cast shadows. All of it is on the render thread, and nothing happens
 * without that mod.
 */
public final class DynamicLights {
    /** How many can cast shadows at once. Each has a row in a small texture. */
    public static final int MOST = 16;
    /** How far from the camera, in blocks, they are looked for. */
    private static final double DISTANCE = 48.0;
    /** Lights that are weaker than this are hardly there. */
    private static final int LEAST_LUMINANCE = 4;
    private static final int BRIGHTEST = 15;

    /** How much darker than it says, in levels, a light can be at its center and still count as drawn. */
    private static final int DRAWN_SLACK = 3;
    /** A light that moves can be ahead of what is drawn for this many ticks. */
    private static final int MOST_UNDRAWN_TICKS = 5;

    private static final int FLOORS_PER_TICK = 2;
    /** Blocks near a light can change without it moving. */
    private static final int FLOOR_TICKS = 10;

    // where a held torch burns, from the eyes of a player and in blocks
    private static final double HAND_SIDE = 0.36;
    private static final double HAND_FORWARD = 0.55;
    private static final double HAND_DOWN = 0.55;
    /** How much further there has to be nothing in the way. */
    private static final double HAND_CLEARANCE = 1.25;

    /** Where on an entity its light is. */
    private enum Place { BODY, HEAD, LEFT_HAND, RIGHT_HAND }

    private static final class Source {
        final Entity entity;
        Place place = Place.BODY;
        int luminance;
        int undrawnTicks = MOST_UNDRAWN_TICKS;
        @Nullable DynamicLight light;
        boolean isChosen;

        Source(Entity entity) {
            this.entity = entity;
        }

        boolean isDrawn() {
            return undrawnTicks < MOST_UNDRAWN_TICKS;
        }
    }

    private static @Nullable LightLevels levels;
    private static @Nullable ClientLevel level;
    private static final Map<Integer, Source> sources = new HashMap<>();
    private static final ArrayDeque<Integer> freeRows = new ArrayDeque<>();
    /** In the order they take their part of the light, see {@link LightFloor}. */
    private static List<DynamicLight> lights = List.of();
    private static @Nullable LightFloorAtlas atlas;
    private static long lastFrame;

    // debug info
    private static int moved;
    private static int filled;

    static {
        for (int row = 0; row < MOST; row++) {
            freeRows.add(row);
        }
    }

    private DynamicLights() {
    }

    static void follow(LightLevels levels) {
        DynamicLights.levels = levels;
    }

    private static boolean castShadows() {
        return VibrancySettings.dynamicLightShadows && VibrancySettings.raytracedLightsEnabled;
    }

    /** Smooth light replaces the game's, and would lose them without knowing where they are. */
    private static boolean isWanted() {
        return levels != null && VibrancySettings.enabled && (castShadows() || VibrancySettings.vanillaLight == VanillaLightMode.SMOOTH);
    }

    /** Once a client tick, for the level that is shown. */
    public static void tick(Minecraft minecraft) {
        ClientLevel current = minecraft.level;

        if (!isWanted() || current == null) {
            stop();
            return;
        }

        if (current != level) {
            stop();
            level = current;
        }

        findSources(current, minecraft.gameRenderer.mainCamera().position());
        choose(minecraft.gameRenderer.mainCamera().position());
        fillFloors(current);
    }

    private static void findSources(ClientLevel level, Vec3 camera) {
        Map<Integer, Source> found = new HashMap<>();

        for (Entity entity : level.entitiesForRendering()) {
            if (entity.isSpectator() || entity.distanceToSqr(camera) > DISTANCE * DISTANCE) {
                continue;
            }

            Source source = sources.get(entity.getId());

            if (source == null || source.entity != entity) {
                source = new Source(entity);
            }

            measure(source);

            if (source.luminance >= LEAST_LUMINANCE) {
                source.undrawnTicks = isDrawn(level, source) ? 0 : source.undrawnTicks + 1;
                found.put(entity.getId(), source);
            }
        }

        for (Source source : sources.values()) {
            if (found.get(source.entity.getId()) != source) {
                release(source);
            }
        }

        sources.clear();
        sources.putAll(found);
    }

    /** Finds the brightest part of an entity. */
    private static void measure(Source source) {
        Entity entity = source.entity;
        boolean isSubmerged = entity.isEyeInFluid(FluidTags.WATER);
        source.place = Place.BODY;
        source.luminance = entity.isOnFire() ? BRIGHTEST : levels.ofEntity(entity);

        if (entity instanceof ItemEntity item) {
            source.luminance = Math.max(source.luminance, levels.ofItem(item.getItem(), isSubmerged));
        } else if (entity instanceof ItemFrame frame) {
            source.luminance = Math.max(source.luminance, levels.ofItem(frame.getItem(), isSubmerged));
        } else if (entity instanceof LivingEntity living) {
            int brightest = 0;
            Place place = Place.BODY;

            for (EquipmentSlot slot : EquipmentSlot.VALUES) {
                int luminance = levels.ofItem(living.getItemBySlot(slot), isSubmerged);

                if (luminance > brightest) {
                    brightest = luminance;
                    place = placeOf(living, slot);
                }
            }

            // the manager of entities counts what they hold as well, which doesn't make them glow themselves
            if (brightest > 0 && brightest >= source.luminance) {
                source.place = place;
                source.luminance = brightest;
            }
        }
    }

    private static Place placeOf(LivingEntity entity, EquipmentSlot slot) {
        boolean isRightHanded = entity.getMainArm() == HumanoidArm.RIGHT;

        return switch (slot) {
            case MAINHAND -> isRightHanded ? Place.RIGHT_HAND : Place.LEFT_HAND;
            case OFFHAND -> isRightHanded ? Place.LEFT_HAND : Place.RIGHT_HAND;
            case HEAD -> Place.HEAD;
            default -> Place.BODY;
        };
    }

    /**
     * Whether the light is on screen. The other mod can be set to leave out some or all of them, and nobody may have a shadow
     * from a light that isn't there.
     */
    private static boolean isDrawn(ClientLevel level, Source source) {
        BlockPos eyes = BlockPos.containing(source.entity.getEyePosition());
        return LightCoordsUtil.block(LightCoordsUtil.getLightCoords(level, eyes)) >= source.luminance - DRAWN_SLACK;
    }

    private static void choose(Vec3 camera) {
        List<Candidate> candidates = new ArrayList<>();

        for (Source source : sources.values()) {
            if (source.isDrawn()) {
                candidates.add(new Candidate(source.entity.getId(), glowOf(source, 1.0F), Math.sqrt(source.entity.distanceToSqr(camera)), source.isChosen));
            }

            source.isChosen = false;
        }

        List<DynamicLight> chosen = new ArrayList<>();

        for (Candidate candidate : LightChoice.choose(candidates, MOST)) {
            Source source = sources.get(candidate.id());
            source.isChosen = true;

            // those that fade out keep their row until then
            if (source.light == null && !freeRows.isEmpty()) {
                source.light = new DynamicLight(candidate.id(), freeRows.pop(), candidate.glow());
            }

            if (source.light != null) {
                chosen.add(source.light);
            }
        }

        lights = chosen;
        lights.forEach(light -> light.neighbors.clear());

        for (Source source : sources.values()) {
            if (!source.isChosen && source.isDrawn() && hiddenEntityOf(source) != EntityGeometry.NO_ENTITY) {
                Glow glow = glowOf(source, 1.0F);
                lights.stream().filter(light -> light.glow().isBeside(glow)).forEach(light -> light.neighbors.add(source.entity.getId()));
            }
        }
    }

    /** The light of a source where it is between two ticks. */
    private static Glow glowOf(Source source, float partialTick) {
        Entity entity = source.entity;
        Vec3 eyes = entity.getEyePosition(partialTick);
        Vec3 from = switch (source.place) {
            case BODY -> entity instanceof ItemFrame frame
                    ? entity.getPosition(partialTick).add(Vec3.atLowerCornerOf(frame.getDirection().getUnitVec3i()).scale(0.25))
                    : entity.getPosition(partialTick).add(0.0, Math.max(entity.getBbHeight() * 0.5, 0.35), 0.0);
            case HEAD -> eyes.add(0.0, 0.3, 0.0);
            case LEFT_HAND, RIGHT_HAND -> handOf((LivingEntity) entity, eyes, source.place == Place.RIGHT_HAND, partialTick);
        };
        return new Glow(eyes.x, eyes.y, eyes.z, from.x, from.y, from.z, source.luminance);
    }

    /** About where the flame of a torch is that somebody holds, but not behind a wall that the hand reaches into. */
    private static Vec3 handOf(LivingEntity entity, Vec3 eyes, boolean isRight, float partialTick) {
        double size = entity.getEyeHeight() / 1.62;
        double yaw = Math.toRadians(isFirstPerson(entity) ? entity.getViewYRot(partialTick) : Mth.rotLerp(partialTick, entity.yBodyRotO, entity.yBodyRot));
        double side = isRight ? HAND_SIDE : -HAND_SIDE;
        Vec3 way = new Vec3(
                (-Math.sin(yaw) * HAND_FORWARD - Math.cos(yaw) * side) * size,
                -HAND_DOWN * size,
                (Math.cos(yaw) * HAND_FORWARD - Math.sin(yaw) * side) * size);
        HitResult hit = entity.level().clip(new ClipContext(eyes, eyes.add(way.scale(HAND_CLEARANCE)), ClipContext.Block.VISUAL, ClipContext.Fluid.NONE, entity));
        return hit.getType() == HitResult.Type.MISS ? eyes.add(way) : eyes.add(hit.getLocation().subtract(eyes).scale(1.0 / HAND_CLEARANCE));
    }

    private static boolean isFirstPerson(Entity entity) {
        var camera = Minecraft.getInstance().gameRenderer.mainCamera();
        return camera.entity() == entity && !camera.isDetached();
    }

    /** What glows itself is around its light, and so is a helmet. Whoever holds one stands beside it. */
    private static int hiddenEntityOf(Source source) {
        boolean isHeld = source.place == Place.LEFT_HAND || source.place == Place.RIGHT_HAND;
        boolean isOwn = Minecraft.getInstance().gameRenderer.mainCamera().entity() == source.entity;
        return !isHeld || isOwn && VibrancySettings.hideOwnShadow ? source.entity.getId() : EntityGeometry.NO_ENTITY;
    }

    /** Works out again what the most urgent of the lights need, a few at a time. */
    private static void fillFloors(ClientLevel level) {
        if (!castShadows()) {
            return;
        }

        List<DynamicLight> due = new ArrayList<>();

        for (DynamicLight light : lights) {
            light.ticksSinceFloor++;

            if (!light.hasFloor || light.ticksSinceFloor >= FLOOR_TICKS || !isInFloor(light)) {
                due.add(light);
            }
        }

        due.sort(Comparator.comparing((DynamicLight light) -> light.hasFloor).thenComparing(DynamicLights::isInFloor)
                .thenComparingInt(light -> -light.ticksSinceFloor));

        for (DynamicLight light : due.subList(0, Math.min(due.size(), FLOORS_PER_TICK))) {
            List<Glow> glows = lights.stream().map(DynamicLight::glow).toList();
            int turn = lights.indexOf(light);
            light.floor.fill(light.glow(), new LevelBlocks(level), glows.subList(0, turn), glows.subList(turn + 1, glows.size()));
            light.hasFloor = true;
            light.isFloorNew = true;
            light.ticksSinceFloor = 0;
            filled++;
        }
    }

    private static boolean isInFloor(DynamicLight light) {
        return light.floor.isAround(light.glow().x(), light.glow().y(), light.glow().z());
    }

    private static final class LevelBlocks implements LightFloor.Blocks {
        private final ClientLevel level;
        private final BlockPos.MutableBlockPos pos = new BlockPos.MutableBlockPos();

        LevelBlocks(ClientLevel level) {
            this.level = level;
        }

        /** The stored light, which the other mod doesn't change. */
        @Override
        public int lightAt(int x, int y, int z) {
            return level.getBrightness(LightLayer.BLOCK, pos.set(x, y, z));
        }

        @Override
        public boolean isSolid(int x, int y, int z) {
            return level.getBlockState(pos.set(x, y, z)).getLightDampening() >= 15;
        }
    }

    /** Once a frame, before anything is drawn. */
    public static void update(LightFrame frame) {
        long now = System.nanoTime();
        float seconds = Math.min((now - lastFrame) / 1e9F, 0.1F);
        lastFrame = now;
        moved = 0;

        if (sources.isEmpty()) {
            return;
        }

        Minecraft minecraft = Minecraft.getInstance();

        for (Source source : sources.values()) {
            DynamicLight light = source.light;

            if (light == null) {
                continue;
            }

            boolean isFrozen = level.tickRateManager().isEntityFrozen(source.entity);
            light.follow(glowOf(source, minecraft.getDeltaTracker().getGameTimeDeltaPartialTick(!isFrozen)), hiddenEntityOf(source));

            if (!light.fade(source.isChosen, seconds)) {
                release(source);
            } else if (light.isFloorNew) {
                if (atlas == null) {
                    atlas = new LightFloorAtlas(MOST);
                }

                atlas.upload(light.row, light.floor);
                light.isFloorNew = false;
            }
        }
    }

    /** Those that cast shadows, with the ones that are fading out. */
    public static List<DynamicLight> casting() {
        if (!castShadows()) {
            return List.of();
        }

        List<DynamicLight> casting = new ArrayList<>();

        for (Source source : sources.values()) {
            if (source.light != null) {
                casting.add(source.light);
            }
        }

        return casting;
    }

    /** What there is for Smooth light, which has none of the light of other mods. */
    public static List<DynamicLight> shining() {
        return lights;
    }

    /**
     * Moves the shadows of lights that did. One with a shadow map can only do so when that is drawn again, which not all of
     * them are in each frame if there are many. {@code needsMap} is false for those that only have rays.
     */
    public static void moveShadows(Collection<RaytracedLight> visible, Predicate<RaytracedLight> needsMap, ShadowMapProvider maps) {
        List<DynamicLight> behind = new ArrayList<>();

        for (RaytracedLight light : visible) {
            if (light instanceof DynamicLight dynamic && dynamic.isBehind()) {
                if (needsMap.test(dynamic)) {
                    behind.add(dynamic);
                } else {
                    dynamic.catchUp();
                    maps.invalidate(dynamic);
                    moved++;
                }
            }
        }

        Map<DynamicLight, Double> urgency = new HashMap<>();
        behind.forEach(light -> urgency.put(light, light.urgency()));
        behind.sort(Comparator.comparingDouble(light -> -urgency.get(light)));
        int budget = Math.max(VibrancySettings.animatedShadowMapUpdatesPerFrame, 1);

        for (DynamicLight light : behind.subList(0, Math.min(behind.size(), budget))) {
            light.catchUp();
            maps.redraw(light);
            moved++;
        }
    }

    /** Blocks in a section changed, or at least their light. */
    public static void onSectionChanged(RenderSection section, ShadowMapProvider maps) {
        for (Source source : sources.values()) {
            if (source.light != null && source.light.reaches(section)) {
                source.light.collectDirty = true;
                maps.invalidate(source.light);
            }
        }
    }

    /** What the shader reads besides shadows. */
    public static void bind(RenderPass pass) {
        var linear = RenderSystem.getSamplerCache().getClampToEdge(FilterMode.LINEAR);
        pass.setUniform("u_LightTex", Minecraft.getInstance().gameRenderer.lightmap(), linear);
        pass.setUniform("u_FloorTex", atlas.view(), linear);
    }

    private static void release(Source source) {
        if (source.light != null) {
            freeRows.add(source.light.row);
            source.light.close();
            source.light = null;
        }
    }

    /** Lets go of everything until the next tick that needs it. */
    public static void stop() {
        if (level == null && atlas == null) {
            return;
        }

        sources.values().forEach(DynamicLights::release);
        sources.clear();
        lights = List.of();
        level = null;

        if (atlas != null) {
            atlas.close();
            atlas = null;
        }
    }

    /** Whether the mod whose lights these are is there. */
    public static boolean isLinked() {
        return levels != null;
    }

    /** For the debug screen and for tests: how many things glow, how many of them cast shadows, and what they cost. */
    public static String describe() {
        return "sources=" + sources.size() + " casting=" + casting().size() + " moved=" + moved + " filled=" + filled;
    }
}
