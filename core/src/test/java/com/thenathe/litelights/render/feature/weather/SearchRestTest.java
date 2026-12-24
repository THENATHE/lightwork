package com.thenathe.litelights.render.feature.weather;

import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.assertEquals;

class SearchRestTest {
    private static int searches(SearchRest rest, int ticks, double x, int found) {
        int searches = 0;
        for (int tick = 0; tick < ticks; tick++) {
            if (rest.searchNow(x, 0.0)) {
                searches++;
                rest.searched(100, found);
            }
        }
        return searches;
    }

    @Test
    void restsOnlyWhereNothingIsFound() {
        SearchRest rest = new SearchRest();
        assertEquals(200, searches(rest, 200, 0.0, 1), "there are eaves here");
        assertEquals(SearchRest.PATIENCE, searches(rest, SearchRest.PATIENCE, 0.0, 0));
        assertEquals(20, searches(rest, 20 * SearchRest.RESTING_INTERVAL, 0.0, 0), "one tick in five");
        assertEquals(10, searches(rest, 10, 5.0, 0), "the camera moved on");
    }

    @Test
    void aFindWakesIt() {
        SearchRest rest = new SearchRest();
        searches(rest, SearchRest.PATIENCE, 0.0, 0);
        assertEquals(1 + 10, searches(rest, SearchRest.RESTING_INTERVAL + 10, 0.0, 1));
    }
}
