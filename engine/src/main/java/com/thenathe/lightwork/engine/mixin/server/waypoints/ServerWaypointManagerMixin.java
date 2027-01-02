package com.thenathe.lightwork.engine.mixin.server.waypoints;

import com.google.common.collect.Table;
import com.thenathe.lightwork.engine.server.ServerRows;
import com.thenathe.lightwork.engine.server.waypoints.LateWaypoints;
import java.util.Optional;
import java.util.Set;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.waypoints.ServerWaypointManager;
import net.minecraft.world.level.gamerules.GameRules;
import net.minecraft.world.waypoints.WaypointTransmitter;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Only the updates after a move wait. Whoever comes, goes, hides or shows up is on the bar or off it at once. */
@Mixin(ServerWaypointManager.class)
abstract class ServerWaypointManagerMixin implements LateWaypoints.Holder, LateWaypoints.Bar<ServerPlayer, WaypointTransmitter> {
    @Shadow
    @Final
    private Set<WaypointTransmitter> waypoints;

    @Shadow
    @Final
    private Set<ServerPlayer> players;

    @Shadow
    @Final
    private Table<ServerPlayer, WaypointTransmitter, WaypointTransmitter.Connection> connections;

    @Unique
    private final LateWaypoints<ServerPlayer, WaypointTransmitter> lightwork$moved = new LateWaypoints<>();

    @Shadow
    private void createConnection(ServerPlayer player, WaypointTransmitter waypoint) {
    }

    @Shadow
    private void updateConnection(ServerPlayer player, WaypointTransmitter waypoint, WaypointTransmitter.Connection connection) {
    }

    @Inject(method = "updateWaypoint", at = @At("HEAD"), cancellable = true)
    private void lightwork$markWaypoint(WaypointTransmitter waypoint, CallbackInfo info) {
        if (ServerRows.LOCATOR_BAR.isActive()) {
            lightwork$moved.waypointMoved(waypoint);
            info.cancel();
        }
    }

    @Inject(method = "updatePlayer", at = @At("HEAD"), cancellable = true)
    private void lightwork$markPlayer(ServerPlayer player, CallbackInfo info) {
        if (ServerRows.LOCATOR_BAR.isActive()) {
            lightwork$moved.playerMoved(player);
            info.cancel();
        }
    }

    @Override
    public void lightwork$updateMoved() {
        lightwork$moved.update(this);
    }

    @Override
    public Set<ServerPlayer> lightwork$players() {
        return players;
    }

    @Override
    public Set<WaypointTransmitter> lightwork$waypoints() {
        return waypoints;
    }

    @Override
    public void lightwork$update(ServerPlayer player, WaypointTransmitter waypoint) {
        lightwork$updateOnce(player, waypoint);
        // the game tells about a chunk that came into view first, and about the exact place with the next move
        if (lightwork$isBehind(player, waypoint)) {
            lightwork$updateOnce(player, waypoint);
        }
    }

    @Unique
    private void lightwork$updateOnce(ServerPlayer player, WaypointTransmitter waypoint) {
        WaypointTransmitter.Connection connection = connections.get(player, waypoint);
        if (connection == null) {
            createConnection(player, waypoint);
        } else {
            updateConnection(player, waypoint, connection);
        }
    }

    @Override
    public boolean lightwork$isBehind(ServerPlayer player, WaypointTransmitter waypoint) {
        if (player == waypoint || !player.level().getGameRules().get(GameRules.LOCATOR_BAR)) {
            return false;
        }
        WaypointTransmitter.Connection connection = connections.get(player, waypoint);
        if (connection != null && !connection.isBroken()) {
            return false;
        }
        // right after a jump over a long way the game takes a connection it has just made for a broken one, and makes the same again
        Optional<WaypointTransmitter.Connection> next = waypoint.makeWaypointConnectionWith(player);
        return connection == null ? next.isPresent() : next.isEmpty() || next.get().getClass() != connection.getClass();
    }
}
