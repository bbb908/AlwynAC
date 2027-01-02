package me.bbb908.alwyn.Commands.impl;

import me.bbb908.alwyn.Alwyn;
import me.bbb908.alwyn.Checks.CheckSettingsManager;
import me.bbb908.alwyn.Commands.SubCommand;
import me.bbb908.alwyn.Engines.AimCloudClient;
import org.bukkit.command.CommandSender;
import org.jetbrains.annotations.NotNull;

import java.util.Locale;

import static me.bbb908.alwyn.Commands.impl.CommandUtil.PREFIX;

public final class StatusCommand extends SubCommand {

    @Override
    public @NotNull String name() {
        return "status";
    }

    @Override
    public @NotNull String usage() {
        return "/alwyn status";
    }

    @Override
    public @NotNull String description() {
        return "show AI aim detection status";
    }

    @Override
    public boolean canUse(@NotNull CommandSender sender) {
        return sender.hasPermission("alwyn.command");
    }

    @Override
    public void execute(@NotNull CommandSender sender, @NotNull String[] args) {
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
}
