package me.bbb908.alwyn.Managers;

import org.bukkit.configuration.file.YamlConfiguration;

import java.io.File;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.UUID;
import java.util.logging.Logger;

/**
 * Persists anticheat punishment statistics.
 */
public final class StatsManager {

    private final File file;
    private final Logger logger;
    private final Set<String> bannedPlayers = new LinkedHashSet<>();

    private long totalBans;
    private long totalPunishments;
    private long wavesRun;

    public StatsManager(File dataFolder, Logger logger) {
        this.file = new File(dataFolder, "stats.yml");
        this.logger = logger;
        load();
    }

    public synchronized void recordPunishment(UUID uuid, List<String> commands) {
        totalPunishments++;
        if (isBanCommand(commands)) {
            totalBans++;
            if (uuid != null) {
                bannedPlayers.add(uuid.toString());
            }
        }
        save();
    }

    public synchronized void recordWave() {
        wavesRun++;
        save();
    }

    public synchronized Snapshot snapshot() {
        return new Snapshot(bannedPlayers.size(), totalBans, totalPunishments, wavesRun);
    }

    public static boolean isBanCommand(List<String> commands) {
        if (commands == null) {
            return false;
        }
        for (String command : commands) {
            if (command == null) {
                continue;
            }
            String trimmed = command.trim();
            if (trimmed.startsWith("/")) {
                trimmed = trimmed.substring(1);
            }
            if (trimmed.isEmpty()) {
                continue;
            }
            int space = trimmed.indexOf(' ');
            String firstToken = (space < 0 ? trimmed : trimmed.substring(0, space)).toLowerCase(Locale.ROOT);
            if (firstToken.contains("ban")) {
                return true;
            }
        }
        return false;
    }

    private void load() {
        if (!file.exists()) {
            return;
        }
        try {
            YamlConfiguration yaml = YamlConfiguration.loadConfiguration(file);
            bannedPlayers.clear();
            for (String uuid : yaml.getStringList("banned-players")) {
                if (uuid != null && !uuid.isBlank()) {
                    bannedPlayers.add(uuid);
                }
            }
            totalBans = Math.max(0L, yaml.getLong("total-bans", 0L));
            totalPunishments = Math.max(0L, yaml.getLong("total-punishments", 0L));
            wavesRun = Math.max(0L, yaml.getLong("waves-run", 0L));
        } catch (RuntimeException e) {
            logger.warning("[Alwyn] Could not load stats.yml: " + e.getMessage());
        }
    }

    private void save() {
        try {
            File parent = file.getParentFile();
            if (parent != null) {
                Files.createDirectories(parent.toPath());
            }
            YamlConfiguration yaml = new YamlConfiguration();
            yaml.set("banned-players", List.copyOf(bannedPlayers));
            yaml.set("total-bans", totalBans);
            yaml.set("total-punishments", totalPunishments);
            yaml.set("waves-run", wavesRun);
            Files.writeString(file.toPath(), yaml.saveToString(), StandardCharsets.UTF_8);
        } catch (IOException | RuntimeException e) {
            logger.warning("[Alwyn] Could not save stats.yml: " + e.getMessage());
        }
    }

    public record Snapshot(int bannedPlayers, long totalBans, long totalPunishments, long wavesRun) {
    }
}
