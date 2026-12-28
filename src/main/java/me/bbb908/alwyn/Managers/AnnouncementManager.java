package me.bbb908.alwyn.Managers;

import me.bbb908.alwyn.Alwyn;
import me.bbb908.alwyn.Checks.CheckSettingsManager;
import org.bukkit.Bukkit;
import org.bukkit.ChatColor;
import org.bukkit.scheduler.BukkitTask;

import java.util.List;
import java.util.Map;

/**
 * Broadcasts anticheat ban and ban-wave totals in Minecraft chat and handles
 * the recurring broadcast of how many players are currently banned.
 */
public final class AnnouncementManager {

    private static final CheckSettingsManager.AnnouncementSettings DEFAULT_SETTINGS =
            new CheckSettingsManager.AnnouncementSettings(
                    true, true, true, 300,
                    "&cAlwyn &0» &f%player% &7has been banned by the anticheat. "
                            + "&c%total% &7player(s) are currently banned by the anticheat.",
                    "&cAlwyn &0» &fBan wave complete: &c%count% &7player(s) banned. "
                            + "&c%total% &7player(s) are currently banned by the anticheat.",
                    "&cAlwyn &0» &c%total% &7player(s) are currently banned by the anticheat.");

    private final Alwyn plugin;

    private volatile CheckSettingsManager.AnnouncementSettings settings = DEFAULT_SETTINGS;
    private BukkitTask intervalTask;
    private int scheduledIntervalSeconds = -1;

    public AnnouncementManager(Alwyn plugin) {
        this.plugin = plugin;
    }

    /**
     * Applies announcement settings and schedules (or cancels) the periodic
     * banned-count broadcast. Must be called on the main server thread.
     */
    public synchronized void configure(CheckSettingsManager.AnnouncementSettings newSettings) {
        this.settings = newSettings == null ? DEFAULT_SETTINGS : newSettings;

        boolean periodic = this.settings.enabled() && this.settings.intervalSeconds() > 0;
        if (!periodic) {
            cancelTask();
            return;
        }

        if (intervalTask != null && scheduledIntervalSeconds == this.settings.intervalSeconds()) {
            return;
        }

        cancelTask();
        long ticks = this.settings.intervalSeconds() * 20L;
        scheduledIntervalSeconds = this.settings.intervalSeconds();
        intervalTask = Bukkit.getScheduler().runTaskTimer(plugin, this::broadcastPeriodic, ticks, ticks);
    }

    public synchronized void shutdown() {
        cancelTask();
        scheduledIntervalSeconds = -1;
    }

    public void announceBan(String playerName) {
        CheckSettingsManager.AnnouncementSettings current = settings;
        if (current == null || !current.enabled() || !current.announceBan()) {
            return;
        }
        StatsManager.Snapshot stats = statsSnapshot();
        String name = playerName == null ? "Unknown" : playerName;
        broadcast(current.banMessage(), Map.of(
                "%player%", name,
                "%count%", "1",
                "%players%", name,
                "%total%", Integer.toString(stats.bannedPlayers()),
                "%total-bans%", Long.toString(stats.totalBans())
        ));
    }

    public void announceBanWave(List<String> bannedPlayerNames) {
        CheckSettingsManager.AnnouncementSettings current = settings;
        if (current == null || !current.enabled() || !current.announceBanWave()) {
            return;
        }
        List<String> names = bannedPlayerNames == null ? List.of() : bannedPlayerNames;
        StatsManager.Snapshot stats = statsSnapshot();
        String players = names.isEmpty() ? "None" : String.join(", ", names);
        broadcast(current.banWaveMessage(), Map.of(
                "%player%", names.isEmpty() ? "Unknown" : names.get(0),
                "%count%", Integer.toString(names.size()),
                "%players%", players,
                "%total%", Integer.toString(stats.bannedPlayers()),
                "%total-bans%", Long.toString(stats.totalBans())
        ));
    }

    private void broadcastPeriodic() {
        CheckSettingsManager.AnnouncementSettings current = settings;
        if (current == null || !current.enabled() || current.intervalSeconds() <= 0) {
            return;
        }
        StatsManager.Snapshot stats = statsSnapshot();
        broadcast(current.intervalMessage(), Map.of(
                "%player%", "",
                "%count%", Integer.toString(stats.bannedPlayers()),
                "%players%", "",
                "%total%", Integer.toString(stats.bannedPlayers()),
                "%total-bans%", Long.toString(stats.totalBans())
        ));
    }

    private StatsManager.Snapshot statsSnapshot() {
        if (plugin.statsManager == null) {
            return new StatsManager.Snapshot(0, 0, 0, 0);
        }
        return plugin.statsManager.snapshot();
    }

    private void broadcast(String template, Map<String, String> placeholders) {
        if (template == null || template.isBlank()) {
            return;
        }
        String message = template;
        for (Map.Entry<String, String> entry : placeholders.entrySet()) {
            message = message.replace(entry.getKey(), entry.getValue());
        }
        Bukkit.getServer().broadcastMessage(ChatColor.translateAlternateColorCodes('&', message));
    }

    private void cancelTask() {
        if (intervalTask != null) {
            intervalTask.cancel();
            intervalTask = null;
        }
    }
}
