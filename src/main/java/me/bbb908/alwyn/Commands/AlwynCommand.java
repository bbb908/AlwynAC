package me.bbb908.alwyn.Commands;

import me.bbb908.alwyn.Alwyn;
import me.bbb908.alwyn.Checks.CheckSettingsManager;
import me.bbb908.alwyn.Engines.AimCloudClient;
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

    private void sendUsage(CommandSender sender) {
        sender.sendMessage(PREFIX + "§f/alwyn alerts §8- §7toggle your alerts");
        sender.sendMessage(PREFIX + "§f/alwyn status §8- §7show AI aim detection status");
        sender.sendMessage(PREFIX + "§f/alwyn reload §8- §7reload config and checks");
    }

    @Override
    public @Nullable List<String> onTabComplete(
            @NotNull CommandSender sender,
            @NotNull Command command,
            @NotNull String alias,
            @NotNull String[] args
    ) {
        if (args.length != 1) {
            return Collections.emptyList();
        }

        List<String> options = new ArrayList<>();
        if (sender.hasPermission("alwyn.alerts") || sender.hasPermission("alwyn.command")) {
            options.add("alerts");
        }
        if (sender.hasPermission("alwyn.command")) {
            options.add("status");
            options.add("reload");
        }

        String prefix = args[0].toLowerCase(Locale.ROOT);
        options.removeIf(option -> !option.startsWith(prefix));
        return options;
    }
}
