package com.thenathe.litelights.api;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

import java.util.ArrayList;
import java.util.List;
import org.junit.jupiter.api.Test;

class DeviceClosingTest {
    /** Whatever a module leaves on the device outlives it, so one that fails mustn't keep the others from hearing of it. */
    @Test
    void everyModuleHearsOfItAlthoughOneFails() {
        List<String> heard = new ArrayList<>();
        ModuleEvents.DEVICE_CLOSING.register(() -> heard.add("first"));
        ModuleEvents.DEVICE_CLOSING.register(() -> {
            throw new IllegalStateException("second");
        });
        ModuleEvents.DEVICE_CLOSING.register(() -> heard.add("third"));

        IllegalStateException failure = assertThrows(IllegalStateException.class, () -> ModuleEvents.DEVICE_CLOSING.invoker().onDeviceClosing());
        assertEquals("second", failure.getMessage());
        assertEquals(List.of("first", "third"), heard);
    }
}
