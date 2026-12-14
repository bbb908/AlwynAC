package me.bbb908.alwyn.Listeners;

import org.bukkit.Location;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.player.PlayerMoveEvent;

public class RotationListener implements Listener {

    @EventHandler
    public void onMove(PlayerMoveEvent event) {
        Location from = event.getFrom();
        Location to = event.getTo();

        // If to is null or no rotation happened, skip
        if (from.getYaw() == to.getYaw() && from.getPitch() == to.getPitch()) {
            return;
        }

        // Calculate Deltas
        float deltaYaw = to.getYaw() - from.getYaw();
        float deltaPitch = to.getPitch() - from.getPitch();

        // Normalize Yaw (Fix wrapping 360 -> 0 issue)
        // If the player turns right past 360, delta might be -350. We want +10.
        if (deltaYaw > 180) deltaYaw -= 360;
        if (deltaYaw < -180) deltaYaw += 360;
    }
}