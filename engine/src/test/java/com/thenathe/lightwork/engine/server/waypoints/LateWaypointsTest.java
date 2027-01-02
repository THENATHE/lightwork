package com.thenathe.lightwork.engine.server.waypoints;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

class LateWaypointsTest {
    private final List<String> updates = new ArrayList<>();
    private final Set<String> players = new LinkedHashSet<>(List.of("a", "b", "c"));
    private final Set<String> waypoints = new LinkedHashSet<>(List.of("a", "b", "c", "sheep"));
    private final LateWaypoints<String, String> late = new LateWaypoints<>();
    private final LateWaypoints.Bar<String, String> bar = new LateWaypoints.Bar<>() {
        @Override
        public Set<String> lightwork$players() {
            return players;
        }

        @Override
        public Set<String> lightwork$waypoints() {
            return waypoints;
        }

        @Override
        public void lightwork$update(String player, String waypoint) {
            updates.add(player + " sees " + waypoint);
        }

        @Override
        public boolean lightwork$isBehind(String player, String waypoint) {
            return false;
        }
    };

    private void move(String player) {
        late.waypointMoved(player);
        late.playerMoved(player);
    }

    @Test
    @DisplayName("each pair with somebody who moved comes once, however often they moved")
    void onceForEachPair() {
        for (int i = 0; i < 5; i++) {
            move("a");
            move("b");
        }
        late.update(bar);
        assertEquals(List.of("a sees a", "a sees b", "a sees c", "a sees sheep", "b sees a", "b sees b", "b sees c", "b sees sheep", "c sees a", "c sees b"), updates);
        late.update(bar);
        assertEquals(10, updates.size());
    }

    @Test
    @DisplayName("who left in the same tick is not brought back")
    void leavesOutWhoIsGone() {
        move("a");
        late.waypointMoved("sheep");
        players.remove("a");
        waypoints.remove("a");
        late.update(bar);
        assertEquals(List.of("b sees sheep", "c sees sheep"), updates);
    }

    @Test
    @DisplayName("somebody who only sees the bar changes nothing for the others")
    void onlySees() {
        late.playerMoved("c");
        late.update(bar);
        assertEquals(List.of("c sees a", "c sees b", "c sees c", "c sees sheep"), updates);
    }
}
