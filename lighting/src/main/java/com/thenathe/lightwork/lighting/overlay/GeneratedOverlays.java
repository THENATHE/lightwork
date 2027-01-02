package com.thenathe.lightwork.lighting.overlay;

import com.google.gson.JsonObject;
import com.google.gson.JsonParseException;
import com.google.gson.JsonParser;
import com.mojang.blaze3d.platform.NativeImage;
import com.mojang.logging.LogUtils;
import com.thenathe.lightwork.api.FormerNames;
import com.thenathe.lightwork.lighting.Lighting;
import com.thenathe.lightwork.lighting.mixin.atlas.SpriteContentsAccessor;
import com.thenathe.lightwork.lighting.surface.SurfaceMaps;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import net.minecraft.client.renderer.texture.SpriteContents;
import net.minecraft.resources.FileToIdConverter;
import net.minecraft.resources.Identifier;
import net.minecraft.server.packs.resources.ResourceManager;
import org.jspecify.annotations.Nullable;
import org.slf4j.Logger;

/**
 * Makes the sprites of the material and transmission atlases that no resource pack has a texture for, from the block
 * textures in use and the rules in {@code rtx/<type>/<sprite>.json}. The game's own textures are not part of this mod, and
 * neither is anything made from them.
 */
public final class GeneratedOverlays {
    private static final Logger LOGGER = LogUtils.getLogger();

    private final Map<Identifier, OverlayRule> rules;
    private final ResourceManager resources;
    private final boolean keepsTexture;

    private GeneratedOverlays(ResourceManager resources, Map<Identifier, OverlayRule> rules, boolean keepsTexture) {
        this.resources = resources;
        this.rules = rules;
        this.keepsTexture = keepsTexture;
    }

    /** {@code type} is the name of the atlas, "material" or "transmission". */
    public static GeneratedOverlays load(ResourceManager manager, String type) {
        FileToIdConverter lister = FileToIdConverter.json("rtx/" + type);
        var files = new HashMap<Identifier, JsonObject>();

        lister.listMatchingResources(manager).forEach((file, resource) -> {
            try (var reader = resource.openAsReader()) {
                files.put(lister.fileToId(file), JsonParser.parseReader(reader).getAsJsonObject());
            } catch (Exception e) {
                LOGGER.error("(Lightwork lighting) Skipping {} from {}", file, resource.sourcePackId(), e);
            }
        });

        return new GeneratedOverlays(manager, parse(files), type.equals("transmission"));
    }

    static Map<Identifier, OverlayRule> parse(Map<Identifier, JsonObject> files) {
        var rules = new HashMap<Identifier, OverlayRule>();

        files.forEach((sprite, json) -> {
            try {
                rules.put(sprite, OverlayRule.parse(findLayers(files, sprite)));
            } catch (RuntimeException e) {
                LOGGER.error("(Lightwork lighting) Skipping the rule for {}", sprite, e);
            }
        });

        return rules;
    }

    /** Follows {@code same_as} to the file with the layers. */
    private static JsonObject findLayers(Map<Identifier, JsonObject> files, Identifier sprite) {
        var seen = new HashSet<Identifier>();
        JsonObject json = files.get(sprite);

        while (json.has("same_as")) {
            Identifier other = FormerNames.current(Identifier.parse(json.get("same_as").getAsString()));
            json = files.get(other);

            if (json == null || !seen.add(other)) {
                throw new JsonParseException("same_as leads to " + other + (json == null ? ", which has no rule" : " again"));
            }
        }

        return json;
    }

    /**
     * With the name and size of the block's sprite, or null if nothing is known about it. What a resource pack says about how
     * shiny its texture is goes before the rule, which was made for the game's own.
     */
    public @Nullable SpriteContents create(SpriteContents block) {
        OverlayRule rule = rules.get(block.name());
        int[] shine = keepsTexture ? null : SurfaceMaps.readShine(resources, block.name(), block.width(), block.height());

        if (rule == null && shine == null) {
            return null;
        }

        if (rule == null) {
            rule = OverlayRule.NONE;
        }

        NativeImage texture = ((SpriteContentsAccessor) block).lightwork$originalImage();
        int width = rule.isAnimated() ? texture.getWidth() : block.width();
        int height = rule.isAnimated() ? texture.getHeight() : block.height();
        var texels = new int[width * height];

        for (int index = 0; index < texels.length; index++) {
            texels[index] = texture.getPixel(index % width, index / width);
        }

        int[] painted = OverlayPainter.paint(texels, width, block.width(), block.height(), rule, keepsTexture);

        if (shine != null) {
            OverlayPainter.shine(painted, shine);
        }

        var image = new NativeImage(width, height, false);

        for (int index = 0; index < painted.length; index++) {
            image.setPixel(index % width, index / width, painted[index]);
        }

        return rule.isAnimated() ? Lighting.withImage(block, image) : Lighting.withoutAnimation(block, image);
    }
}
