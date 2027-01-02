package com.thenathe.lightwork.engine.client;

import com.thenathe.lightwork.engine.core.CheckMode;
import com.thenathe.lightwork.engine.core.Counter;
import java.util.List;
import java.util.function.Supplier;
import org.jspecify.annotations.Nullable;

/**
 * The friends list as the game last made it. The game makes the whole list anew each time something asks for it, and it is
 * asked for many times a frame. What it is made from is replaced as a whole when it changes and never edited.
 */
public final class FriendsCache {
    private record Remembered(List<?> source, List<?> friends) {
    }

    private static final Counter REUSED = Counter.of("client.friends_cache.reused");
    private static final Counter MADE = Counter.of("client.friends_cache.made");

    private volatile @Nullable Remembered last;

    @SuppressWarnings("unchecked")
    public <T> List<T> get(List<?> source, Supplier<List<T>> vanilla) {
        if (!ClientRows.FRIENDS_CACHE.isActive()) {
            return vanilla.get();
        }
        Remembered remembered = last;
        if (remembered == null || remembered.source != source) {
            MADE.add();
            List<T> friends = vanilla.get();
            last = new Remembered(source, friends);
            return friends;
        }
        REUSED.add();
        List<T> friends = (List<T>) remembered.friends;
        return CheckMode.isOn() ? CheckMode.compare(ClientRows.FRIENDS_CACHE, "the friends list", friends, vanilla) : friends;
    }
}
