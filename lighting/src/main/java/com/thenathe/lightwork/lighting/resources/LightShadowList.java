package com.thenathe.lightwork.lighting.resources;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.mojang.logging.LogUtils;
import com.thenathe.lightwork.lighting.Lighting;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.Identifier;
import net.minecraft.server.packs.resources.Resource;
import net.minecraft.server.packs.resources.ResourceManager;
import net.minecraft.tags.TagKey;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import org.jspecify.annotations.Nullable;
import org.slf4j.Logger;

/**
 * The blocks whose light is an exception to {@link LightShadowRule}, from {@code assets/lightwork/rtx/light_shadows.json}:
 * those under {@code casts} cast shadows whatever the rule says, and those under {@code never} don't. An entry is a block, or
 * a tag with a # in front. Every resource pack can have the file, and what a higher pack says of a block counts. A block that
 * is named itself goes before its tags.
 */
public final class LightShadowList {
    // not Lighting.id, as that class needs the game to be running
    public static final Identifier FILE = Identifier.fromNamespaceAndPath(Lighting.MOD_ID, "rtx/light_shadows.json");
    public static final LightShadowList EMPTY = new LightShadowList();
    private static final Logger LOGGER = LogUtils.getLogger();

    private final Map<Identifier, Boolean> blocks = new HashMap<>();
    /** The topmost pack's last. */
    private final List<TagEntry> tags = new ArrayList<>();

    private LightShadowList() {
    }

    private record TagEntry(TagKey<Block> tag, boolean casts) {
    }

    /** A file that isn't valid is logged and left out. */
    public static LightShadowList read(ResourceManager manager) {
        LightShadowList list = new LightShadowList();

        for (Resource resource : manager.getResourceStack(FILE)) {
            try (var reader = resource.openAsReader()) {
                JsonObject json = JsonParser.parseReader(reader).getAsJsonObject();
                list.add(json.getAsJsonArray("never"), false);
                list.add(json.getAsJsonArray("casts"), true);
            } catch (Exception e) {
                LOGGER.error("(Lightwork lighting) Skipping {} from {}", FILE, resource.sourcePackId(), e);
            }
        }

        return list;
    }

    private void add(@Nullable JsonArray entries, boolean casts) {
        if (entries == null) {
            return;
        }

        for (JsonElement entry : entries) {
            String name = entry.getAsString();

            if (name.startsWith("#")) {
                tags.add(new TagEntry(TagKey.create(Registries.BLOCK, Identifier.parse(name.substring(1))), casts));
            } else {
                blocks.put(Identifier.parse(name), casts);
            }
        }
    }

    /** Whether the light of a block casts shadows, or null for one that is no exception. */
    public @Nullable Boolean casts(BlockState state) {
        Boolean itself = blocks.get(BuiltInRegistries.BLOCK.getKey(state.getBlock()));

        if (itself != null) {
            return itself;
        }

        for (TagEntry entry : tags.reversed()) {
            if (state.is(entry.tag)) {
                return entry.casts;
            }
        }

        return null;
    }
}
