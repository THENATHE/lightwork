package com.thenathe.lightwork.engine.vulkan;

import com.thenathe.lightwork.api.LightworkMod;
import java.util.List;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientLifecycleEvents;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.client.Minecraft;
import org.jspecify.annotations.Nullable;
import org.slf4j.Logger;

/**
 * Whether this start of the game is a safe one: with Vanilla lighting, none of the {@link OptionalFeatures}, and no shader from
 * an earlier start. It is after a start that died before the title screen ({@link StartWatch}), and with
 * {@code -Dlightwork.safe=true}. No setting is changed by it.
 *
 * <p>This also writes to the log what the device is about to be made with, which is the last line of a start that dies there.
 */
public final class SafeStart {
    public static final String PROPERTY = "lightwork.safe";
    public static final String FILE_NAME = "lightwork-start.json";

    private static final Logger LOG = LightworkMod.LOG;
    /** The game has two frames on their way to the graphics card at most, so the first one is through when the third is sent. */
    private static final int FRAMES_UNTIL_SHOWN = 3;

    private static volatile boolean isOn;
    private static @Nullable StartWatch watch;
    private static int framesShown;
    private static int framesSinceLoaded;
    private static boolean hasLoaded;

    private SafeStart() {
    }

    /** From the client entrypoint, before anything asks {@link #isOn}. */
    public static void begin() {
        FabricLoader loader = FabricLoader.getInstance();
        String version = loader.getModContainer(LightworkMod.MOD_ID).map(mod -> mod.getMetadata().getVersion().getFriendlyString()).orElse("?");
        LOG.info("Lightwork: version {}, {} {}, Java {}", version, System.getProperty("os.name"), System.getProperty("os.version"),
                System.getProperty("java.version"));
        if (isAskedFor()) {
            // what this start is like says nothing about the next one, so no note is read or written
            isOn = true;
            LOG.warn("Lightwork: a safe start, asked for with -D{}: Vanilla lighting, and nothing extra from the graphics card", PROPERTY);
            return;
        }
        watch = new StartWatch(loader.getConfigDir().resolve(FILE_NAME), version);
        isOn = watch.isSafe();
        if (watch.hasJustFailed()) {
            LOG.warn("Lightwork: the last start of the game ended {} (graphics card: {})",
                    watch.failedStage() == StartWatch.Stage.LOADING ? "while it was loading, before the title screen" : "before its first picture",
                    watch.failedDevice());
        }
        if (isOn) {
            LOG.warn("Lightwork: so this is a safe start: Vanilla lighting, and nothing extra from the graphics card. No setting was changed. "
                    + "The title screen and General in Lightwork's settings have a button for a normal start");
        }
        SlowBuilds.nameEach(watch.failedStarts() > 0 && (watch.hasJustFailed() || !isOn));
        ClientLifecycleEvents.CLIENT_STOPPING.register(client -> watch.gaveUp());
    }

    private static boolean isAskedFor() {
        String value = System.getProperty(PROPERTY);
        return value != null && !value.equalsIgnoreCase("false");
    }

    public static boolean isOn() {
        return isOn;
    }

    /** What is known of earlier starts, or null in one that was asked for with {@link #PROPERTY}. */
    public static @Nullable StartWatch watch() {
        return watch;
    }

    /** Right before the game asks the driver for its device. {@code asked} are our own features it is made with. */
    static void deviceStarting(String device, List<String> asked, List<String> leftOut, boolean isGuarded) {
        LOG.info("Lightwork: making the graphics device on {}, with {}{}", device, asked.isEmpty() ? "nothing extra" : String.join(", ", asked),
                leftOut.isEmpty() ? "" : "; without " + String.join(", ", leftOut));
        if (watch != null) {
            watch.deviceStarting(device, asked, isGuarded);
        }
    }

    /** The driver said no and the game goes on without Vulkan, or stops and says so itself. */
    public static void deviceRefused() {
        if (watch != null) {
            watch.gaveUp();
        }
    }

    /** After every frame. */
    public static void frameShown() {
        if (hasLoaded) {
            return;
        }
        if (framesShown < FRAMES_UNTIL_SHOWN) {
            if (++framesShown == FRAMES_UNTIL_SHOWN) {
                OptionalFeatures.firstFramesShown();
                if (watch != null) {
                    watch.firstFramesShown();
                }
            }
        } else if (Minecraft.getInstance().isGameLoadFinished() && ++framesSinceLoaded == FRAMES_UNTIL_SHOWN) {
            hasLoaded = true;
            if (watch != null) {
                watch.loaded();
            }
        }
    }
}
