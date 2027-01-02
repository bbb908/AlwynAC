package me.bbb908.alwyn.Commands.impl;

import me.bbb908.alwyn.Alwyn;
import me.bbb908.alwyn.Checks.CheckSettingsManager;
import me.bbb908.alwyn.Commands.SubCommand;
import me.bbb908.alwyn.Managers.PunishmentManager;
import org.bukkit.Bukkit;
import org.bukkit.OfflinePlayer;
import org.bukkit.command.CommandSender;
import org.bukkit.entity.Player;
import org.jetbrains.annotations.NotNull;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.UUID;

import static me.bbb908.alwyn.Commands.impl.CommandUtil.PREFIX;
import static me.bbb908.alwyn.Commands.impl.CommandUtil.filterOptions;
import static me.bbb908.alwyn.Commands.impl.CommandUtil.findOnlinePlayer;
import static me.bbb908.alwyn.Commands.impl.CommandUtil.parseBooleanArg;

public final class BanCommand extends SubCommand {

    @Override
    public @NotNull String name() {
        return "ban";
    }

    @Override
    public @NotNull String usage() {
        return "/alwyn ban <player> <true|false>";
    }

    @Override
    public @NotNull String description() {
        return "ban a player (true overrides ban waves)";
    }

    @Override
    public boolean canUse(@NotNull CommandSender sender) {
        return sender.hasPermission("alwyn.ban") || sender.hasPermission("alwyn.command");
    }

    @Override
    public void execute(@NotNull CommandSender sender, @NotNull String[] args) {
        if (args.length != 2) {
            sender.sendMessage(PREFIX + "§f" + usage() + " §8- §7" + description()
                    + " (§ftrue§7 = immediately, overriding ban waves; §ffalse§7 = follow ban waves)");
            return;
        }

        Boolean instant = parseBooleanArg(args[1]);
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
        Player online = findOnlinePlayer(args[0]);
        if (online != null) {
            uuid = online.getUniqueId();
            playerName = online.getName();
        } else {
            OfflinePlayer offline;
            try {
                offline = Bukkit.getOfflinePlayer(args[0]);
            } catch (RuntimeException e) {
                sender.sendMessage(PREFIX + "§cCould not look up player §f" + args[0] + "§c.");
                return;
            }
            if (offline == null || offline.getUniqueId() == null) {
                sender.sendMessage(PREFIX + "§cCould not look up player §f" + args[0] + "§c.");
                return;
            }
            uuid = offline.getUniqueId();
            String resolvedName = offline.getName();
            playerName = resolvedName == null || resolvedName.isBlank() ? args[0] : resolvedName;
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

    @Override
    public @NotNull List<String> tabComplete(@NotNull CommandSender sender, @NotNull String[] args) {
        List<String> options = new ArrayList<>();
        if (args.length == 1) {
            for (Player player : Bukkit.getOnlinePlayers()) {
                options.add(player.getName());
            }
            return filterOptions(options, args[0]);
        }
        if (args.length == 2) {
            options.add("true");
            options.add("false");
            return filterOptions(options, args[1]);
        }
        return Collections.emptyList();
    }
}
