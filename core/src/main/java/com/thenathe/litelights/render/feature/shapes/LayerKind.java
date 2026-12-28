package com.thenathe.litelights.render.feature.shapes;

import com.thenathe.litelights.render.RenderSettings;
import com.thenathe.litelights.render.RenderSettingsAccess;
import net.minecraft.client.renderer.entity.layers.CatCollarLayer;
import net.minecraft.client.renderer.entity.layers.DrownedOuterLayer;
import net.minecraft.client.renderer.entity.layers.FrostbiteOuterLayer;
import net.minecraft.client.renderer.entity.layers.RenderLayer;
import net.minecraft.client.renderer.entity.layers.RopesLayer;
import net.minecraft.client.renderer.entity.layers.SheepWoolLayer;
import net.minecraft.client.renderer.entity.layers.SkeletonClothingLayer;
import net.minecraft.client.renderer.entity.layers.VillagerProfessionLayer;
import net.minecraft.client.renderer.entity.layers.WolfCollarLayer;
import net.minecraft.client.resources.model.EquipmentClientInfo;
import org.jspecify.annotations.Nullable;

/** The kinds of worn layers, each with a row of its own. */
public enum LayerKind {
    WORN_ARMOUR,
    /** One row for all of it: a saddle is drawn right on top of the armour below, and has to stay there. */
    ANIMAL_GEAR,
    CLOTHING,
    PLAYER_SKIN;

    public boolean isOn() {
        RenderSettings.Shapes shapes = RenderSettingsAccess.current().shapes();
        return switch (this) {
            case WORN_ARMOUR -> shapes.wornArmour();
            case ANIMAL_GEAR -> shapes.animalGear();
            case CLOTHING -> shapes.clothing();
            case PLAYER_SKIN -> shapes.playerSkins();
        };
    }

    /** Null for wings, which are drawn as thin boxes with a back and edges already. */
    public static @Nullable LayerKind of(EquipmentClientInfo.LayerType type) {
        return switch (type) {
            case HUMANOID, HUMANOID_LEGGINGS, HUMANOID_BABY -> WORN_ARMOUR;
            case WINGS -> null;
            default -> ANIMAL_GEAR;
        };
    }

    /** Null for layers that are light, paint or a skin of their own. Worn equipment is found where it is drawn instead. */
    public static @Nullable LayerKind of(RenderLayer<?, ?> layer) {
        return switch (layer) {
            case SkeletonClothingLayer<?, ?> clothes -> CLOTHING;
            case DrownedOuterLayer clothes -> CLOTHING;
            case FrostbiteOuterLayer clothes -> CLOTHING;
            case VillagerProfessionLayer<?, ?> clothes -> CLOTHING;
            case SheepWoolLayer wool -> CLOTHING;
            case CatCollarLayer collar -> ANIMAL_GEAR;
            case WolfCollarLayer collar -> ANIMAL_GEAR;
            case RopesLayer<?> ropes -> ANIMAL_GEAR;
            default -> null;
        };
    }
}
