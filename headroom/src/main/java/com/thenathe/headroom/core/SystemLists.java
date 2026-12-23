package com.thenathe.headroom.core;

import java.util.Arrays;
import java.util.Set;
import java.util.stream.Collectors;

/** System properties that hold a list with commas. */
final class SystemLists {
    private SystemLists() {
    }

    static Set<String> read(String property) {
        return Arrays.stream(System.getProperty(property, "").split(","))
                .map(String::trim).filter(entry -> !entry.isEmpty()).collect(Collectors.toUnmodifiableSet());
    }
}
