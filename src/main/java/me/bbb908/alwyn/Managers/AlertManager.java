package me.bbb908.alwyn.Managers;

import org.bukkit.entity.Player;

import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Tracks which players have muted their own Alwyn alerts.
 */
public final class AlertManager {

    private final Set<UUID> disabled = ConcurrentHashMap.newKeySet();

    public boolean isEnabled(Player player) {
        return !disabled.contains(player.getUniqueId());
    }

    /**
     * @return true when alerts are enabled after toggling, false when muted.
     */
    public boolean toggle(Player player) {
        UUID uuid = player.getUniqueId();
        if (disabled.remove(uuid)) {
            return true;
        }

        disabled.add(uuid);
        return false;
    }
}
