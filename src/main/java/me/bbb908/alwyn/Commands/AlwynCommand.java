package me.bbb908.alwyn.Commands;

import me.bbb908.alwyn.Alwyn;
import me.bbb908.alwyn.Checks.CheckSettingsManager;
import me.bbb908.alwyn.Engines.AimCloudClient;
import me.bbb908.alwyn.Managers.DatasetManager;
import me.bbb908.alwyn.Managers.PunishmentManager;
import org.bukkit.Bukkit;
import org.bukkit.OfflinePlayer;
import org.bukkit.command.Command;
import org.bukkit.command.CommandExecutor;
import org.bukkit.command.CommandSender;
import org.bukkit.command.TabCompleter;
import org.bukkit.entity.Player;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Locale;
import java.util.UUID;

public final class AlwynCommand implements CommandExecutor, TabCompleter {

    private static final String PREFIX = "§cAlwyn §0» §7";

    @Override
    public boolean onCommand(
            @NotNull CommandSender sender,
            @NotNull Command command,
            @NotNull String label,
            @NotNull String[] args
    ) {
        if (args.length == 0) {
            sendUsage(sender);
            return true;
        }

        switch (args[0].toLowerCase(Locale.ROOT)) {
            case "alerts" -> toggleAlerts(sender);
            case "status" -> sendStatus(sender);
            case "reload" -> reload(sender);
            case "ban" -> banPlayer(sender, args);
            case "dataset" -> handleDataset(sender, args);
            default -> sendUsage(sender);
        }

        return true;
    }

    private void toggleAlerts(CommandSender sender) {
        if (!(sender instanceof Player player)) {
            sender.sendMessage(PREFIX + "§cOnly players can toggle alerts.");
            return;
        }

        if (!player.hasPermission("alwyn.alerts") && !player.hasPermission("alwyn.command")) {
            player.sendMessage(PREFIX + "§cYou do not have permission to toggle alerts.");
            return;
        }

        boolean enabled = Alwyn.instance.alertManager.toggle(player);
        player.sendMessage(PREFIX + (enabled ? "§aAlerts enabled." : "§cAlerts disabled."));
    }

    private void sendStatus(CommandSender sender) {
        if (!sender.hasPermission("alwyn.command")) {
            sender.sendMessage(PREFIX + "§cYou do not have permission to use this command.");
            return;
        }

        AimCloudClient client = Alwyn.instance.aimCloudClient;
        CheckSettingsManager settingsManager = Alwyn.instance.checkManager == null
                ? null
                : Alwyn.instance.checkManager.getCheckSettingsManager();
        CheckSettingsManager.Settings cloudSettings = settingsManager == null
                ? null
                : settingsManager.get("AimCloud");

        boolean apiReady = client != null && client.canSend();
        boolean cloudEnabled = cloudSettings == null || cloudSettings.enabled();
        boolean detectionEnabled = apiReady && cloudEnabled;

        sender.sendMessage(PREFIX + "AI Aim Detection: "
                + (detectionEnabled ? "§aENABLED" : "§cDISABLED"));

        if (!detectionEnabled) {
            if (!apiReady) {
                sender.sendMessage("§8  » §7Reason: §fAPI key is not configured.");
            } else {
                sender.sendMessage("§8  » §7Reason: §fCloud check is disabled in "
                        + CheckSettingsManager.FILE_NAME + ".");
            }
            return;
        }

        AimCloudClient.Settings settings = client.getSettings();
        sender.sendMessage(String.format(Locale.ROOT,
                "§8  » §7Threshold: §f%.3f §8| §7Consecutive: §f%d",
                settings.threshold(),
                settings.minConsecutive()));
        sender.sendMessage("§8  » §7Punish: " + (settings.punish() ? "§aYes" : "§cNo")
                + " §8| §7Warn ops: " + (settings.warnOpsOnFailure() ? "§aYes" : "§cNo"));
        sender.sendMessage("§8  » §7Cloud check: §aEnabled");
    }

    private void reload(CommandSender sender) {
        if (!sender.hasPermission("alwyn.command")) {
            sender.sendMessage(PREFIX + "§cYou do not have permission to use this command.");
            return;
        }

        boolean success = Alwyn.instance.reloadConfigs();
        sender.sendMessage(PREFIX + (success
                ? "§aConfiguration and checks reloaded."
                : "§cReload failed. Check the console for details."));
    }

    private void banPlayer(CommandSender sender, String[] args) {
        if (!sender.hasPermission("alwyn.ban") && !sender.hasPermission("alwyn.command")) {
            sender.sendMessage(PREFIX + "§cYou do not have permission to use this command.");
            return;
        }

        if (args.length != 3) {
            sender.sendMessage(PREFIX + "§f/alwyn ban <player> <true|false> §8- §7ban a player "
                    + "(§ftrue§7 = immediately, overriding ban waves; §ffalse§7 = follow ban waves)");
            return;
        }

        Boolean instant = parseBooleanArg(args[2]);
        if (instant == null) {
            sender.sendMessage(PREFIX + "§cInstant must be either §ftrue§c or §ffalse§c.");
            return;
        }

        PunishmentManager punishmentManager = Alwyn.instance.punishmentManager;
        if (punishmentManager == null) {
            sender.sendMessage(PREFIX + "§cPunishment manager is not available.");
            return;
        }

        UUID uuid;
        String playerName;
        Player online = findOnlinePlayer(args[1]);
        if (online != null) {
            uuid = online.getUniqueId();
            playerName = online.getName();
        } else {
            OfflinePlayer offline;
            try {
                offline = Bukkit.getOfflinePlayer(args[1]);
            } catch (RuntimeException e) {
                sender.sendMessage(PREFIX + "§cCould not look up player §f" + args[1] + "§c.");
                return;
            }
            if (offline == null || offline.getUniqueId() == null) {
                sender.sendMessage(PREFIX + "§cCould not look up player §f" + args[1] + "§c.");
                return;
            }
            uuid = offline.getUniqueId();
            String resolvedName = offline.getName();
            playerName = resolvedName == null || resolvedName.isBlank() ? args[1] : resolvedName;
        }

        String reason = "Manual ban";
        List<String> commands = buildManualBanCommands(uuid, playerName, reason);
        if (commands.isEmpty()) {
            sender.sendMessage(PREFIX + "§cNo ban commands could be built. Check check.yml.");
            return;
        }

        if (instant) {
            punishmentManager.punishNow(uuid, playerName, reason, commands);
            sender.sendMessage(PREFIX + "§aBanned §f" + playerName + "§a immediately.");
            return;
        }

        if (punishmentManager.isWaveMode()) {
            punishmentManager.punish(uuid, playerName, reason, commands);
            sender.sendMessage(PREFIX + "§eQueued §f" + playerName
                    + "§e for the next ban wave.");
            return;
        }

        punishmentManager.punish(uuid, playerName, reason, commands);
        sender.sendMessage(PREFIX + "§aBanned §f" + playerName + "§a.");
    }

    private static List<String> buildManualBanCommands(UUID uuid, String playerName, String reason) {
        CheckSettingsManager settingsManager = Alwyn.instance.checkManager == null
                ? null
                : Alwyn.instance.checkManager.getCheckSettingsManager();
        List<String> templates = settingsManager == null
                ? List.of()
                : settingsManager.getMaxFlagsCommands();
        if (templates.isEmpty()) {
            templates = List.of("ban %player% Banned by the anticheat");
        }

        List<String> commands = new ArrayList<>();
        for (String template : templates) {
            if (template == null) {
                continue;
            }
            String command = template.trim();
            if (command.startsWith("/")) {
                command = command.substring(1);
            }
            command = command
                    .replace("%player%", playerName)
                    .replace("%uuid%", uuid.toString())
                    .replace("%check%", "Manual Ban")
                    .replace("%class%", "ManualBan")
                    .replace("%type%", "Manual")
                    .replace("%flags%", "0")
                    .replace("%reason%", reason);
            if (!command.isBlank()) {
                commands.add(command);
            }
        }
        return commands;
    }

    private static @Nullable Boolean parseBooleanArg(String raw) {
        if (raw == null) {
            return null;
        }
        String value = raw.trim().toLowerCase(Locale.ROOT);
        if (value.equals("true")) {
            return Boolean.TRUE;
        }
        if (value.equals("false")) {
            return Boolean.FALSE;
        }
        return null;
    }

    private void handleDataset(CommandSender sender, String[] args) {
        if (!sender.hasPermission("alwyn.command")) {
            sender.sendMessage(PREFIX + "§cYou do not have permission to use this command.");
            return;
        }

        if (args.length < 2 || !args[1].equalsIgnoreCase("gather")) {
            sendDatasetUsage(sender);
            return;
        }

        if (args.length != 5) {
            sendDatasetUsage(sender);
            return;
        }

        int windowCount;
        try {
            windowCount = Integer.parseInt(args[3]);
        } catch (NumberFormatException e) {
            sender.sendMessage(PREFIX + "§cWindow count must be a positive whole number.");
            return;
        }

        if (windowCount <= 0) {
            sender.sendMessage(PREFIX + "§cWindow count must be a positive whole number.");
            return;
        }

        String label = args[4].toLowerCase(Locale.ROOT);
        if (!label.equals("legit") && !label.equals("cheat")) {
            sender.sendMessage(PREFIX + "§cDataset label must be either §flegit§c or §fcheat§c.");
            return;
        }

        DatasetManager datasetManager = Alwyn.instance.datasetManager;
        if (datasetManager == null) {
            sender.sendMessage(PREFIX + "§cDataset manager is not available.");
            return;
        }

        String targetArg = args[2];
        List<Player> targets = new ArrayList<>();
        String targetDescription;

        if ("*".equals(targetArg)) {
            targets.addAll(Bukkit.getOnlinePlayers());
            targetDescription = "all online players";
        } else {
            Player target = findOnlinePlayer(targetArg);
            if (target == null) {
                sender.sendMessage(PREFIX + "§cPlayer §f" + targetArg + "§c is not online.");
                return;
            }
            targets.add(target);
            targetDescription = target.getName();
        }

        datasetManager.startGather(sender, targets, targetDescription, windowCount, label);
    }

    private void sendDatasetUsage(CommandSender sender) {
        sender.sendMessage(PREFIX + "§f/alwyn dataset gather <player|*> <window count> <legit|cheat>");
    }

    private static @Nullable Player findOnlinePlayer(String name) {
        Player exact = Bukkit.getPlayerExact(name);
        if (exact != null) {
            return exact;
        }

        for (Player player : Bukkit.getOnlinePlayers()) {
            if (player.getName().equalsIgnoreCase(name)) {
                return player;
            }
        }
        return null;
    }

    private void sendUsage(CommandSender sender) {
        sender.sendMessage(PREFIX + "§f/alwyn alerts §8- §7toggle your alerts");
        sender.sendMessage(PREFIX + "§f/alwyn status §8- §7show AI aim detection status");
        sender.sendMessage(PREFIX + "§f/alwyn reload §8- §7reload config and checks");
        sender.sendMessage(PREFIX + "§f/alwyn ban <player> <true|false> §8- §7ban a player "
                + "(true overrides ban waves)");
        sender.sendMessage(PREFIX + "§f/alwyn dataset gather <player|*> <window count> <legit|cheat>"
                + " §8- §7collect aim dataset");
    }

    @Override
    public @Nullable List<String> onTabComplete(
            @NotNull CommandSender sender,
            @NotNull Command command,
            @NotNull String alias,
            @NotNull String[] args
    ) {
        List<String> options = new ArrayList<>();

        if (args.length == 1) {
            if (sender.hasPermission("alwyn.alerts") || sender.hasPermission("alwyn.command")) {
                options.add("alerts");
            }
            if (sender.hasPermission("alwyn.command")) {
                options.add("status");
                options.add("reload");
                options.add("dataset");
            }
            if (sender.hasPermission("alwyn.ban") || sender.hasPermission("alwyn.command")) {
                options.add("ban");
            }
            return filterOptions(options, args[0]);
        }

        if (args[0].equalsIgnoreCase("ban")) {
            if (sender.hasPermission("alwyn.ban") || sender.hasPermission("alwyn.command")) {
                if (args.length == 2) {
                    for (Player player : Bukkit.getOnlinePlayers()) {
                        options.add(player.getName());
                    }
                    return filterOptions(options, args[1]);
                }
                if (args.length == 3) {
                    options.add("true");
                    options.add("false");
                    return filterOptions(options, args[2]);
                }
            }
            return Collections.emptyList();
        }

        if (!args[0].equalsIgnoreCase("dataset")) {
            return Collections.emptyList();
        }

        if (args.length == 2) {
            if (sender.hasPermission("alwyn.command")) {
                options.add("gather");
            }
            return filterOptions(options, args[1]);
        }

        if (!args[1].equalsIgnoreCase("gather")) {
            return Collections.emptyList();
        }

        if (args.length == 3) {
            if (sender.hasPermission("alwyn.command")) {
                options.add("*");
                for (Player player : Bukkit.getOnlinePlayers()) {
                    options.add(player.getName());
                }
            }
            return filterOptions(options, args[2]);
        }

        if (args.length == 4) {
            if (sender.hasPermission("alwyn.command")) {
                options.add("10");
                options.add("25");
                options.add("50");
            }
            return filterOptions(options, args[3]);
        }

        if (args.length == 5) {
            if (sender.hasPermission("alwyn.command")) {
                options.add("legit");
                options.add("cheat");
            }
            return filterOptions(options, args[4]);
        }

        return Collections.emptyList();
    }

    private static List<String> filterOptions(List<String> options, String rawPrefix) {
        String prefix = rawPrefix.toLowerCase(Locale.ROOT);
        options.removeIf(option -> !option.toLowerCase(Locale.ROOT).startsWith(prefix));
        return options;
    }
}
