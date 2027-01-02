package com.thenathe.lightwork.lighting.debug;

import com.thenathe.lightwork.api.VulkanOnly;
import com.thenathe.lightwork.lighting.Lighting;
import com.thenathe.lightwork.lighting.SkyLight;
import com.thenathe.lightwork.lighting.ambient.AmbientLight;
import com.thenathe.lightwork.lighting.render.BlockLightRenderer;
import com.thenathe.lightwork.lighting.render.DrawMode;
import com.thenathe.lightwork.lighting.render.EntityGeometry;
import com.thenathe.lightwork.lighting.render.EntityShadowMaps;
import com.thenathe.lightwork.lighting.render.ShadowMapSlots;
import com.thenathe.lightwork.lighting.render.SkyShadowMapProvider;
import com.thenathe.lightwork.lighting.render.SubtleLightAtlas;
import com.thenathe.lightwork.lighting.render.SubtleLightRenderer;
import com.thenathe.lightwork.lighting.rt.RayTracing;
import com.thenathe.lightwork.lighting.storage.BlockLightStorage;
import com.thenathe.lightwork.lighting.storage.RaytracedLight;
import com.thenathe.lightwork.lighting.storage.SubtleLightSection;
import com.thenathe.lightwork.lighting.storage.SubtleLightStorage;
import com.thenathe.lightwork.lighting.util.ShadowMap;
import java.text.NumberFormat;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.stream.IntStream;
import net.minecraft.ChatFormatting;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.debug.DebugGroup;
import net.minecraft.client.gui.components.debug.DebugScreenDisplayer;
import net.minecraft.client.gui.components.debug.DebugScreenEntry;
import net.minecraft.client.gui.screens.inventory.tooltip.ClientTooltipComponent;
import net.minecraft.client.gui.screens.inventory.tooltip.DefaultTooltipPositioner;
import net.minecraft.network.chat.Component;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import org.jspecify.annotations.Nullable;

public final class LightingDebugInfo implements DebugScreenEntry {
    public static final LightingDebugInfo INSTANCE = new LightingDebugInfo();

    public static final NumberFormat numberFormat = NumberFormat.getInstance();

    private static final DebugGroup group = DebugGroup.Builder.titled("Lightwork lighting").build();

    static {
        numberFormat.setMaximumFractionDigits(2);
    }

    /** The numbers can't be read any faster, and going through all lights for them took a part of every frame. */
    private static final long NANOS_BETWEEN_READS = 100_000_000L;

    private List<String> lines = List.of();
    private long lastRead;

    private LightingDebugInfo() {
    }

    @Override
    public void display(
            DebugScreenDisplayer displayer,
            @Nullable Level serverOrClientLevel,
            @Nullable LevelChunk clientChunk,
            @Nullable LevelChunk serverChunk
    ) {
        if (VulkanOnly.switchedOff()) {
            return;
        }

        long now = System.nanoTime();

        if (lines.isEmpty() || now - lastRead >= NANOS_BETWEEN_READS) {
            lines = readLines();
            lastRead = now;
        }

        displayer.addToGroup(group, lines);
    }

    private static List<String> readLines() {
        var lines = new ArrayList<String>();
        var lights = new ArrayList<RaytracedLight>();

        for (BlockLightStorage storage : Lighting.allBlockLightStorages()) {
            lights.addAll(storage.raytracedLights.values());
            lights.addAll(storage.shadowLights.values());
            lights.addAll(storage.lavaShadows.values());
            lights.addAll(storage.sharedShadows.values());
        }

        var subtleSections = SubtleLightStorage.sections.values();
        long traced = BlockLightRenderer.getVisible().stream().filter(BlockLightRenderer::isTraced).count();

        lines.add("- Sections changed: " + Lighting.getSectionsChangedLastFrame());
        lines.add("- Draw calls: " + Lighting.drawCallsThisFrame + " (" + DrawMode.getCurrent().name().toLowerCase(Locale.ROOT) + ")");

        lines.add(ChatFormatting.UNDERLINE + "Raytraced Lights");
        lines.add("- Collected (this frame): " + BlockLightRenderer.getCollected()
                + " (avg. " + average(lights.stream().mapToInt(light -> light.numCollects)) + ")");
        lines.add("- Updated (this frame): " + BlockLightRenderer.getShadowMaps().getUpdatedMaps()
                + " (avg. " + average(lights.stream().mapToInt(light -> light.numUpdates)) + ")");
        lines.add("- Entity shadows: " + EntityShadowMaps.getCount() + " light(s), " + EntityGeometry.getLastEntryCount() + " model(s)");
        lines.add("- Ray tracing: " + traced + " on screen, " + RayTracing.describe());
        lines.add("- Rendered: " + BlockLightRenderer.getRendered() + "/" + BlockLightRenderer.getTotal()
                + " (" + BlockLightRenderer.getHidden() + " hidden)");

        lines.add(ChatFormatting.UNDERLINE + "Smooth Light and Global Illumination");
        lines.add("- " + AmbientLight.describe());

        lines.add(ChatFormatting.UNDERLINE + "Subtle Lights");
        lines.add("- Updated (this frame): " + SubtleLightRenderer.getUpdated()
                + " (avg. " + average(subtleSections.stream().mapToInt(section -> section.numUpdates)) + ")");
        lines.add("- Rendered: " + SubtleLightRenderer.getRendered() + "/" + subtleSections.size()
                + " (" + SubtleLightAtlas.getPageCount() + " page(s))");

        lines.add(ChatFormatting.UNDERLINE + "Sky Light");

        if (!SkyLight.isRendered()) {
            lines.add("- Not rendered");
        } else if (SkyLight.getShadows() instanceof SkyShadowMapProvider maps) {
            lines.add("- Updated " + maps.getUpdates() + " times");
        }

        lines.add(ChatFormatting.UNDERLINE + "Memory Usage");
        checkCount(lines, "Block lights", RaytracedLight.getCount(), lights.size());
        checkCount(lines, "Subtle light sections", SubtleLightSection.getCount(), subtleSections.size());
        lines.add("- Shadow maps: " + BlockLightRenderer.getShadowMaps().getSolidPages().getUsed() + " and "
                + BlockLightRenderer.getShadowMaps().getTranslucentPages().getUsed() + " with colour, " + ShadowMap.getCount() + " texture(s)");

        return lines;
    }

    private static void checkCount(List<String> lines, String type, int actual, int expected) {
        if (actual == expected) {
            lines.add("- " + type + ": " + actual);
        } else {
            lines.add("- " + ChatFormatting.RED + ChatFormatting.BOLD + type + ": " + actual
                    + " (Expected " + expected + "! This is a problem, please report it)");
        }
    }

    private static String average(IntStream values) {
        return numberFormat.format(values.average().orElse(0));
    }

    /** The one the player looks at. */
    private static @Nullable RaytracedLight selectedLight() {
        if (Minecraft.getInstance().hitResult instanceof BlockHitResult hit && hit.getType() == HitResult.Type.BLOCK) {
            return Lighting.getBlockLightAt(hit.getBlockPos());
        }

        return null;
    }

    /** Called every tick, so that presses without a selected light aren't kept for the next one. */
    public static void handleInput() {
        while (Lighting.debugReloadSelectedLight.consumeClick()) {
            RaytracedLight light = selectedLight();

            if (light != null) {
                light.collectDirty = true;
                BlockLightRenderer.invalidate(light);
            }
        }
    }

    public static void displayExtra(GuiGraphicsExtractor graphics) {
        var minecraft = Minecraft.getInstance();

        if (minecraft.hitResult != null && minecraft.hitResult.getType() == HitResult.Type.BLOCK) {
            RaytracedLight light = selectedLight();

            if (light != null) {
                showTooltip(graphics, describe(light));
            }
        } else if (SkyLight.isRendered() && minecraft.getCameraEntity() != null) {
            var lookAngle = minecraft.getCameraEntity().getLookAngle().toVector3f();

            if (SkyLight.getLightDirection().dot(lookAngle) > 0.98f) {
                showTooltip(graphics, describeSkyLight());
            }
        }
    }

    private static List<ClientTooltipComponent> describe(RaytracedLight light) {
        var shadows = BlockLightRenderer.getShadowMaps();
        ShadowMapSlots.Slot solid = shadows.getSolidSlot(light);
        ShadowMapSlots.Slot translucent = shadows.getTranslucentSlot(light);
        int sectionCount = light.getSections().values().stream().mapToInt(List::size).sum();
        var lines = new ArrayList<ClientTooltipComponent>();

        lines.add(line("Raytraced Light at x=" + light.pos.getX() + ", y=" + light.pos.getY() + ", z=" + light.pos.getZ()));
        lines.add(line(Component.literal("- Block: ").append(light.state.getBlock().getName())));
        lines.add(line("- Crosses " + light.getSections().size() + " region(s), " + sectionCount + " section(s)"));
        lines.add(line("- Collected " + light.numCollects + " times" + (light.collectDirty ? " (dirty)" : "")));
        lines.add(line("- Updated " + light.numUpdates + " times" + (solid != null && shadows.isDirty(light) ? " (dirty)" : "")));

        if (!light.getAnimatedTextures().isEmpty()) {
            lines.add(line("- " + light.getAnimatedTextures().size() + " animated texture(s)"));
        }

        if (solid != null) {
            lines.add(line("Shadow Map:"));
            lines.add(new ShadowMapTooltipComponent(shadows.getSolidPages().page(solid).getDepth(), solid.area(), 288));
        }

        if (translucent == null) {
            lines.add(line("No translucent"));
        } else {
            lines.add(line("Has translucent"));
            lines.add(new ShadowMapTooltipComponent(shadows.getTranslucentPages().page(translucent).getColor(), translucent.area(), 288));
        }

        lines.add(line(Component.literal("Press ").append(Lighting.debugReloadSelectedLight.getTranslatedKeyMessage()).append(" to force reload this light")));
        return lines;
    }

    private static List<ClientTooltipComponent> describeSkyLight() {
        var lines = new ArrayList<ClientTooltipComponent>();
        lines.add(line("Sky Light"));
        lines.add(line("- Direction: " + SkyLight.getLightDirection().toString(numberFormat)));
        lines.add(line("- Color: " + SkyLight.getLightColor().toString(numberFormat)));

        if (SkyLight.getShadows() instanceof SkyShadowMapProvider maps && maps.getSolidMap() != null) {
            lines.add(line("Shadow Map:"));
            lines.add(new ShadowMapTooltipComponent(maps.getSolidMap().getDepth(), 256));
        }

        return lines;
    }

    private static void showTooltip(GuiGraphicsExtractor graphics, List<ClientTooltipComponent> lines) {
        graphics.tooltip(
                Minecraft.getInstance().font,
                lines,
                graphics.guiWidth() / 2,
                graphics.guiHeight() / 2,
                DefaultTooltipPositioner.INSTANCE,
                null,
                0
        );
    }

    private static ClientTooltipComponent line(String text) {
        return line(Component.literal(text));
    }

    private static ClientTooltipComponent line(Component text) {
        return ClientTooltipComponent.create(text.getVisualOrderText());
    }
}
