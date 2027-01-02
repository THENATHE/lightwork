package com.thenathe.lightwork.engine.client;

import com.thenathe.lightwork.engine.core.CheckMode;
import com.thenathe.lightwork.engine.core.Counter;
import java.util.ArrayList;
import java.util.Collection;
import java.util.List;
import java.util.function.Function;
import java.util.function.Supplier;

/**
 * The sorted player list. Sorting compares names letter by letter and asks for teams over and over, each frame the list is
 * open. This looks at what the order depends on once per player, and sorts only if any of it is new.
 */
public final class TabListCache<P> {
    /** What the order of a player depends on, apart from the name, which never changes. */
    public record Place(int order, boolean isSpectator, String team) {
    }

    private static final Counter REUSED = Counter.of("client.tab_list_cache.reused");
    private static final Counter SORTED = Counter.of("client.tab_list_cache.sorted");

    private final Function<P, Place> placeOf;
    private final List<P> players = new ArrayList<>();
    private final List<Place> places = new ArrayList<>();
    private List<P> sorted = List.of();

    public TabListCache(Function<P, Place> placeOf) {
        this.placeOf = placeOf;
    }

    public List<P> get(Collection<P> listed, Supplier<List<P>> vanilla) {
        if (!ClientRows.TAB_LIST_CACHE.isActive()) {
            forget();
            return vanilla.get();
        }
        if (updatePlaces(listed)) {
            SORTED.add();
            sorted = vanilla.get();
            return sorted;
        }
        REUSED.add();
        return CheckMode.isOn() ? CheckMode.compare(ClientRows.TAB_LIST_CACHE, "the player list", sorted, vanilla) : sorted;
    }

    /** Players are the same objects for as long as they are in the list, which goes through them in the same order. */
    private boolean updatePlaces(Collection<P> listed) {
        boolean isNew = listed.size() != players.size();
        int index = 0;
        for (P player : listed) {
            Place place = placeOf.apply(player);
            if (index == players.size()) {
                players.add(player);
                places.add(place);
                isNew = true;
            } else if (players.get(index) != player || !places.get(index).equals(place)) {
                players.set(index, player);
                places.set(index, place);
                isNew = true;
            }
            index++;
        }
        players.subList(index, players.size()).clear();
        places.subList(index, places.size()).clear();
        return isNew;
    }

    public void forget() {
        players.clear();
        places.clear();
        sorted = List.of();
    }
}
