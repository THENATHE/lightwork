package com.thenathe.litelights.render.feature.shapes;

import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.PoseStack;
import com.thenathe.litelights.api.ModelShapes;
import com.thenathe.litelights.mixin.shapes.RenderSetupAccessor;
import com.thenathe.litelights.mixin.shapes.RenderTypeAccessor;
import com.thenathe.litelights.mixin.shapes.TextureBindingAccessor;
import com.thenathe.litelights.render.RenderSettings;
import com.thenathe.litelights.render.RenderSettingsAccess;
import java.util.Collections;
import java.util.HashMap;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.model.player.PlayerModel;
import net.minecraft.client.renderer.entity.layers.HumanoidArmorLayer;
import net.minecraft.client.renderer.entity.layers.RenderLayer;
import net.minecraft.client.renderer.entity.state.AvatarRenderState;
import net.minecraft.client.renderer.rendertype.RenderType;
import net.minecraft.client.resources.model.EquipmentAssetManager;
import net.minecraft.client.resources.model.EquipmentClientInfo;
import net.minecraft.core.component.DataComponents;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.component.DyedItemColor;
import net.minecraft.world.item.equipment.EquipmentAsset;
import net.minecraft.world.item.equipment.trim.ArmorTrim;
import org.joml.Vector3f;
import org.jspecify.annotations.Nullable;

/**
 * Finds the {@link LayerShape} for what the game submits. The code around a layer says what kind it is with one of the
 * {@code start} methods, and each model submitted until {@link #end} gets the shape of its texture. All layers of one piece of
 * equipment (dye, trim, shimmer and the outline's marker) get the same shape, because they are drawn on top of each other at
 * the same depth. Only on the render thread.
 */
public final class LayerShapes {
    /** A model whose shape was found as it was submitted. */
    public interface Submit {
        @Nullable LayerShape litelights$shape();
    }

    private record TextureKey(Identifier texture, float thickness, @Nullable PlayerParts parts) {
    }

    private record EquipmentKey(ResourceKey<EquipmentAsset> equipment, EquipmentClientInfo.LayerType type, boolean isDyed,
                                @Nullable ArmorTrim trim, @Nullable Identifier playerTexture) {
    }

    /** The second layer of a player's skin, without the parts of it below a piece of armour. */
    private record PlayerParts(ModelPart root, boolean hasHat, boolean hasJacket, boolean hasSleeves, boolean hasPants) {
    }

    /** Enough for a crowd with a skin each. Past it all are made again. */
    private static final int MOST_SHAPES = 512;

    private static final Map<TextureKey, Optional<LayerShape>> byTexture = new HashMap<>();
    private static final Map<EquipmentKey, Optional<LayerShape>> byEquipment = new HashMap<>();
    private static final Map<PlayerParts, Set<ModelPart>> playerParts = new HashMap<>();
    private static float shapedWith = -1.0F;

    private static @Nullable LayerKind kind;
    /** How many layers there are below this one that started on the same body, and this one. */
    private static int level = 1;
    private static @Nullable PlayerParts partsOfBody;
    private static @Nullable LayerShape equipmentShape;
    private static @Nullable LayerShape building;

    private static final Vector3f place = new Vector3f();

    private LayerShapes() {
    }

    public static void register() {
        ModelShapes.setSource(LayerShapes::submitted);
    }

    /** As resource packs start to load. */
    public static void forget() {
        byTexture.clear();
        byEquipment.clear();
        playerParts.clear();
        TexelMasks.forgetPacks();
    }

    public static void start(LayerKind layerKind, PoseStack pose) {
        equipmentShape = null;
        if (layerKind.isOn() && isNear(pose)) {
            kind = layerKind;
            level = 1;
        }
    }

    public static void start(RenderLayer<?, ?> layer, PoseStack pose) {
        LayerKind layerKind = LayerKind.of(layer);
        if (layerKind != null) {
            start(layerKind, pose);
        }
    }

    /** Villagers wear up to three layers that are all drawn on the body itself, so each one stands out a step further. */
    public static void setLevel(int number) {
        level = Math.max(1, number);
    }

    public static void startPlayer(PlayerModel model, AvatarRenderState state, PoseStack pose) {
        boolean hasChestplate = HumanoidArmorLayer.shouldRender(state.chestEquipment, EquipmentSlot.CHEST);
        boolean hasLeggings = HumanoidArmorLayer.shouldRender(state.legsEquipment, EquipmentSlot.LEGS);
        boolean hasBoots = HumanoidArmorLayer.shouldRender(state.feetEquipment, EquipmentSlot.FEET);
        // leggings have a belt around the body
        startSkin(new PlayerParts(model.root(), state.headEquipment.isEmpty(), !hasChestplate && !hasLeggings, !hasChestplate, !hasLeggings && !hasBoots), pose);
    }

    /** An arm of its own, or a head without a body. */
    public static void startSkin(ModelPart root, PoseStack pose) {
        startSkin(new PlayerParts(root, true, true, true, true), pose);
    }

    private static void startSkin(PlayerParts parts, PoseStack pose) {
        start(LayerKind.PLAYER_SKIN, pose);
        partsOfBody = kind == null ? null : parts;
    }

    public static void startEquipment(EquipmentAssetManager assets, ResourceKey<EquipmentAsset> equipment, EquipmentClientInfo.LayerType type,
                                      ItemStack stack, @Nullable Identifier playerTexture, PoseStack pose) {
        LayerKind layerKind = LayerKind.of(type);
        equipmentShape = null;
        if (layerKind == null || !layerKind.isOn() || !isNear(pose)) {
            return;
        }
        forgetOtherThickness();
        ArmorTrim trim = type == EquipmentClientInfo.LayerType.HUMANOID_BABY ? null : stack.get(DataComponents.TRIM);
        EquipmentKey key = new EquipmentKey(equipment, type, DyedItemColor.getOrDefault(stack, 0) != 0, trim, playerTexture);
        equipmentShape = byEquipment.computeIfAbsent(key, piece -> Optional.ofNullable(shapeOf(piece, assets.get(equipment)))).orElse(null);
        kind = equipmentShape == null ? null : layerKind;
    }

    /** What is drawn on the piece of equipment before, such as the cracks of wolf armour. */
    public static void startOnEquipment() {
        kind = equipmentShape == null ? null : LayerKind.ANIMAL_GEAR;
    }

    /** The equipment's shape stays for {@link #startOnEquipment}. */
    public static void end() {
        kind = null;
        partsOfBody = null;
    }

    /** Another mob's must not get the shape of this one's equipment. */
    public static void endLayer() {
        end();
        equipmentShape = null;
    }

    /** The shape for a model with this texture that is submitted right now. */
    public static @Nullable LayerShape submitted(RenderType renderType) {
        if (kind == null) {
            return null;
        }
        if (equipmentShape != null) {
            return equipmentShape;
        }
        Identifier texture = textureOf(renderType);
        if (texture == null) {
            return null;
        }
        forgetOtherThickness();
        TextureKey key = new TextureKey(texture, thickness() * level, partsOfBody);
        Optional<LayerShape> known = byTexture.get(key);
        if (known != null) {
            return known.orElse(null);
        }
        LayerShape shape = shapeOf(key);
        // a skin may still be on its way
        if (shape != null || TexelMasks.isFromPacks(texture)) {
            byTexture.put(key, Optional.ofNullable(shape));
        }
        return shape;
    }

    public static void startBuilding(@Nullable LayerShape shape) {
        building = shape;
    }

    public static @Nullable LayerShape building() {
        return building;
    }

    private static float thickness() {
        return RenderSettingsAccess.current().shapes().layerThickness();
    }

    private static void forgetOtherThickness() {
        if (shapedWith != thickness() || byTexture.size() + byEquipment.size() > MOST_SHAPES) {
            byTexture.clear();
            byEquipment.clear();
            playerParts.clear();
            shapedWith = thickness();
        }
    }

    /** Where a pose starts at the camera. In menus it doesn't. */
    static boolean isInLevel() {
        return RenderSystem.isRenderingLevel;
    }

    /** Menus and the hand are always near. */
    private static boolean isNear(PoseStack pose) {
        if (!isInLevel()) {
            return true;
        }
        RenderSettings.Shapes shapes = RenderSettingsAccess.current().shapes();
        pose.last().pose().getTranslation(place);
        return place.lengthSquared() <= shapes.distance() * shapes.distance();
    }

    private static @Nullable LayerShape shapeOf(TextureKey key) {
        TexelMask mask = TexelMasks.of(key.texture());
        if (mask == null) {
            return null;
        }
        Set<ModelPart> parts = key.parts() == null ? null : playerParts.computeIfAbsent(key.parts(), LayerShapes::partsOf);
        return parts != null && parts.isEmpty() ? null : new LayerShape(mask, key.thickness(), parts);
    }

    private static Set<ModelPart> partsOf(PlayerParts chosen) {
        Set<ModelPart> parts = Collections.newSetFromMap(new IdentityHashMap<>());
        var lookup = chosen.root().createPartLookup();
        List<String> names = List.of("hat", "jacket", "left_sleeve", "right_sleeve", "left_pants", "right_pants");
        List<Boolean> isShown = List.of(chosen.hasHat(), chosen.hasJacket(), chosen.hasSleeves(), chosen.hasSleeves(), chosen.hasPants(), chosen.hasPants());
        for (int index = 0; index < names.size(); index++) {
            ModelPart part = lookup.apply(names.get(index));
            if (part != null && isShown.get(index)) {
                parts.add(part);
            }
        }
        return parts;
    }

    /** All textures of a piece together, so that each of its layers ends where the outermost one does. */
    private static @Nullable LayerShape shapeOf(EquipmentKey piece, EquipmentClientInfo equipment) {
        TexelMask together = null;
        for (EquipmentClientInfo.Layer layer : equipment.getLayers(piece.type())) {
            boolean isLeftOut = layer.dyeable().isPresent() && !piece.isDyed() && layer.dyeable().get().colorWhenUndyed().isEmpty();
            if (isLeftOut) {
                continue;
            }
            Identifier texture = layer.usePlayerTexture() && piece.playerTexture() != null ? piece.playerTexture() : layer.getTextureLocation(piece.type());
            TexelMask mask = TexelMasks.of(texture);
            if (mask == null) {
                return null;
            }
            together = together == null ? mask : together.with(mask);
        }
        if (together == null) {
            return null;
        }
        if (piece.trim() != null) {
            TexelMask pattern = TexelMasks.of(trimTexture(piece, equipment));
            together = pattern == null ? together : together.with(pattern);
        }
        return new LayerShape(together, thickness(), null);
    }

    private static Identifier trimTexture(EquipmentKey piece, EquipmentClientInfo equipment) {
        Identifier pattern = piece.trim().pattern().value().assetId();
        for (EquipmentClientInfo.TrimOverride override : equipment.trimOverrides()) {
            if (override.predicate().matches(piece.trim())) {
                pattern = override.textureId().orElse(pattern);
                break;
            }
        }
        return pattern.withPath(path -> "textures/" + piece.type().trimAssetPrefix() + "/" + path + ".png");
    }

    private static @Nullable Identifier textureOf(RenderType renderType) {
        Object binding = ((RenderSetupAccessor) (Object) ((RenderTypeAccessor) renderType).litelights$setup()).litelights$textures().get("Sampler0");
        return binding == null ? null : ((TextureBindingAccessor) binding).litelights$location();
    }
}
