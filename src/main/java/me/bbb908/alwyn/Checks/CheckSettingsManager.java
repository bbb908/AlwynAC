package me.bbb908.alwyn.Checks;

import org.bukkit.configuration.file.YamlConfiguration;

import java.io.File;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.logging.Logger;

public final class CheckSettingsManager {

    public static final String FILE_NAME = "check.yml";

    private static final String CHECKS_PATH = "checks";
    private static final String COMMAND_PATH = "max-flags-command";
    private static final String WAVE_MODE_PATH = "wave-mode";
    private static final String WAVE_INTERVAL_PATH = "wave-interval-seconds";
    private static final String ANNOUNCEMENTS_PATH = "announcements";
    private static final String ANNOUNCEMENTS_ENABLED_PATH = ANNOUNCEMENTS_PATH + ".enabled";
    private static final String ANNOUNCEMENTS_BAN_PATH = ANNOUNCEMENTS_PATH + ".ban";
    private static final String ANNOUNCEMENTS_BAN_WAVE_PATH = ANNOUNCEMENTS_PATH + ".ban-wave";
    private static final String ANNOUNCEMENTS_INTERVAL_PATH = ANNOUNCEMENTS_PATH + ".interval-seconds";
    private static final String ANNOUNCEMENTS_BAN_MESSAGE_PATH = ANNOUNCEMENTS_PATH + ".ban-message";
    private static final String ANNOUNCEMENTS_BAN_WAVE_MESSAGE_PATH = ANNOUNCEMENTS_PATH + ".ban-wave-message";
    private static final String ANNOUNCEMENTS_INTERVAL_MESSAGE_PATH = ANNOUNCEMENTS_PATH + ".interval-message";

    private static final String DEFAULT_BAN_MESSAGE =
            "&cAlwyn &0» &f%player% &7has been banned by the anticheat. "
                    + "&c%total% &7player(s) are currently banned by the anticheat.";
    private static final String DEFAULT_BAN_WAVE_MESSAGE =
            "&cAlwyn &0» &fBan wave complete: &c%count% &7player(s) banned. "
                    + "&c%total% &7player(s) are currently banned by the anticheat.";
    private static final String DEFAULT_INTERVAL_MESSAGE =
            "&cAlwyn &0» &c%total% &7player(s) are currently banned by the anticheat.";

    private static final String HEADER = String.join("\n",
            "# Alwyn check settings.",
            "#",
            "# Each entry under 'checks' is keyed by the check's Java class name.",
            "#   enabled   - whether the check runs.",
            "#   status    - Active, Experimental, or Mitigation.",
            "#   max-flags - flags required before max-flags-command runs.",
            "#",
            "# status and max-flags are refreshed from the plugin defaults when a",
            "# plugin update changes those defaults. Your enabled value is preserved.",
            "# The default-* values are internal and used to detect those changes.",
            "#",
            "# max-flags-command is run from the console when a check reaches max-flags.",
            "# It can be a single command or a YAML list of commands.",
            "# Placeholders: %player%, %uuid%, %check%, %class%, %type%, %flags%, %reason%",
            "# Example: \"kick %player% [Alwyn] Reached max flags\"",
            "#",
            "# wave-mode queues punishment commands and runs all of them together at once.",
            "# wave-interval-seconds is how often a wave runs while wave-mode is true.",
            "#",
            "# announcements broadcasts anticheat ban and ban-wave totals in Minecraft chat.",
            "#   enabled          - master switch for all chat announcements.",
            "#   ban              - announce each individual ban immediately.",
            "#   ban-wave         - announce the result of each ban wave.",
            "#   interval-seconds - how often to broadcast the current banned-player count",
            "#                      (0 disables periodic broadcasts).",
            "# Message placeholders: %player%, %count%, %players%, %total%, %total-bans%",
            "");

    private final File file;
    private final Logger logger;
    private final Map<String, Settings> settings = new LinkedHashMap<>();

    private volatile List<String> maxFlagsCommands = List.of();
    private volatile boolean waveMode = false;
    private volatile int waveIntervalSeconds = 300;
    private volatile AnnouncementSettings announcementSettings = new AnnouncementSettings(
            true, true, true, 300,
            DEFAULT_BAN_MESSAGE, DEFAULT_BAN_WAVE_MESSAGE, DEFAULT_INTERVAL_MESSAGE);

    public CheckSettingsManager(File dataFolder, Logger logger) {
        this.file = new File(dataFolder, FILE_NAME);
        this.logger = logger;
    }

    public void reload(List<Check> defaults) {
        YamlConfiguration config = YamlConfiguration.loadConfiguration(file);
        boolean changed = false;

        if (!config.isSet(COMMAND_PATH)) {
            config.set(COMMAND_PATH, "");
            changed = true;
        }

        if (!config.isSet(WAVE_MODE_PATH)) {
            config.set(WAVE_MODE_PATH, false);
            changed = true;
        }

        if (!config.isSet(WAVE_INTERVAL_PATH)) {
            config.set(WAVE_INTERVAL_PATH, 300);
            changed = true;
        }

        settings.clear();

        for (Check check : defaults) {
            String key = key(check);
            String path = CHECKS_PATH + "." + key;

            CheckStatus defaultStatus = check.checkStatus;
            int defaultMaxFlags = Math.max(1, check.maxFlags);

            String storedDefaultStatus = config.getString(path + ".default-status");
            int storedDefaultMaxFlags = config.getInt(path + ".default-max-flags", Integer.MIN_VALUE);
            boolean defaultsChanged = storedDefaultStatus == null
                    || !storedDefaultStatus.equalsIgnoreCase(defaultStatus.name())
                    || storedDefaultMaxFlags != defaultMaxFlags;

            if (defaultsChanged) {
                config.set(path + ".status", defaultStatus.name());
                config.set(path + ".max-flags", defaultMaxFlags);
                config.set(path + ".default-status", defaultStatus.name());
                config.set(path + ".default-max-flags", defaultMaxFlags);
                changed = true;
            } else {
                if (!config.isSet(path + ".status")) {
                    config.set(path + ".status", defaultStatus.name());
                    changed = true;
                }
                if (!config.isSet(path + ".max-flags")) {
                    config.set(path + ".max-flags", defaultMaxFlags);
                    changed = true;
                }
            }

            if (!config.isSet(path + ".enabled")) {
                config.set(path + ".enabled", true);
                changed = true;
            }

            CheckStatus status = tryParseStatus(config.getString(path + ".status"));
            if (status == null) {
                status = defaultStatus;
                config.set(path + ".status", defaultStatus.name());
                changed = true;
                logger.warning("[Alwyn] Invalid status for check '" + key
                        + "'; using " + defaultStatus.name() + ".");
            }

            int maxFlags = config.getInt(path + ".max-flags", defaultMaxFlags);
            if (maxFlags < 1) {
                maxFlags = 1;
                config.set(path + ".max-flags", 1);
                changed = true;
                logger.warning("[Alwyn] max-flags for check '" + key
                        + "' must be at least 1; using 1.");
            }

            boolean enabled = config.getBoolean(path + ".enabled", true);
            settings.put(key, new Settings(status, maxFlags, enabled));
        }

        List<String> commands = new ArrayList<>();
        if (config.isList(COMMAND_PATH)) {
            for (String command : config.getStringList(COMMAND_PATH)) {
                if (command != null && !command.isBlank()) {
                    commands.add(command.trim());
                }
            }
        } else {
            String command = config.getString(COMMAND_PATH, "");
            if (command != null && !command.isBlank()) {
                commands.add(command.trim());
            }
        }
        maxFlagsCommands = List.copyOf(commands);

        waveMode = config.getBoolean(WAVE_MODE_PATH, false);
        int interval = config.getInt(WAVE_INTERVAL_PATH, 300);
        if (interval < 1) {
            interval = 1;
            config.set(WAVE_INTERVAL_PATH, 1);
            changed = true;
            logger.warning("[Alwyn] wave-interval-seconds must be at least 1; using 1.");
        }
        waveIntervalSeconds = interval;

        if (ensureSet(config, ANNOUNCEMENTS_ENABLED_PATH, true)) {
            changed = true;
        }
        if (ensureSet(config, ANNOUNCEMENTS_BAN_PATH, true)) {
            changed = true;
        }
        if (ensureSet(config, ANNOUNCEMENTS_BAN_WAVE_PATH, true)) {
            changed = true;
        }
        if (ensureSet(config, ANNOUNCEMENTS_INTERVAL_PATH, 300)) {
            changed = true;
        }
        if (ensureSet(config, ANNOUNCEMENTS_BAN_MESSAGE_PATH, DEFAULT_BAN_MESSAGE)) {
            changed = true;
        }
        if (ensureSet(config, ANNOUNCEMENTS_BAN_WAVE_MESSAGE_PATH, DEFAULT_BAN_WAVE_MESSAGE)) {
            changed = true;
        }
        if (ensureSet(config, ANNOUNCEMENTS_INTERVAL_MESSAGE_PATH, DEFAULT_INTERVAL_MESSAGE)) {
            changed = true;
        }

        int announcementInterval = config.getInt(ANNOUNCEMENTS_INTERVAL_PATH, 300);
        if (announcementInterval < 0) {
            announcementInterval = 0;
            config.set(ANNOUNCEMENTS_INTERVAL_PATH, 0);
            changed = true;
            logger.warning("[Alwyn] announcements.interval-seconds must be 0 or greater; using 0.");
        }
        announcementSettings = new AnnouncementSettings(
                config.getBoolean(ANNOUNCEMENTS_ENABLED_PATH, true),
                config.getBoolean(ANNOUNCEMENTS_BAN_PATH, true),
                config.getBoolean(ANNOUNCEMENTS_BAN_WAVE_PATH, true),
                announcementInterval,
                config.getString(ANNOUNCEMENTS_BAN_MESSAGE_PATH, DEFAULT_BAN_MESSAGE),
                config.getString(ANNOUNCEMENTS_BAN_WAVE_MESSAGE_PATH, DEFAULT_BAN_WAVE_MESSAGE),
                config.getString(ANNOUNCEMENTS_INTERVAL_MESSAGE_PATH, DEFAULT_INTERVAL_MESSAGE));

        if (changed || !file.exists()) {
            save(config);
        }
    }

    private static boolean ensureSet(YamlConfiguration config, String path, Object defaultValue) {
        if (!config.isSet(path)) {
            config.set(path, defaultValue);
            return true;
        }
        return false;
    }

    public void apply(Check check) {
        Settings checkSettings = settings.get(key(check));
        if (checkSettings == null) {
            return;
        }

        check.checkStatus = checkSettings.status();
        check.maxFlags = checkSettings.maxFlags();
        check.enabled = checkSettings.enabled();
    }

    public void applyAll(Iterable<Check> checks) {
        for (Check check : checks) {
            apply(check);
        }
    }

    public Settings get(String key) {
        return settings.get(key);
    }

    public Map<String, Settings> getSettings() {
        return Collections.unmodifiableMap(settings);
    }

    public List<String> getMaxFlagsCommands() {
        return maxFlagsCommands;
    }

    public boolean isWaveMode() {
        return waveMode;
    }

    public int getWaveIntervalSeconds() {
        return waveIntervalSeconds;
    }

    public AnnouncementSettings getAnnouncementSettings() {
        return announcementSettings;
    }

    private void save(YamlConfiguration config) {
        try {
            File parent = file.getParentFile();
            if (parent != null) {
                Files.createDirectories(parent.toPath());
            }
            Files.writeString(file.toPath(), HEADER + config.saveToString(), StandardCharsets.UTF_8);
        } catch (IOException e) {
            logger.severe("[Alwyn] Could not save " + FILE_NAME + ": " + e.getMessage());
        }
    }

    private static String key(Check check) {
        return check.getClass().getSimpleName();
    }

    private static CheckStatus tryParseStatus(String value) {
        if (value == null || value.isBlank()) {
            return null;
        }

        String trimmed = value.trim();
        for (CheckStatus status : CheckStatus.values()) {
            if (status.name().equalsIgnoreCase(trimmed)) {
                return status;
            }
        }

        return null;
    }

    public record Settings(CheckStatus status, int maxFlags, boolean enabled) {
    }

    public record AnnouncementSettings(
            boolean enabled,
            boolean announceBan,
            boolean announceBanWave,
            int intervalSeconds,
            String banMessage,
            String banWaveMessage,
            String intervalMessage
    ) {
    }
}
