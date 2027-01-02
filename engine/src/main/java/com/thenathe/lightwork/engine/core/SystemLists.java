package com.thenathe.lightwork.engine.core;

import java.util.Arrays;
import java.util.Set;
import java.util.stream.Collectors;

/** System properties that hold a list with commas. */
public final class SystemLists {
    private SystemLists() {
    }

    public static Set<String> read(String property) {
        return Arrays.stream(System.getProperty(property, "").split(","))
                .map(String::trim).filter(entry -> !entry.isEmpty()).collect(Collectors.toUnmodifiableSet());
    }

    /** Whether one of the entries is the id, or its beginning with a star, such as {@code network.*}. */
    public static boolean names(Set<String> entries, String id) {
        return entries.stream().anyMatch(entry -> entry.equals(id)
                || entry.endsWith("*") && id.startsWith(entry.substring(0, entry.length() - 1)));
    }
}
