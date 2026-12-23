package com.thenathe.headroom.server.waypoints;

import com.thenathe.headroom.core.CheckMode;
import com.thenathe.headroom.core.Counter;
import com.thenathe.headroom.server.ServerRows;
import java.util.LinkedHashSet;
import java.util.Set;

/**
 * Who moved since the locator bar was brought up to date, for one world. A player that moves changes what everybody sees
 * and what they see themselves, and the game goes through all of that for every single move. The marks wait for the end of
 * the tick instead, where each pair is looked at once, before the tick's packets are sent.
 *
 * @param <P> players, who see the bar
 * @param <W> what is on the bar
 */
public final class LateWaypoints<P, W> {
    private static final Counter MOVES = Counter.of("server.locator_bar.moves");
    private static final Counter PAIRS = Counter.of("server.locator_bar.pairs");

    /** The game's own waypoints of the world. */
    public interface Bar<P, W> {
        /** Everybody who sees the bar at the moment. */
        Set<P> headroom$players();

        /** Everything that is on the bar at the moment. */
        Set<W> headroom$waypoints();

        /** Tells the player what is new about the waypoint, if anything. */
        void headroom$update(P player, W waypoint);

        /** Whether the game would have something to tell the player about the waypoint, after {@link #headroom$update}. */
        boolean headroom$isBehind(P player, W waypoint);
    }

    /** Implemented by {@code ServerWaypointManager}. */
    public interface Holder {
        void headroom$updateMoved();
    }

    private final Set<P> movedPlayers = new LinkedHashSet<>();
    private final Set<W> movedWaypoints = new LinkedHashSet<>();

    public void playerMoved(P player) {
        MOVES.add();
        movedPlayers.add(player);
    }

    public void waypointMoved(W waypoint) {
        MOVES.add();
        movedWaypoints.add(waypoint);
    }

    /** Leaves out who is gone by now, which the bar was told about at once. */
    public void update(Bar<P, W> bar) {
        if (movedPlayers.isEmpty() && movedWaypoints.isEmpty()) {
            return;
        }
        movedPlayers.retainAll(bar.headroom$players());
        movedWaypoints.retainAll(bar.headroom$waypoints());
        for (P player : movedPlayers) {
            for (W waypoint : bar.headroom$waypoints()) {
                update(bar, player, waypoint);
            }
        }
        if (!movedWaypoints.isEmpty()) {
            for (P player : bar.headroom$players()) {
                if (!movedPlayers.contains(player)) {
                    for (W waypoint : movedWaypoints) {
                        update(bar, player, waypoint);
                    }
                }
            }
        }
        if (CheckMode.isOn()) {
            compare(bar);
        }
        movedPlayers.clear();
        movedWaypoints.clear();
    }

    private void update(Bar<P, W> bar, P player, W waypoint) {
        PAIRS.add();
        bar.headroom$update(player, waypoint);
    }

    private void compare(Bar<P, W> bar) {
        for (P player : bar.headroom$players()) {
            for (W waypoint : bar.headroom$waypoints()) {
                if (movedPlayers.contains(player) || movedWaypoints.contains(waypoint)) {
                    CheckMode.compare(ServerRows.LOCATOR_BAR, "what a player sees of a waypoint that moved", false, () -> bar.headroom$isBehind(player, waypoint));
                }
            }
        }
    }
}
