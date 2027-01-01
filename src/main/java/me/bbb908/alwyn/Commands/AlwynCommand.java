package me.bbb908.alwyn.Commands;

import me.bbb908.alwyn.Commands.impl.*;
import org.bukkit.command.Command;
import org.bukkit.command.CommandExecutor;
import org.bukkit.command.CommandSender;
import org.bukkit.command.TabCompleter;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

import static me.bbb908.alwyn.Commands.impl.CommandUtil.PREFIX;

/**
 * Dispatches /alwyn subcommands. Each subcommand is implemented in its own class.
 */
public final class AlwynCommand implements CommandExecutor, TabCompleter {

    private final Map<String, SubCommand> subcommands = new LinkedHashMap<>();

    public AlwynCommand() {
        register(new AlertsCommand());
        register(new StatusCommand());
        register(new ReloadCommand());
        register(new BanCommand());
        register(new DatasetCommand());
    }

    private void register(SubCommand subcommand) {
        subcommands.put(subcommand.name().toLowerCase(Locale.ROOT), subcommand);
    }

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

        SubCommand subcommand = subcommands.get(args[0].toLowerCase(Locale.ROOT));
        if (subcommand == null) {
            sendUsage(sender);
            return true;
        }

        if (!subcommand.canUse(sender)) {
            sender.sendMessage(PREFIX + subcommand.permissionMessage());
            return true;
        }

        String[] subArgs = new String[args.length - 1];
        System.arraycopy(args, 1, subArgs, 0, subArgs.length);
        subcommand.execute(sender, subArgs);
        return true;
    }

    private void sendUsage(CommandSender sender) {
        for (SubCommand subcommand : subcommands.values()) {
            if (!subcommand.canUse(sender)) {
                continue;
            }
            sender.sendMessage(PREFIX + "§f" + subcommand.usage() + " §8- §7" + subcommand.description());
        }
    }

    @Override
    public @Nullable List<String> onTabComplete(
            @NotNull CommandSender sender,
            @NotNull Command command,
            @NotNull String alias,
            @NotNull String[] args
    ) {
        if (args.length == 0) {
            return Collections.emptyList();
        }

        if (args.length == 1) {
            List<String> options = new ArrayList<>();
            for (SubCommand subcommand : subcommands.values()) {
                if (subcommand.canUse(sender)) {
                    options.add(subcommand.name());
                }
            }
            return CommandUtil.filterOptions(options, args[0]);
        }

        SubCommand subcommand = subcommands.get(args[0].toLowerCase(Locale.ROOT));
        if (subcommand == null || !subcommand.canUse(sender)) {
            return Collections.emptyList();
        }

        String[] subArgs = new String[args.length - 1];
        System.arraycopy(args, 1, subArgs, 0, subArgs.length);
        return subcommand.tabComplete(sender, subArgs);
    }
}
