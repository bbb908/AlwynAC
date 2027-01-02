package me.bbb908.alwyn.Commands.impl;

import me.bbb908.alwyn.Alwyn;
import me.bbb908.alwyn.Commands.SubCommand;
import me.bbb908.alwyn.Managers.DatasetManager;
import org.bukkit.Bukkit;
import org.bukkit.command.CommandSender;
import org.bukkit.entity.Player;
import org.jetbrains.annotations.NotNull;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Locale;

import static me.bbb908.alwyn.Commands.impl.CommandUtil.PREFIX;
import static me.bbb908.alwyn.Commands.impl.CommandUtil.filterOptions;
import static me.bbb908.alwyn.Commands.impl.CommandUtil.findOnlinePlayer;

public final class DatasetCommand extends SubCommand {

    @Override
    public @NotNull String name() {
        return "dataset";
    }

    @Override
    public @NotNull String usage() {
        return "/alwyn dataset gather <player|*> <window count> <legit|cheat>";
    }

    @Override
    public @NotNull String description() {
        return "collect aim dataset";
    }

    @Override
    public boolean canUse(@NotNull CommandSender sender) {
        return sender.hasPermission("alwyn.command");
    }

    @Override
    public void execute(@NotNull CommandSender sender, @NotNull String[] args) {
        if (args.length < 1 || !args[0].equalsIgnoreCase("gather") || args.length != 4) {
            sender.sendMessage(PREFIX + "§f" + usage());
            return;
        }

        int windowCount;
        try {
            windowCount = Integer.parseInt(args[2]);
        } catch (NumberFormatException e) {
            sender.sendMessage(PREFIX + "§cWindow count must be a positive whole number.");
            return;
        }

        if (windowCount <= 0) {
            sender.sendMessage(PREFIX + "§cWindow count must be a positive whole number.");
            return;
        }

        String label = args[3].toLowerCase(Locale.ROOT);
        if (!label.equals("legit") && !label.equals("cheat")) {
            sender.sendMessage(PREFIX + "§cDataset label must be either §flegit§c or §fcheat§c.");
            return;
        }

        DatasetManager datasetManager = Alwyn.instance.datasetManager;
        if (datasetManager == null) {
            sender.sendMessage(PREFIX + "§cDataset manager is not available.");
            return;
        }

        String targetArg = args[1];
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

    @Override
    public @NotNull List<String> tabComplete(@NotNull CommandSender sender, @NotNull String[] args) {
        List<String> options = new ArrayList<>();

        if (args.length == 1) {
            options.add("gather");
            return filterOptions(options, args[0]);
        }

        if (!args[0].equalsIgnoreCase("gather")) {
            return Collections.emptyList();
        }

        if (args.length == 2) {
            options.add("*");
            for (Player player : Bukkit.getOnlinePlayers()) {
                options.add(player.getName());
            }
            return filterOptions(options, args[1]);
        }

        if (args.length == 3) {
            options.add("10");
            options.add("25");
            options.add("50");
            return filterOptions(options, args[2]);
        }

        if (args.length == 4) {
            options.add("legit");
            options.add("cheat");
            return filterOptions(options, args[3]);
        }

        return Collections.emptyList();
    }
}
