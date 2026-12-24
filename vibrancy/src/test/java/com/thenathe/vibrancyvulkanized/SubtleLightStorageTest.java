package com.thenathe.vibrancyvulkanized;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.thenathe.vibrancyvulkanized.render.SubtleLightFalloff;
import net.caffeinemc.mods.sodium.client.render.chunk.region.RenderRegion;
import net.minecraft.core.SectionPos;
import net.typho.vibrancy.BlockLightType;
import net.typho.vibrancy.storage.SubtleLightStorage;
import net.typho.vibrancy.storage.SubtleLights;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

class SubtleLightStorageTest {
    private static final SubtleLights LIGHT = lights(2);

    private static SubtleLights lights(int x) {
        var builder = new SubtleLights.Builder();
        builder.add(x, 0, 0, new BlockLightType.Subtle.Info(-1, 1F, 0F, SubtleLightFalloff.CENTERED));
        return builder.build();
    }

    @Test
    @DisplayName("sections exist only while a light is in or next to them")
    void sectionsExistOnlyNearLights() {
        var a = SectionPos.of(0, 0, 0);
        var b = SectionPos.of(-2, 0, 0);

        SubtleLightStorage.setLights(a, LIGHT);
        assertEquals(27, SubtleLightStorage.sections.size());

        SubtleLightStorage.setLights(b, LIGHT);
        assertEquals(27 + 18, SubtleLightStorage.sections.size());

        SubtleLightStorage.setLights(a, SubtleLights.NONE);
        assertEquals(27, SubtleLightStorage.sections.size());
        assertTrue(SubtleLightStorage.sections.containsKey(SectionPos.asLong(-1, 0, 0)));
        assertFalse(SubtleLightStorage.sections.containsKey(SectionPos.asLong(1, 0, 0)));

        SubtleLightStorage.onSectionRemoved(b);
        assertTrue(SubtleLightStorage.sections.isEmpty());
    }

    @Test
    @DisplayName("a section without lights that is loaded again is lit by those next to it")
    void aSectionThatIsLoadedAgainIsLit() {
        var lamp = SectionPos.of(8, 0, 0);
        var neighbor = SectionPos.of(9, 0, 0);

        SubtleLightStorage.setLights(lamp, LIGHT);
        SubtleLightStorage.onSectionRemoved(neighbor);
        assertFalse(SubtleLightStorage.sections.containsKey(neighbor.asLong()));

        SubtleLightStorage.setLights(neighbor, SubtleLights.NONE);
        assertTrue(SubtleLightStorage.sections.containsKey(neighbor.asLong()));

        SubtleLightStorage.setLights(SectionPos.of(11, 0, 0), SubtleLights.NONE);
        assertEquals(27, SubtleLightStorage.sections.size());

        SubtleLightStorage.onSectionRemoved(lamp);
        assertTrue(SubtleLightStorage.sections.isEmpty());
    }

    @Test
    @DisplayName("nothing is left around a region that is removed")
    void nothingIsLeftAroundARemovedRegion() {
        // at its border, so that nine of the sections it shines into are in regions that don't exist
        SubtleLightStorage.setLights(SectionPos.of(0, 1, 1), LIGHT);
        assertEquals(27, SubtleLightStorage.sections.size());

        SubtleLightStorage.onRegionRemoved(new RenderRegion(0, 0, 0, null));
        assertTrue(SubtleLightStorage.sections.isEmpty());
    }

    @Test
    @DisplayName("a new mesh with the same lights changes nothing")
    void theSameLightsChangeNothing() {
        var pos = SectionPos.of(0, 5, 0);
        SubtleLightStorage.setLights(pos, LIGHT);
        SubtleLightStorage.sections.values().forEach(section -> section.updateDirty = false);

        SubtleLightStorage.setLights(pos, lights(2));
        assertTrue(SubtleLightStorage.sections.values().stream().noneMatch(section -> section.updateDirty));

        SubtleLightStorage.setLights(pos, lights(3));
        assertTrue(SubtleLightStorage.sections.values().stream().allMatch(section -> section.updateDirty));

        SubtleLightStorage.onSectionRemoved(pos);
        assertTrue(SubtleLightStorage.sections.isEmpty());
    }
}
