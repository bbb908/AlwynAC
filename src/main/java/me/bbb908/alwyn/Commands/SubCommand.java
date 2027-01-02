package me.bbb908.alwyn.Commands;

import org.bukkit.command.CommandSender;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

import java.util.Collections;
import java.util.List;

/**
 * A single subcommand of /alwyn. Each subcommand lives in its own class.
 */
public abstract class SubCommand {

    public abstract @NotNull String name();

    public abstract @NotNull String usage();

    public abstract @NotNull String description();

    public abstract boolean canUse(@NotNull CommandSender sender);

    public abstract void execute(@NotNull CommandSender sender, @NotNull String[] args);

    public @NotNull List<String> tabComplete(@NotNull CommandSender sender, @NotNull String[] args) {
        return Collections.emptyList();
    }

    public @Nullable String permissionMessage() {
        return "§cYou do not have permission to use this command.";
    }
}
