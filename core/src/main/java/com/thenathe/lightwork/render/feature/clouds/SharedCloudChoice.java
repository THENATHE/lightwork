package com.thenathe.lightwork.render.feature.clouds;

import com.thenathe.layeredclouds.FairClouds;
import com.thenathe.layeredclouds.LayeredChunks;
import com.thenathe.layeredclouds.LayeredLevels;
import com.thenathe.layeredclouds.SharedCloudSettings;
import com.thenathe.lightwork.config.AlwaysOn;
import com.thenathe.lightwork.config.FloatOption;
import com.thenathe.lightwork.config.LightworkConfig;
import com.thenathe.lightwork.config.LightworkOptions;
import com.thenathe.lightwork.config.LightworkOptions.Clouds;
import java.util.Arrays;
import java.util.List;

/**
 * Lightwork's cloud choice, Layered levels and Layered fair-weather settings in the registry it shares with Almanac
 * (Layered Clouds' {@link SharedCloudSettings}). Lightwork registers above Almanac, so with both installed Lightwork
 * draws the clouds and its settings decide: Almanac's screen shows and changes {@code sky.clouds},
 * {@code sky.cloud_levels}, the density and size rows and {@code sky.cloud_detail} through this holder, and a change on Lightwork's own screen tells Almanac's. Almanac's own saved choice is left alone, for
 * when Lightwork is removed.
 */
public final class SharedCloudChoice implements SharedCloudSettings.Holder {
    /** Above Almanac's 0: Lightwork draws the clouds whenever it is installed. */
    private static final int PRIORITY = 100;
    private static final SharedCloudChoice INSTANCE = new SharedCloudChoice();
    /** The name the mods shared for the Dynamic clouds, which another mod may still set. */
    private static final String FORMER_DYNAMIC_KIND = "volumetric";

    private SharedCloudChoice() {
    }

    /** Registers the holder once the options exist, and passes on changes made on Lightwork's screen. */
    public static void register() {
        SharedCloudSettings.register(INSTANCE, PRIORITY);
        LightworkOptions.CLOUDS.addListener((before, after) -> SharedCloudSettings.changed());
        LightworkOptions.CLOUD_LEVELS.addListener((before, after) -> SharedCloudSettings.changed());
        for (FloatOption option : List.of(LightworkOptions.CLOUD_DENSITY, LightworkOptions.CLOUD_LARGEST,
                LightworkOptions.CLOUD_SIZE_VARIATION, LightworkOptions.CLOUD_TALL, LightworkOptions.CLOUD_CLEAR_PATCHES,
                LightworkOptions.CLOUD_DETAIL)) {
            option.addListener((before, after) -> SharedCloudSettings.changed());
        }
    }

    /**
     * The Layered clouds' fair-weather settings as the Sky page's rows have them, in whole percent, with Layered Clouds
     * 1.9.0's meaning: the sizes and amounts they always had, drawn as heaps of puffs in many forms.
     */
    public static FairClouds fairCloudsNow() {
        FairClouds.Shapes shapes = AlwaysOn.PUFFED_CLOUDS.isOn() ? FairClouds.Shapes.ONE_NINE : FairClouds.Shapes.ONE_FOUR;
        return new FairClouds(percent(LightworkOptions.CLOUD_DENSITY), AlwaysOn.SHARED_CLOUD_DENSITY.isOn(),
            percent(LightworkOptions.CLOUD_LARGEST), percent(LightworkOptions.CLOUD_SIZE_VARIATION), percent(LightworkOptions.CLOUD_TALL),
            percent(LightworkOptions.CLOUD_CLEAR_PATCHES)).withShapes(shapes);
    }

    /** The Layered clouds' detail as the Sky page's row has it, in whole percent. */
    public static int detailNow() {
        return percent(LightworkOptions.CLOUD_DETAIL);
    }

    /**
     * Sets the Sky page's rows to fair-weather settings, without saving; Clear patches only from settings that keep one. The
     * levels share the density whatever these settings say, as there is no row for that.
     */
    public static void applyFairClouds(FairClouds fair) {
        LightworkOptions.CLOUD_DENSITY.set(fair.density() / 100.0f);
        LightworkOptions.CLOUD_LARGEST.set(fair.largest() / 100.0f);
        LightworkOptions.CLOUD_SIZE_VARIATION.set(fair.variation() / 100.0f);
        LightworkOptions.CLOUD_TALL.set(fair.tall() / 100.0f);
        if (fair.keepsClearPatches()) {
            LightworkOptions.CLOUD_CLEAR_PATCHES.set(fair.clearPatches() / 100.0f);
        }
    }

    private static int percent(FloatOption option) {
        return Math.round(option.value() * 100.0f);
    }

    /** The shared name of one of Lightwork's choices. */
    static String kindOf(Clouds clouds) {
        return switch (clouds) {
            case OFF -> SharedCloudSettings.OFF;
            case FLAT -> SharedCloudSettings.FLAT;
            case FANCY -> SharedCloudSettings.FANCY;
            case LAYERED -> SharedCloudSettings.LAYERED;
        };
    }

    @Override
    public String owner() {
        return "lightwork";
    }

    @Override
    public List<String> kinds() {
        return Arrays.stream(Clouds.values()).map(SharedCloudChoice::kindOf).toList();
    }

    @Override
    public String kind() {
        return kindOf(LightworkOptions.CLOUDS.get());
    }

    @Override
    public void setKind(String kind) {
        // The Dynamic clouds went with 26.4; the Layered clouds take their place. The name is spelled
        // out here, as the library's constant for it is on its way out.
        if (FORMER_DYNAMIC_KIND.equals(kind)) {
            kind = SharedCloudSettings.LAYERED;
        }
        for (Clouds clouds : Clouds.values()) {
            if (kindOf(clouds).equals(kind)) {
                LightworkOptions.CLOUDS.set(clouds);
                LightworkConfig.saveIfChanged();
                return;
            }
        }
    }

    @Override
    public int levels() {
        return LightworkOptions.CLOUD_LEVELS.get();
    }

    @Override
    public void setLevels(int levels) {
        LightworkOptions.CLOUD_LEVELS.set(Math.clamp(levels, 1, LayeredLevels.MOST_LEVELS));
        LightworkConfig.saveIfChanged();
    }

    @Override
    public FairClouds fairClouds() {
        return fairCloudsNow();
    }

    @Override
    public void setFairClouds(FairClouds fairClouds) {
        applyFairClouds(fairClouds);
        LightworkConfig.saveIfChanged();
    }

    @Override
    public boolean keepsDetail() {
        return true;
    }

    @Override
    public int detail() {
        return detailNow();
    }

    @Override
    public void setDetail(int detail) {
        LightworkOptions.CLOUD_DETAIL.set(Math.clamp(detail, LayeredChunks.LEAST_DETAIL, LayeredChunks.MOST_DETAIL) / 100.0f);
        LightworkConfig.saveIfChanged();
    }
}
