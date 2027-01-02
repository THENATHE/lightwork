package com.thenathe.lightwork.lighting.surface;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.mojang.logging.LogUtils;
import com.thenathe.lightwork.api.FormerNames;
import com.thenathe.lightwork.lighting.SurfaceKind;
import com.thenathe.lightwork.lighting.surface.SurfaceHeights.Shape;
import java.util.HashMap;
import java.util.Locale;
import java.util.Map;
import net.minecraft.resources.FileToIdConverter;
import net.minecraft.resources.Identifier;
import net.minecraft.server.packs.resources.ResourceManager;
import net.minecraft.server.packs.resources.ResourceManagerReloadListener;
import org.slf4j.Logger;

/**
 * Reads {@code rtx/surface/<block>.json}, where a resource pack can say what a block's surface is like if
 * {@link SurfaceMaterial#of} gets it wrong, or what its texture shows. Everything in it can be left out.
 */
public final class SurfaceFiles implements ResourceManagerReloadListener {
    private static final Logger LOGGER = LogUtils.getLogger();
    private static final FileToIdConverter LISTER = FileToIdConverter.json("rtx/surface");

    /** What a file changes, null for what it leaves out. */
    record Change(Float roughness, Float relief, Shape shape, Identifier heights) {
        SurfaceMaterial apply(SurfaceMaterial material) {
            // whoever set how deep a surface is or what it shows has looked at the result, which has to stay as it was then
            boolean isGiven = relief != null || shape != null;

            return new SurfaceMaterial(
                    roughness == null ? material.roughness() : roughness,
                    relief == null ? material.relief() : relief,
                    shape == null ? material.shape() : shape,
                    isGiven ? SurfaceKind.GIVEN : material.kind(),
                    isGiven ? 1.0F : material.strength()
            );
        }
    }

    // replaced as a whole
    private static volatile Map<Identifier, Change> changes = Map.of();

    static Map<Identifier, Change> changes() {
        return changes;
    }

    static Change parse(JsonObject json) {
        JsonElement shape = json.get("shape");
        JsonElement heights = json.get("height");

        return new Change(
                readNumber(json, "roughness", 0.0F, 1.0F),
                readNumber(json, "relief", -2.0F, 2.0F),
                shape == null ? null : Shape.valueOf(shape.getAsString().toUpperCase(Locale.ROOT)),
                heights == null ? null : FormerNames.current(Identifier.parse(heights.getAsString()))
        );
    }

    private static Float readNumber(JsonObject json, String name, float min, float max) {
        JsonElement value = json.get(name);
        return value == null ? null : (Float) Math.clamp(value.getAsFloat(), min, max);
    }

    @Override
    public void onResourceManagerReload(ResourceManager manager) {
        var loaded = new HashMap<Identifier, Change>();

        LISTER.listMatchingResources(manager).forEach((file, resource) -> {
            try (var reader = resource.openAsReader()) {
                loaded.put(LISTER.fileToId(file), parse(JsonParser.parseReader(reader).getAsJsonObject()));
            } catch (Exception e) {
                LOGGER.error("(Lightwork lighting) Skipping surface {} from {}", file, resource.sourcePackId(), e);
            }
        });

        changes = loaded;
    }
}
