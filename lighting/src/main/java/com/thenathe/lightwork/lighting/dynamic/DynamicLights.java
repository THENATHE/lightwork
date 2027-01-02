package com.thenathe.lightwork.lighting.dynamic;

import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.renderpearl.api.commands.RenderPass;
import com.mojang.renderpearl.api.textures.FilterMode;
import com.thenathe.lightwork.api.FrameWork;
import com.thenathe.lightwork.api.LightReport;
import com.thenathe.lightwork.lighting.BlockLightType;
import com.thenathe.lightwork.lighting.LightingSettings;
import com.thenathe.lightwork.lighting.VanillaLightMode;
import com.thenathe.lightwork.lighting.air.SectionChange;
import com.thenathe.lightwork.lighting.dynamic.LightChoice.Candidate;
import com.thenathe.lightwork.lighting.render.EntityGeometry;
import com.thenathe.lightwork.lighting.render.LightFrame;
import com.thenathe.lightwork.lighting.render.ShadowMapProvider;
import com.thenathe.lightwork.lighting.storage.RaytracedLight;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Comparator;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Predicate;
import net.caffeinemc.mods.sodium.client.render.chunk.RenderSection;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.core.BlockPos;
import net.minecraft.resources.Identifier;
import net.minecraft.tags.FluidTags;
import net.minecraft.util.LightCoordsUtil;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.HumanoidArm;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.decoration.ItemFrame;
import net.minecraft.world.entity.item.PrimedTnt;
import net.minecraft.world.entity.monster.Creeper;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.LightLayer;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import org.jspecify.annotations.Nullable;

/**
 * Finds what carries light around, by what LambDynamicLights says about items and entities and what it does to the light of
 * the game, and has the nearest and brightest of it cast shadows. All of it is on the render thread, and nothing happens
 * without that mod.
 *
 * <p>With {@link LightingSettings#drawHeldLights} the lights are drawn here as well, as lamps that move, and that mod only says
 * what glows. It has to be told by the player to draw none itself: its API has no switch for that. As long as it still does, all
 * is as without the setting, so that no light is there twice.
 */
public final class DynamicLights {
    /** How many can cast shadows at once. Each has a row in a small texture. */
    public static final int MOST = 16;
    /** How far from the camera, in blocks, they are looked for. */
    private static final double DISTANCE = 48.0;
    /** The same for those that are drawn here. Further away they still glow, without shadows. */
    private static final double OWN_DISTANCE = 64.0;
    /** Lights that are weaker than this are hardly there, and cast no shadow. */
    private static final int LEAST_LUMINANCE = 4;
    private static final int BRIGHTEST = 15;

    /** Things that have been where they are for this many ticks are drawn as one light with all others in the same block. */
    private static final int HEAP_TICKS = 10;
    /** Faster than this, in blocks a tick, and what is worked out for a place is of no use once it is known. */
    private static final double FAST = 0.35;
    /** For how many lights the walls around them are looked up in a frame, and how many are looked for from the camera in a tick. */
    private static final int WALLS_PER_FRAME = 4;
    private static final int SIGHTS_PER_TICK = 24;

    /** How much darker than it says, in levels, a light can be at its center and still count as drawn. */
    private static final int DRAWN_SLACK = 3;
    /** A light that moves can be ahead of what is drawn for this many ticks. */
    private static final int MOST_UNDRAWN_TICKS = 5;

    /** How many ticks without any light of the other mod it takes to believe that it draws none. */
    private static final int TICKS_WITHOUT_OTHER = 10;
    /** How bright the other mod has lit TNT, and creepers about to explode. */
    private static final int FUSE_LUMINANCE = 10;

    private static final int FLOORS_PER_TICK = 2;
    /** How long a light that is still inside of its floor waits before something that changed there counts. */
    private static final int FLOOR_TICKS = 10;

    // where a held torch burns, from the eyes of a player and in blocks
    private static final double HAND_SIDE = 0.36;
    private static final double HAND_FORWARD = 0.55;
    private static final double HAND_DOWN = 0.55;
    /** How much further there has to be nothing in the way. */
    private static final double HAND_CLEARANCE = 1.25;
    /** What can be left of the way to a wall while the hand is still drawn back from it. */
    private static final double HAND_NEAREST = 0.95;
    /** In how many seconds most of the way of a hand is done, when it turns with whoever has it or is drawn back. */
    private static final float HAND_SECONDS = 0.07F;
    /** How far to both sides, in radians, it looks out for corners that it could turn into. */
    private static final float[] HAND_SIDEWAYS = {-0.5F, -0.25F, 0.25F, 0.5F};

    /** Where on an entity its light is. */
    private enum Place { BODY, HEAD, LEFT_HAND, RIGHT_HAND }

    private static final class Source {
        final Entity entity;
        Place place = Place.BODY;
        int luminance;
        /** What it holds or wears that glows, or empty if it is the entity itself. */
        ItemStack stack = ItemStack.EMPTY;
        int undrawnTicks = MOST_UNDRAWN_TICKS;
        @Nullable DynamicLight light;
        boolean isChosen;
        /** From the eyes to the hand, or null as long as it isn't known. */
        @Nullable Vec3 wayToHand;
        /** How far on that way the light is, from 0 to 1. */
        double reach;
        /** How it is drawn where that is done here. */
        @Nullable Shiner shiner;
        /** What it is drawn as one with, or null if it is by itself. */
        @Nullable Shiner heap;
        Vec3 lastPlace = Vec3.ZERO;
        int stillTicks;

        Source(Entity entity) {
            this.entity = entity;
        }

        boolean isDrawn() {
            return isOwn || undrawnTicks < MOST_UNDRAWN_TICKS;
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
    /** Whether the lights are drawn here. */
    private static boolean isOwn;
    /** Whether the other mod draws its lights, as far as is known. */
    private static boolean isOtherDrawing = true;
    private static int ticksWithoutOther;

    private record Heap(BlockPos pos, BlockLightType.Raytraced.Info info, int luminance) {
    }

    /** What lies in the same block and glows in the same way, however many that are. */
    private static Map<Heap, Shiner> heaps = Map.of();
    private static int mostCasting = MOST;
    private static int nextWalls;
    private static int nextSight;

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
        return (LightingSettings.dynamicLightShadows || isOwn) && LightingSettings.raytracedLightsEnabled;
    }

    private static boolean wantsOwn() {
        return LightingSettings.drawHeldLights && LightingSettings.raytracedLightsEnabled;
    }

    /** Whether lights that move are drawn here instead of by the other mod. */
    public static boolean isOwn() {
        return isOwn;
    }

    /** Whether they would be, but for the other mod still drawing them. */
    public static boolean isHeldBack() {
        return levels != null && wantsOwn() && isOtherDrawing();
    }

    /** By the other mod's settings, and in a world also by what is there to be seen. */
    private static boolean isOtherDrawing() {
        return !LambSettings.read().isSwitchedOff() || level != null && isOtherDrawing;
    }

    /** Smooth light replaces the game's, and would lose them without knowing where they are. */
    private static boolean isWanted() {
        return levels != null && LightingSettings.enabled && (castShadows() || wantsOwn() || LightingSettings.vanillaLight == VanillaLightMode.SMOOTH);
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
            isOtherDrawing = !LambSettings.read().isSwitchedOff();
        }

        chooseWhoDraws();
        findSources(current, minecraft.gameRenderer.mainCamera().position());
        lookForOtherLight(current);
        choose(minecraft.gameRenderer.mainCamera().position());
        fillFloors(current);

        if (isOwn) {
            findHeaps();
            lookForShiners(current, minecraft.gameRenderer.mainCamera().position());
        }

        OwnLights.tick(current);
    }

    private static void chooseWhoDraws() {
        boolean isWanted = wantsOwn() && !isOtherDrawing();

        if (isOwn != isWanted) {
            isOwn = isWanted;
            sources.values().forEach(DynamicLights::release);
            lights = List.of();
            heaps = Map.of();
            OwnLights.show(List.of(), List.of());
        }
    }

    /** What is brighter where a light is than the level knows of has to be from the other mod. */
    private static void lookForOtherLight(ClientLevel level) {
        if (!wantsOwn()) {
            return;
        }

        if (!LambSettings.lastRead().isSwitchedOff()) {
            isOtherDrawing = true;
            ticksWithoutOther = 0;
        } else if (sources.values().stream().anyMatch(source -> isLitByOther(level, source.entity))) {
            isOtherDrawing = true;
            ticksWithoutOther = 0;
        } else if (!sources.isEmpty() && ++ticksWithoutOther >= TICKS_WITHOUT_OTHER) {
            isOtherDrawing = false;
        }
    }

    private static boolean isLitByOther(ClientLevel level, Entity entity) {
        BlockPos eyes = BlockPos.containing(entity.getEyePosition());
        BlockState state = level.getBlockState(eyes);
        return state.getLightEmission() == 0 && !state.emissiveRendering()
                && LightCoordsUtil.block(LightCoordsUtil.getLightCoords(level, eyes)) > level.getBrightness(LightLayer.BLOCK, eyes);
    }

    private static void findSources(ClientLevel level, Vec3 camera) {
        Map<Integer, Source> found = new HashMap<>();

        for (Entity entity : level.entitiesForRendering()) {
            // nobody else draws the light of one that is drawn here, so none is too far or too faint to be one
            if (entity.isSpectator() || !isOwn && entity.distanceToSqr(camera) > DISTANCE * DISTANCE) {
                continue;
            }

            Source source = sources.get(entity.getId());

            if (source == null || source.entity != entity) {
                source = new Source(entity);
            }

            if (isOwn) {
                measureAsWanted(source);
            } else {
                measure(level, source);
            }

            if (source.luminance >= (isOwn ? 1 : LEAST_LUMINANCE)) {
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

    /**
     * As {@link #measure}, but with what is wanted of the other mod's lights by its settings. Where that mod draws, what it
     * leaves out is found by not being there.
     */
    private static void measureAsWanted(Source source) {
        LambSettings wanted = LambSettings.lastRead();
        Entity entity = source.entity;
        Identifier kind = EntityType.getKey(entity.getType());
        boolean isSelf = entity == Minecraft.getInstance().player;
        source.place = Place.BODY;
        source.stack = ItemStack.EMPTY;
        source.luminance = 0;

        if (!(isSelf ? wanted.hasSelf() : wanted.hasEntities()) || !wanted.hasKind(kind.getNamespace(), kind.getPath())) {
            return;
        }

        boolean isGlowing = entity.isOnFire() || wanted.hasGlowing() && entity.isCurrentlyGlowing();
        source.luminance = isGlowing ? BRIGHTEST : levels.ofEntity(entity);
        boolean isSubmerged = wanted.areItemsWaterSensitive() && entity.isEyeInFluid(FluidTags.WATER);

        if (entity instanceof PrimedTnt tnt) {
            float burnt = 1.0F - Math.clamp(tnt.getFuse() / (float) PrimedTnt.DEFAULT_FUSE_TIME, 0.0F, 1.0F);
            source.luminance = Math.max(source.luminance, ofFuse(wanted.tnt(), burnt));
        } else if (entity instanceof Creeper creeper && creeper.getSwelling(1.0F) > 0.0F) {
            source.luminance = Math.max(source.luminance, ofFuse(wanted.creeper(), creeper.getSwelling(1.0F)));
        } else if (entity instanceof ItemFrame frame && !frame.getItem().isEmpty()) {
            int luminance = levels.ofItem(frame.getItem(), isSubmerged);

            if (luminance > 0 && luminance >= source.luminance) {
                source.luminance = luminance;
                source.stack = frame.getItem();
            }
        }

        if (entity instanceof LivingEntity living) {
            measureEquipment(source, living, isSubmerged);
        }
    }

    /** {@code burnt} is how much of the fuse is, from 0 to 1. */
    private static int ofFuse(LambSettings.Fuse wanted, float burnt) {
        return switch (wanted) {
            case OFF -> 0;
            case SIMPLE -> FUSE_LUMINANCE;
            case FANCY -> FUSE_LUMINANCE + Math.round(burnt * (BRIGHTEST - FUSE_LUMINANCE));
        };
    }

    /** Finds the brightest part of an entity. */
    private static void measure(ClientLevel level, Source source) {
        Entity entity = source.entity;
        source.place = Place.BODY;
        source.stack = ItemStack.EMPTY;
        // this counts dropped items as well, but not what somebody holds or wears
        source.luminance = entity.isOnFire() || entity.isCurrentlyGlowing() ? BRIGHTEST : levels.ofEntity(entity);

        if (entity instanceof PrimedTnt) {
            source.luminance = Math.max(source.luminance, drawnAround(level, entity));
        } else if (entity instanceof ItemFrame frame && !frame.getItem().isEmpty()) {
            source.luminance = Math.max(source.luminance, levels.ofItem(frame.getItem(), entity.isEyeInFluid(FluidTags.WATER)));
        } else if (entity instanceof LivingEntity living) {
            measureEquipment(source, living, entity.isEyeInFluid(FluidTags.WATER));
        }
    }

    private static void measureEquipment(Source source, LivingEntity living, boolean isSubmerged) {
        int brightest = 0;
        Place place = Place.BODY;
        ItemStack glowing = ItemStack.EMPTY;

        for (EquipmentSlot slot : EquipmentSlot.VALUES) {
            ItemStack stack = living.getItemBySlot(slot);

            if (stack.isEmpty()) {
                continue;
            }

            int luminance = levels.ofItem(stack, isSubmerged);

            if (luminance > brightest) {
                brightest = luminance;
                place = placeOf(living, slot);
                glowing = stack;
            }
        }

        // what they hold doesn't make them glow themselves
        if (brightest > 0 && brightest >= source.luminance) {
            source.place = place;
            source.luminance = brightest;
            source.stack = glowing;
        }
    }

    /**
     * How bright the light of a lit fuse is, which only the other mod knows: off, the same all along or brighter towards the
     * end. So this goes by what is drawn. Beside another light it finds that one, whose light then outshines this.
     */
    private static int drawnAround(ClientLevel level, Entity entity) {
        Vec3 eyes = entity.getEyePosition();
        BlockPos pos = BlockPos.containing(eyes);
        int drawn = LightCoordsUtil.block(LightCoordsUtil.getLightCoords(level, pos));
        return drawn <= level.getBrightness(LightLayer.BLOCK, pos) ? 0 : Math.round(drawn + (float) eyes.distanceTo(Vec3.atCenterOf(pos)) * Glow.FALLOFF);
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
            double distance = Math.sqrt(source.entity.distanceToSqr(camera));

            if (source.isDrawn() && source.luminance >= LEAST_LUMINANCE && distance <= (isOwn ? OWN_DISTANCE : DISTANCE)) {
                candidates.add(new Candidate(source.entity.getId(), glowOf(source, 1.0F), distance, source.isChosen));
            }

            source.isChosen = false;
        }

        List<DynamicLight> chosen = new ArrayList<>();

        for (Candidate candidate : LightChoice.choose(candidates, mostCasting)) {
            Source source = sources.get(candidate.id());
            source.isChosen = true;

            if (isOwn) {
                keepLookingRight(source, candidate.glow());
            } else if (source.light == null && !freeRows.isEmpty()) {
                // those that fade out keep their row until then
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

    /** Gives a source a light that looks like what it is, and another one once that is something else. */
    private static void keepLookingRight(Source source, Glow glow) {
        BlockLightType.Raytraced.Info info = GlowInfo.of(source.entity, source.stack, source.luminance);
        DynamicLight before = source.light;

        if (before != null && before.info.equals(info)) {
            return;
        }

        release(source);

        if (!freeRows.isEmpty()) {
            source.light = new DynamicLight(source.entity.getId(), freeRows.pop(), glow, info);

            if (before != null) {
                source.light.startAt(before);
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
            case LEFT_HAND, RIGHT_HAND -> handOf(source, partialTick);
        };
        return new Glow(eyes.x, eyes.y, eyes.z, from.x, from.y, from.z, source.luminance);
    }

    /** About where the flame of a torch is that somebody holds. */
    private static Vec3 handOf(Source source, float partialTick) {
        if (source.wayToHand == null) {
            source.wayToHand = wantedWayToHand(source, partialTick);
            source.reach = Math.min(clearReach(source, 0.0F, partialTick) / HAND_CLEARANCE, 1.0);
        }

        return eyesOf(source.entity, partialTick).add(source.wayToHand.scale(source.reach));
    }

    /**
     * Has the hand follow where it should be, once a frame. It is close to the light's surroundings, so a jump of a few
     * centimetres would be one of a block for shadows on the ground.
     */
    private static void moveHand(Source source, float partialTick, float seconds) {
        if (source.place != Place.LEFT_HAND && source.place != Place.RIGHT_HAND) {
            source.wayToHand = null;
            return;
        }

        if (source.wayToHand == null) {
            return;
        }

        double step = 1.0 - Math.exp(-seconds / HAND_SECONDS);
        source.wayToHand = source.wayToHand.lerp(wantedWayToHand(source, partialTick), step);
        double clear = clearReach(source, 0.0F, partialTick);
        double clearAround = clear;

        for (float sideways : HAND_SIDEWAYS) {
            clearAround = Math.min(clearAround, clearReach(source, sideways, partialTick));
        }

        // it is drawn back before a wall gets in the way, and never ends up behind one
        source.reach = Math.min(Mth.lerp(step, source.reach, Math.min(clearAround / HAND_CLEARANCE, 1.0)), clear * HAND_NEAREST);
    }

    private static Vec3 wantedWayToHand(Source source, float partialTick) {
        LivingEntity entity = (LivingEntity) source.entity;
        double size = entity.getEyeHeight() / 1.62;
        double yaw = Math.toRadians(isFirstPerson(entity) ? entity.getViewYRot(partialTick) : Mth.rotLerp(partialTick, entity.yBodyRotO, entity.yBodyRot));
        double side = source.place == Place.RIGHT_HAND ? HAND_SIDE : -HAND_SIDE;
        return new Vec3(
                (-Math.sin(yaw) * HAND_FORWARD - Math.cos(yaw) * side) * size,
                -HAND_DOWN * size,
                (Math.cos(yaw) * HAND_FORWARD - Math.sin(yaw) * side) * size);
    }

    /**
     * Where the first thing in the way to the hand is, as a part of that way, or how far was looked. {@code sideways} is how
     * far to turn it before.
     */
    private static double clearReach(Source source, float sideways, float partialTick) {
        Vec3 eyes = eyesOf(source.entity, partialTick);
        Vec3 way = source.wayToHand.yRot(sideways).scale(HAND_CLEARANCE);
        HitResult hit = source.entity.level().clip(new ClipContext(eyes, eyes.add(way), ClipContext.Block.VISUAL, ClipContext.Fluid.NONE, source.entity));
        return hit.getType() == HitResult.Type.MISS ? HAND_CLEARANCE : hit.getLocation().distanceTo(eyes) / source.wayToHand.length();
    }

    /** The camera takes a moment to follow when the player sneaks, and what is in the hand goes with it. */
    private static Vec3 eyesOf(Entity entity, float partialTick) {
        return isFirstPerson(entity) ? Minecraft.getInstance().gameRenderer.mainCamera().position() : entity.getEyePosition(partialTick);
    }

    private static boolean isFirstPerson(Entity entity) {
        var camera = Minecraft.getInstance().gameRenderer.mainCamera();
        return camera.entity() == entity && !camera.isDetached();
    }

    /** What glows itself is around its light, and so is a helmet. Whoever holds one stands beside it. */
    private static int hiddenEntityOf(Source source) {
        boolean isHeld = source.place == Place.LEFT_HAND || source.place == Place.RIGHT_HAND;
        boolean isOwn = Minecraft.getInstance().gameRenderer.mainCamera().entity() == source.entity;
        return !isHeld || isOwn && LightingSettings.hideOwnShadow ? source.entity.getId() : EntityGeometry.NO_ENTITY;
    }

    /** Works out again what the most urgent of the lights need, a few at a time. */
    private static void fillFloors(ClientLevel level) {
        if (!castShadows() || isOwn) {
            return;
        }

        List<DynamicLight> due = new ArrayList<>();
        List<Glow> glows = lights.stream().map(DynamicLight::glow).toList();

        for (int turn = 0; turn < lights.size(); turn++) {
            DynamicLight light = lights.get(turn);
            light.ticksSinceFloor++;

            if (!light.hasFloor || !isInFloor(light)
                    || light.ticksSinceFloor >= FLOOR_TICKS && !light.floor.isUpToDate(glows.subList(0, turn), glows.subList(turn + 1, glows.size()))) {
                due.add(light);
            }
        }

        due.sort(Comparator.comparing((DynamicLight light) -> light.hasFloor).thenComparing(DynamicLights::isInFloor)
                .thenComparingInt(light -> -light.ticksSinceFloor));

        for (DynamicLight light : due.subList(0, Math.min(due.size(), FLOORS_PER_TICK))) {
            int turn = lights.indexOf(light);
            light.floor.fill(light.glow(), new LevelBlocks(level), glows.subList(0, turn), glows.subList(turn + 1, glows.size()));
            light.hasFloor = true;
            light.isFloorNew = true;
            light.ticksSinceFloor = 0;
            filled++;
        }
    }

    /** Blocks in this box changed, or the light the game stores for them. Both ends are included. */
    public static void onBlocksChanged(int minX, int minY, int minZ, int maxX, int maxY, int maxZ) {
        for (DynamicLight light : lights) {
            light.floor.onChanged(minX, minY, minZ, maxX, maxY, maxZ);
        }

        for (Shiner shiner : OwnLights.shiners()) {
            shiner.onChanged(minX, minY, minZ, maxX, maxY, maxZ);
        }
    }

    private static boolean isInFloor(DynamicLight light) {
        return light.floor.isAround(light.glow().x(), light.glow().y(), light.glow().z());
    }

    static final class LevelBlocks implements LightFloor.Blocks {
        private final Level level;
        private final BlockPos.MutableBlockPos pos = new BlockPos.MutableBlockPos();

        LevelBlocks(Level level) {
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
            if (isOwn) {
                // or what the last of them was held by stays lit
                OwnLights.show(List.of(), List.of());
            }

            return;
        }

        Minecraft minecraft = Minecraft.getInstance();

        for (Source source : sources.values()) {
            DynamicLight light = source.light;

            if (light == null) {
                continue;
            }

            boolean isFrozen = level.tickRateManager().isEntityFrozen(source.entity);
            float partialTick = minecraft.getDeltaTracker().getGameTimeDeltaPartialTick(!isFrozen);
            moveHand(source, partialTick, seconds);
            light.follow(glowOf(source, partialTick), hiddenEntityOf(source));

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

        if (isOwn) {
            List<Shiner> shiners = shiners(seconds);
            lookForWalls(shiners);
            OwnLights.show(casting(), shiners);
        }
    }

    /**
     * Everything that glows, as it is drawn here: first what casts shadows, or did until now. All of it shines in the same
     * way, so nothing but its shadow changes for a light that becomes one of those or is one no longer.
     */
    private static List<Shiner> shiners(float seconds) {
        Minecraft minecraft = Minecraft.getInstance();
        List<Shiner> casting = new ArrayList<>();
        List<Shiner> others = new ArrayList<>();

        for (Source source : sources.values()) {
            if (source.light == null && source.heap != null) {
                continue;
            }

            boolean isFrozen = level.tickRateManager().isEntityFrozen(source.entity);
            Glow glow = source.light == null
                    ? glowOf(source, minecraft.getDeltaTracker().getGameTimeDeltaPartialTick(!isFrozen))
                    : source.light.glow();
            Shiner shiner = source.shiner == null ? shinerOf(source) : source.shiner;
            shiner.light = source.light;
            shiner.place(glow.fromX(), glow.fromY(), glow.fromZ(), source.luminance);
            (source.light == null ? others : casting).add(shiner);
        }

        casting.addAll(others);
        casting.addAll(heaps.values());
        casting.forEach(shiner -> shiner.fade(seconds));
        return casting;
    }

    private static Shiner shinerOf(Source source) {
        BlockLightType.Raytraced.Info info = source.light == null
                ? GlowInfo.of(source.entity, source.stack, source.luminance)
                : source.light.info;

        if (source.shiner == null) {
            source.shiner = new Shiner(info, source.entity.getId());
        }

        source.shiner.info = info;
        return source.shiner;
    }

    /**
     * Draws what lies in one block as one light, such as a bundle of arrows that hit the same spot. They are as bright
     * together as each by itself, and a pixel has less to go through.
     */
    private static void findHeaps() {
        Map<Heap, List<Source>> found = new LinkedHashMap<>();

        for (Source source : sources.values()) {
            Glow glow = glowOf(source, 1.0F);
            Vec3 place = new Vec3(glow.fromX(), glow.fromY(), glow.fromZ());
            double moved = place.distanceToSqr(source.lastPlace);
            source.stillTicks = moved < 1.0E-6 ? source.stillTicks + 1 : 0;
            source.lastPlace = place;
            source.heap = null;
            shinerOf(source).isFast = moved > FAST * FAST;

            if (source.light == null && source.stillTicks >= HEAP_TICKS) {
                found.computeIfAbsent(new Heap(BlockPos.containing(place), source.shiner.info, source.luminance), heap -> new ArrayList<>()).add(source);
            }
        }

        Map<Heap, Shiner> next = new LinkedHashMap<>();

        found.forEach((heap, members) -> {
            if (members.size() < 2) {
                return;
            }

            Shiner before = heaps.get(heap);
            Shiner shiner = before == null ? new Shiner(heap.info, heap.pos.hashCode()) : before;
            Vec3 middle = members.stream().map(source -> source.lastPlace).reduce(Vec3.ZERO, Vec3::add).scale(1.0 / members.size());
            shiner.count = members.size();
            shiner.place(middle.x, middle.y, middle.z, heap.luminance);
            members.forEach(source -> source.heap = shiner);
            next.put(heap, shiner);
        });

        heaps = next;
    }

    /** What light that isn't seen itself does on the other side of a wall. A few of those without shadows in turn. */
    private static void lookForShiners(ClientLevel level, Vec3 camera) {
        List<Shiner> shiners = OwnLights.shiners();
        LevelBlocks blocks = new LevelBlocks(level);

        for (int turn = 0; turn < Math.min(SIGHTS_PER_TICK, shiners.size()); turn++) {
            nextSight = (nextSight + 1) % shiners.size();
            Shiner shiner = shiners.get(nextSight);

            if (shiner.light == null) {
                Vec3 from = new Vec3(shiner.x, shiner.y, shiner.z);
                shiner.isInSight = LampWalls.isOpen(from, camera, blocks::isSolid);
            }
        }
    }

    /** The walls around lights that send no rays, for a few of them in each frame. */
    private static void lookForWalls(List<Shiner> shiners) {
        LevelBlocks blocks = new LevelBlocks(level);
        int measured = 0;

        for (int turn = 0; turn < shiners.size() && measured < WALLS_PER_FRAME; turn++) {
            nextWalls = (nextWalls + 1) % shiners.size();
            Shiner shiner = shiners.get(nextWalls);

            if (shiner.needsWalls()) {
                shiner.measureWalls(blocks::isSolid);
                measured++;
            }
        }

        FrameWork.count(FrameWork.Kind.LAMP_WALLS_MEASURED, measured);
    }

    public static boolean isOwn(RaytracedLight light) {
        return light instanceof DynamicLight dynamic && dynamic.isOwn();
    }

    /** For tests: how many may cast shadows from the next tick on, up to {@link #MOST}. */
    public static void castAtMost(int count) {
        mostCasting = Math.min(count, MOST);
    }

    /** For the debug screen. */
    public static LightReport.HeldLights report() {
        LightReport.HeldLightSource source = levels == null ? LightReport.HeldLightSource.NOBODY
                : isOwn ? LightReport.HeldLightSource.LIGHTWORK : LightReport.HeldLightSource.LAMB_DYNAMIC_LIGHTS;
        boolean areCasting = levels != null && LightingSettings.enabled && castShadows();
        return new LightReport.HeldLights(source, isHeldBack(), areCasting, casting().size());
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

    /** What there is for Smooth light, which has none of the light of other mods. Lights that are drawn here aren't part of it. */
    public static List<DynamicLight> shining() {
        return isOwn ? List.of() : lights;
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
        int budget = Math.max(LightingSettings.animatedShadowMapUpdatesPerFrame, 1);

        for (DynamicLight light : behind.subList(0, Math.min(behind.size(), budget))) {
            light.catchUp();
            maps.redraw(light);
            moved++;
        }
    }

    /** Blocks in a section changed. */
    public static void onSectionChanged(RenderSection section, SectionChange change) {
        for (Source source : sources.values()) {
            if (source.light != null && source.light.reaches(section)) {
                source.light.onSectionChanged(section, change);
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
        heaps = Map.of();
        lights = List.of();
        level = null;
        isOwn = false;
        ticksWithoutOther = 0;
        OwnLights.close();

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
        return "sources=" + sources.size() + " casting=" + casting().size() + " moved=" + moved + " filled=" + filled + " shiners=" + OwnLights.shiners().size();
    }
}
