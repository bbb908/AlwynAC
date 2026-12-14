package me.bbb908.alwyn.Checks;

import org.bukkit.configuration.file.YamlConfiguration;

import java.io.File;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.logging.Logger;

/**
 * Loads and writes check.yml.
 *
 * <p>Every check has an entry keyed by its Java class name. The file exposes
 * {@code enabled}, {@code status} and {@code max-flags}. When the plugin's
 * built-in defaults for status or max flags change, those two values are
 * refreshed automatically while the user's {@code enabled} value is preserved.</p>
 */
public final class CheckSettingsManager {

    public static final String FILE_NAME = "check.yml";

    private static final String CHECKS_PATH = "checks";
    private static final String COMMAND_PATH = "max-flags-command";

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
            "# Placeholders: %player%, %uuid%, %check%, %class%, %type%, %flags%",
            "# Example: \"kick %player% [Alwyn] Reached max flags\"",
            "");

    private final File file;
    private final Logger logger;
    private final Map<String, Settings> settings = new LinkedHashMap<>();

    private volatile String maxFlagsCommand = "";

    public CheckSettingsManager(File dataFolder, Logger logger) {
        this.file = new File(dataFolder, FILE_NAME);
        this.logger = logger;
    }

    /**
     * Reconciles check.yml against the current code defaults and caches the
     * effective settings. The supplied checks are used as defaults only.
     */
    public void reload(List<Check> defaults) {
        YamlConfiguration config = YamlConfiguration.loadConfiguration(file);
        boolean changed = false;

        if (!config.isSet(COMMAND_PATH)) {
            config.set(COMMAND_PATH, "");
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

        String command = config.getString(COMMAND_PATH, "");
        maxFlagsCommand = command == null ? "" : command;

        if (changed || !file.exists()) {
            save(config);
        }
    }

    /**
     * Applies the cached settings to a check instance.
     */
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

    public String getMaxFlagsCommand() {
        return maxFlagsCommand;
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
}
