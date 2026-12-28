package me.bbb908.alwyn.Managers;

import me.bbb908.alwyn.Alwyn;
import org.bukkit.Bukkit;
import org.bukkit.scheduler.BukkitTask;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

/**
 * Runs max-flags punishment commands either immediately or batched into
 * scheduled waves where every queued punishment is carried out at once.
 */
public final class PunishmentManager {

    private final Alwyn plugin;
    private final Map<UUID, PendingPunishment> pending = new LinkedHashMap<>();

    private volatile boolean waveMode = false;
    private volatile int waveIntervalSeconds = 300;
    private BukkitTask waveTask;

    public PunishmentManager(Alwyn plugin) {
        this.plugin = plugin;
    }

    /**
     * Applies the wave settings loaded from check.yml, rescheduling the wave
     * timer when needed. Turning wave mode off runs any queued punishments
     * immediately so they are not lost.
     */
    public synchronized void configure(boolean waveMode, int waveIntervalSeconds) {
        int interval = Math.max(1, waveIntervalSeconds);
        boolean changed = this.waveMode != waveMode || this.waveIntervalSeconds != interval;

        this.waveMode = waveMode;
        this.waveIntervalSeconds = interval;

        if (waveMode) {
            if (waveTask == null || changed) {
                scheduleWave();
            }
        } else {
            cancelWaveTask();
            if (!pending.isEmpty()) {
                runWaveLocked();
            }
        }
    }

    public boolean isWaveMode() {
        return waveMode;
    }

    public synchronized int getPendingCount() {
        return pending.size();
    }

    /**
     * Submits formatted punishment commands for a player. Must be called on
     * the main server thread.
     */
    public synchronized void punish(UUID uuid, String playerName, String reason, List<String> commands) {
        if (commands == null || commands.isEmpty()) {
            return;
        }

        if (!waveMode) {
            runImmediateLocked(uuid, playerName, reason, List.copyOf(commands));
            return;
        }
        queueForWaveLocked(uuid, playerName, reason, commands);
    }

    /**
     * Forces a punishment into the next wave. Returns false when wave mode is
     * disabled or no commands are configured.
     */
    public synchronized boolean queueForWave(UUID uuid, String playerName, String reason, List<String> commands) {
        if (!waveMode || commands == null || commands.isEmpty()) {
            return false;
        }
        queueForWaveLocked(uuid, playerName, reason, commands);
        return true;
    }

    /**
     * Carries out a punishment immediately, regardless of wave mode. Any
     * pending wave entry for the player is replaced by the immediate action.
     */
    public synchronized void punishNow(UUID uuid, String playerName, String reason, List<String> commands) {
        if (commands == null || commands.isEmpty()) {
            return;
        }
        pending.remove(uuid);
        runImmediateLocked(uuid, playerName, reason, List.copyOf(commands));
    }

    private void queueForWaveLocked(UUID uuid, String playerName, String reason, List<String> commands) {
        PendingPunishment existing = pending.get(uuid);
        Set<String> combined = new LinkedHashSet<>();
        if (existing != null) {
            combined.addAll(existing.commands());
        }
        combined.addAll(commands);
        String storedReason = existing != null && existing.reason() != null && !existing.reason().isBlank()
                ? existing.reason()
                : reason;
        pending.put(uuid, new PendingPunishment(uuid, playerName, storedReason, combined));

        for (String command : commands) {
            plugin.getLogger().info("[Alwyn] Max flags reached by " + playerName
                    + " on " + reason + "; queued for next punishment wave: " + command);
        }
        plugin.getLogger().info("[Alwyn] " + pending.size()
                + " player(s) queued for the next punishment wave (every "
                + waveIntervalSeconds + "s).");
    }

    private void runImmediateLocked(UUID uuid, String playerName, String reason, List<String> commands) {
        for (String command : commands) {
            plugin.getLogger().info("[Alwyn] Max flags reached by " + playerName
                    + " on " + reason + "; running: " + command);
            dispatchCommand(command);
        }

        if (plugin.statsManager != null) {
            plugin.statsManager.recordPunishment(uuid, commands);
        }
        if (StatsManager.isBanCommand(commands) && plugin.announcementManager != null) {
            plugin.announcementManager.announceBan(playerName);
        }
    }

    private void scheduleWave() {
        cancelWaveTask();
        long ticks = waveIntervalSeconds * 20L;
        waveTask = Bukkit.getScheduler().runTaskTimer(plugin, this::runWave, ticks, ticks);
    }

    private void cancelWaveTask() {
        if (waveTask != null) {
            waveTask.cancel();
            waveTask = null;
        }
    }

    private synchronized void runWave() {
        runWaveLocked();
    }

    private void runWaveLocked() {
        if (pending.isEmpty()) {
            return;
        }

        List<PendingPunishment> wave = new ArrayList<>(pending.values());
        pending.clear();

        int commandCount = 0;
        for (PendingPunishment punishment : wave) {
            commandCount += punishment.commands().size();
        }

        plugin.getLogger().info("[Alwyn] Running punishment wave for " + wave.size()
                + " player(s) (" + commandCount + " command(s)).");

        List<String> bannedPlayerNames = new ArrayList<>();
        for (PendingPunishment punishment : wave) {
            List<String> commands = List.copyOf(punishment.commands());
            for (String command : commands) {
                plugin.getLogger().info("[Alwyn] Wave punishment for " + punishment.playerName()
                        + "; running: " + command);
                dispatchCommand(command);
            }

            if (plugin.statsManager != null) {
                plugin.statsManager.recordPunishment(punishment.uuid(), commands);
            }
            if (StatsManager.isBanCommand(commands)) {
                bannedPlayerNames.add(punishment.playerName());
            }
        }
        if (plugin.statsManager != null) {
            plugin.statsManager.recordWave();
        }
        if (!bannedPlayerNames.isEmpty() && plugin.announcementManager != null) {
            plugin.announcementManager.announceBanWave(bannedPlayerNames);
        }
    }

    private void dispatchCommand(String command) {
        Bukkit.dispatchCommand(Bukkit.getConsoleSender(), command);
    }

    private record PendingPunishment(UUID uuid, String playerName, String reason, Set<String> commands) {
    }
}
